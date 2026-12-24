package com.axiom.assessment;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.axiom.TestcontainersConfiguration;
import com.axiom.identity.ApiClient;
import com.axiom.identity.TestUsers;

/** {@code /api/diagnostic}: the end of the onboarding, and redoing the Diagnostic later, through HTTP and a real Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class DiagnosticConfirmationIntegrationTest {

    static final String CONFIRM = "/api/diagnostic";
    static final List<String> ANSWERS =
            List.of("never_seen", "seen_not_mastered", "partially_mastered", "well_mastered");

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    String prefix;
    long track;
    ApiClient ana;

    /** One Skill for each answer, with slugs {@code <prefix>-0} to {@code <prefix>-3}. */
    @BeforeEach
    void setUp() throws Exception {
        prefix = "confirm-" + UUID.randomUUID();
        track = jdbc.queryForObject("""
                insert into learning_tracks (slug, title, kind, sort_order) values (?, 'T', 'TECHNICAL', 1)
                returning id""", Long.class, prefix);
        for (int i = 0; i < ANSWERS.size(); i++) {
            jdbc.update("insert into skills (learning_track_id, slug, title, sort_order) values (?, ?, 'S', ?)",
                    track, slug(i), i);
        }
        ana = TestUsers.signIn(context, port);
    }

    /** Requests commit, so there is no rollback. Evidence only goes away with its user. */
    @AfterEach
    void cleanUp() {
        jdbc.update("""
                delete from users where id in (
                    select e.user_id from evidence e join skills s on s.id = e.skill_id
                    where s.learning_track_id = ?)""", track);
        jdbc.update("delete from skills where learning_track_id = ?", track);
        jdbc.update("delete from learning_tracks where id = ?", track);
    }

    @Test
    void recordsOneEvidencePerSkillWithTheStatesOfThePreviewAndEndsTheOnboarding() throws Exception {
        assertThat(ana.get("/api/me").body()).contains("\"onboardingRequired\":true");
        List<String> previewed = JsonPath.read(ana.post(CONFIRM + "/preview", body(ANSWERS)).body(), "$[*].state");

        HttpResponse<String> response = ana.post(CONFIRM, body(ANSWERS));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(JsonPath.<List<String>>read(response.body(), "$[*].skill"))
                .containsExactly(slug(0), slug(1), slug(2), slug(3));
        assertThat(JsonPath.<List<String>>read(response.body(), "$[*].state"))
                .containsExactly("not_started", "learning", "needs_reinforcement", "learning").isEqualTo(previewed);
        List<Map<String, Object>> evidence = evidence();
        assertThat(evidence).extracting(row -> row.get("diagnostic_answer"))
                .containsExactly("NEVER_SEEN", "SEEN_NOT_MASTERED", "PARTIALLY_MASTERED", "WELL_MASTERED");
        assertThat(evidence).allSatisfy(row -> assertThat(row.get("last_evidence_id")).isEqualTo(row.get("id")));
        assertThat(ana.get("/api/me").body()).contains("\"onboardingRequired\":false");
    }

    /** The third Skill is the only one that results in NEEDS_REINFORCEMENT: two are already recorded when it fails. */
    @Test
    void aFailureHalfwayLeavesNothingRecorded() throws Exception {
        jdbc.execute("""
                alter table user_skill_mastery add constraint test_reject_halfway
                check (state <> 'NEEDS_REINFORCEMENT') not valid""");
        try {
            assertThat(ana.post(CONFIRM, body(ANSWERS)).statusCode()).isEqualTo(500);
        } finally {
            jdbc.execute("alter table user_skill_mastery drop constraint test_reject_halfway");
        }
        assertThat(evidence()).isEmpty();
        assertThat(masteryRows()).isZero();
        assertThat(ana.get("/api/me").body()).contains("\"onboardingRequired\":true");

        assertThat(ana.post(CONFIRM, body(ANSWERS)).statusCode()).isEqualTo(200);
        assertThat(evidence()).hasSize(4);
    }

    @Test
    void repeatingTheConfirmationRecordsNothingNew() throws Exception {
        HttpResponse<String> first = ana.post(CONFIRM, body(ANSWERS));
        List<Map<String, Object>> evidence = evidence();

        HttpResponse<String> second = ana.post(CONFIRM, body(ANSWERS));

        assertThat(second.statusCode()).isEqualTo(200);
        assertThat(second.body()).isEqualTo(first.body());
        assertThat(evidence()).isEqualTo(evidence);
    }

    @Test
    void simultaneousConfirmationsRecordOnlyOnce() throws Exception {
        // Login clears the CSRF token. Get the new one now, or each thread would fetch its own and overwrite the others'.
        ana.get("/api/me");
        CyclicBarrier together = new CyclicBarrier(8);
        Callable<HttpResponse<String>> confirm = () -> {
            together.await();
            return ana.post(CONFIRM, body(ANSWERS));
        };
        List<String> bodies = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            for (Future<HttpResponse<String>> result : executor.invokeAll(Collections.nCopies(8, confirm))) {
                assertThat(result.get().statusCode()).isEqualTo(200);
                bodies.add(result.get().body());
            }
        }

        assertThat(evidence()).hasSize(4);
        assertThat(bodies).containsOnly(bodies.getFirst());
    }

    @Test
    void redoingTheDiagnosticRecordsOnlyTheAnswersThatChanged() throws Exception {
        // Recorded one by one before the confirmation, and equal to the first answer of it.
        assertThat(ana.post("/api/skills/" + slug(0) + "/diagnostic", "{\"answer\":\"never_seen\"}").statusCode())
                .isEqualTo(201);
        ana.post(CONFIRM, body(ANSWERS));
        assertThat(evidence()).hasSize(4);

        HttpResponse<String> redone = ana.post(CONFIRM,
                body(List.of("partially_mastered", "seen_not_mastered", "partially_mastered", "well_mastered")));

        assertThat(JsonPath.<String>read(redone.body(), "$[0].state")).isEqualTo("needs_reinforcement");
        assertThat(evidence()).hasSize(5);

        // Only the latest answer counts: going back to an older one is a change too.
        HttpResponse<String> undone = ana.post(CONFIRM, body(ANSWERS));

        assertThat(JsonPath.<String>read(undone.body(), "$[0].state")).isEqualTo("not_started");
        assertThat(evidence()).hasSize(6);
    }

    @Test
    void redoingStartsFromTheLatestAnswersAndKeepsTheOldEvidence() throws Exception {
        assertThat(ana.get(CONFIRM).body()).isEqualTo("{\"answers\":{}}");
        ana.post(CONFIRM, body(ANSWERS));
        List<Map<String, Object>> before = storedEvidence();
        String added = prefix + "-new";
        jdbc.update("insert into skills (learning_track_id, slug, title, sort_order) values (?, ?, 'S', 9)", track, added);

        Map<String, String> answers = latestAnswers(ana);
        assertThat(answers).containsExactlyInAnyOrderEntriesOf(Map.of(slug(0), "never_seen",
                slug(1), "seen_not_mastered", slug(2), "partially_mastered", slug(3), "well_mastered"));

        // Only the changed and the new Skill are sent; the others are left as they are.
        HttpResponse<String> redone = ana.post(CONFIRM, "{\"answers\":{\"" + slug(0) + "\":\"well_mastered\",\"" + added
                + "\":\"partially_mastered\"}}");

        assertThat(JsonPath.<List<String>>read(redone.body(), "$[*].state"))
                .containsExactly("learning", "needs_reinforcement");
        assertThat(latestAnswers(ana)).hasSize(5).containsEntry(slug(0), "well_mastered")
                .containsEntry(slug(1), "seen_not_mastered").containsEntry(added, "partially_mastered");
        assertThat(storedEvidence()).hasSize(6).startsWith(before.toArray(Map[]::new));
    }

    @Test
    void theLatestAnswersAreOnlyTheUsersOwn() throws Exception {
        ana.post(CONFIRM, body(ANSWERS));

        assertThat(latestAnswers(TestUsers.signIn(context, port))).isEmpty();
        assertThat(new ApiClient(port).get(CONFIRM).statusCode()).isEqualTo(401);
    }

    @Test
    void eachUserConfirmsTheirOwn() throws Exception {
        ApiClient bia = TestUsers.signIn(context, port);
        ana.post(CONFIRM, body(ANSWERS));

        assertThat(bia.get("/api/me").body()).contains("\"onboardingRequired\":true");
        assertThat(bia.post(CONFIRM, body(ANSWERS)).statusCode()).isEqualTo(200);
        assertThat(evidence()).hasSize(8);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"answers\":{\"SLUG-0\":\"never_seen\",\"SLUG-1\":\"mastered\"}}",
            "{\"answers\":{\"SLUG-0\":null}}", "{\"answers\":{\"SLUG-0\":2}}", "{\"answers\":{}}", "{\"answers\":[]}",
            "{}", "null", "", "{"})
    void anInvalidBodyIsRejectedAndWritesNothing(String body) throws Exception {
        HttpResponse<String> response = ana.post(CONFIRM, body.replace("SLUG", prefix));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo("{\"error\":\"invalid_request\"}");
        assertThat(evidence()).isEmpty();
    }

    @Test
    void anUnknownSkillOrAMissingSessionWritesNothing() throws Exception {
        String body = "{\"answers\":{\"" + slug(0) + "\":\"never_seen\",\"no-such-skill\":\"never_seen\"}}";

        HttpResponse<String> response = ana.post(CONFIRM, body);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo("{\"error\":\"invalid_skill\"}");
        assertThat(new ApiClient(port).post(CONFIRM, body(ANSWERS)).statusCode()).isEqualTo(401);
        assertThat(evidence()).isEmpty();
    }

    private String slug(int index) {
        return prefix + "-" + index;
    }

    /** The answers of the Skills, by position. */
    private String body(List<String> answers) {
        List<String> entries = new ArrayList<>();
        for (int i = 0; i < answers.size(); i++) {
            entries.add("\"" + slug(i) + "\":\"" + answers.get(i) + "\"");
        }
        return "{\"answers\":{" + String.join(",", entries) + "}}";
    }

    /** Oldest first, with the Evidence the projection of the same user and Skill points to. */
    private List<Map<String, Object>> evidence() {
        return jdbc.queryForList("""
                select e.*, m.last_evidence_id from evidence e
                join skills s on s.id = e.skill_id
                left join user_skill_mastery m on m.user_id = e.user_id and m.skill_id = e.skill_id
                where s.learning_track_id = ? order by e.recorded_at""", track);
    }

    /** Only the columns of the table, oldest first. */
    private List<Map<String, Object>> storedEvidence() {
        return jdbc.queryForList("""
                select e.* from evidence e join skills s on s.id = e.skill_id
                where s.learning_track_id = ? order by e.recorded_at""", track);
    }

    private static Map<String, String> latestAnswers(ApiClient client) throws Exception {
        return JsonPath.read(client.get(CONFIRM).body(), "$.answers");
    }

    private long masteryRows() {
        return jdbc.queryForObject("""
                select count(*) from user_skill_mastery m join skills s on s.id = m.skill_id
                where s.learning_track_id = ?""", Long.class, track);
    }
}
