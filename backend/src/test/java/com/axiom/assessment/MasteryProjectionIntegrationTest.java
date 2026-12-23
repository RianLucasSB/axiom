package com.axiom.assessment;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

/** Recording Evidence and the Mastery State derived from it, through HTTP and a real Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class MasteryProjectionIntegrationTest {

    static final String PREVIEW = "/api/diagnostic/preview";

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    String slug;
    long track;
    long skill;
    long module;
    long topic;
    long activity;
    ApiClient ana;

    @BeforeEach
    void setUp() throws Exception {
        slug = "mastery-" + UUID.randomUUID();
        track = insert("insert into learning_tracks (slug, title, kind, sort_order) values (?, 'T', 'TECHNICAL', 1)", slug);
        skill = insert("insert into skills (learning_track_id, slug, title, sort_order) values (?, ?, 'S', 1)", track, slug);
        module = insert("insert into modules (skill_id, slug, title, sort_order) values (?, ?, 'M', 1)", skill, slug);
        topic = insert("""
                insert into topics (module_id, slug, title, difficulty, estimated_hours, sort_order)
                values (?, ?, 'T', 'FOUNDATIONAL', 1, 1)""", module, slug);
        activity = insert("""
                insert into activities (topic_id, type, title, estimated_duration_minutes, priority, sort_order)
                values (?, 'COURSE', 'A', 60, 'HIGH', 1)""", topic);
        ana = TestUsers.signIn(context, port);
    }

    /** Requests commit, so there is no rollback. Evidence only goes away with its user. */
    @AfterEach
    void cleanUp() {
        jdbc.update("delete from users where id in (select user_id from evidence where skill_id = ?)", skill);
        jdbc.update("delete from user_activity_statuses where activity_id = ?", activity);
        jdbc.update("delete from activities where id = ?", activity);
        jdbc.update("delete from user_topic_progress where topic_id = ?", topic);
        jdbc.update("delete from topics where id = ?", topic);
        jdbc.update("delete from modules where id = ?", module);
        jdbc.update("delete from skills where id = ?", skill);
        jdbc.update("delete from learning_tracks where id = ?", track);
    }

    @ParameterizedTest
    @CsvSource({
            "never_seen,         not_started",
            "seen_not_mastered,  learning",
            "partially_mastered, needs_reinforcement",
            "well_mastered,      learning"})
    void answerIsRecordedAsEvidenceAndDerivesTheState(String answer, String state) throws Exception {
        State recorded = record(ana, answer);

        assertThat(recorded.state()).isEqualTo(state);
        assertThat(read(ana)).isEqualTo(recorded);
        Map<String, Object> evidence = evidence().getFirst();
        assertThat(evidence).containsEntry("type", "DIAGNOSTIC")
                .containsEntry("diagnostic_answer", answer.toUpperCase())
                .containsEntry("id", recorded.lastEvidenceId());
    }

    @Test
    void newEvidenceMovesTheProjectionAndKeepsTheOldEvidence() throws Exception {
        State first = record(ana, "partially_mastered");
        Map<String, Object> firstEvidence = evidence().getFirst();

        State second = record(ana, "well_mastered");

        assertThat(second.state()).isEqualTo("learning");
        assertThat(second.lastEvidenceId()).isNotEqualTo(first.lastEvidenceId());
        assertThat(second.updatedAt()).isAfter(first.updatedAt());
        assertThat(evidence()).hasSize(2).first().isEqualTo(firstEvidence);
    }

    @Test
    void repeatedAnswerIsANewEvidence() throws Exception {
        State first = record(ana, "well_mastered");
        State second = record(ana, "well_mastered");

        assertThat(second.lastEvidenceId()).isNotEqualTo(first.lastEvidenceId());
        assertThat(second.updatedAt()).isAfter(first.updatedAt());
    }

    @Test
    void withoutEvidenceTheSkillIsNotStarted() throws Exception {
        assertThat(read(ana)).isEqualTo(new State("not_started", null, null));
    }

    @Test
    void completingTopicsAndActivitiesDoesNotChangeMastery() throws Exception {
        State before = record(ana, "partially_mastered");
        ApiClient bia = TestUsers.signIn(context, port);

        for (ApiClient client : List.of(ana, bia)) {
            assertThat(client.put("/api/topics/" + slug + "/progress", "{\"status\":\"done\"}").statusCode())
                    .isEqualTo(200);
        }
        // There is no endpoint to complete an Activity yet.
        jdbc.update("""
                insert into user_activity_statuses (user_id, activity_id, status)
                select user_id, ?, 'DONE' from user_topic_progress where topic_id = ?""", activity, topic);

        assertThat(read(ana)).isEqualTo(before);
        assertThat(read(bia)).isEqualTo(new State("not_started", null, null));
        assertThat(evidence()).hasSize(1);
    }

    @Test
    void stateInTheRequestIsIgnored() throws Exception {
        HttpResponse<String> response = ana.post(path(), "{\"answer\":\"never_seen\",\"state\":\"mastered\"}");

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(read(ana).state()).isEqualTo("not_started");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"answer\":\"mastered\"}", "{\"answer\":\"WELL_MASTERED\"}", "{\"answer\":3}",
            "{\"state\":\"mastered\"}", "{}", "null", "", "{"})
    void invalidBodyIsRejectedAndWritesNothing(String body) throws Exception {
        HttpResponse<String> response = ana.post(path(), body);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo("{\"error\":\"invalid_request\"}");
        assertThat(evidence()).isEmpty();
    }

    @Test
    void unknownSkillIsNotFound() throws Exception {
        HttpResponse<String> response = ana.post("/api/skills/no-such-skill/diagnostic", "{\"answer\":\"never_seen\"}");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).isEqualTo("{\"error\":\"not_found\"}");
    }

    @Test
    void withoutASessionNothingIsReadOrWritten() throws Exception {
        ApiClient anonymous = new ApiClient(port);

        assertThat(anonymous.post(path(), "{\"answer\":\"never_seen\"}").statusCode()).isEqualTo(401);
        assertThat(anonymous.get("/api/skills/mastery").statusCode()).isEqualTo(401);
        assertThat(evidence()).isEmpty();
    }

    @Test
    void eachUserHasTheirOwnMastery() throws Exception {
        ApiClient bia = TestUsers.signIn(context, port);
        State anas = record(ana, "partially_mastered");

        assertThat(read(bia)).isEqualTo(new State("not_started", null, null));
        record(bia, "well_mastered");
        assertThat(read(ana)).isEqualTo(anas);
    }

    /** If the projection cannot be saved, the Evidence is not saved either. */
    @Test
    void evidenceIsRolledBackWhenTheProjectionFails() throws Exception {
        jdbc.execute("alter table user_skill_mastery add constraint test_reject check (state <> 'LEARNING') not valid");
        try {
            assertThat(ana.post(path(), "{\"answer\":\"well_mastered\"}").statusCode()).isEqualTo(500);
        } finally {
            jdbc.execute("alter table user_skill_mastery drop constraint test_reject");
        }
        assertThat(evidence()).isEmpty();
    }

    @Test
    void simultaneousRecordingsEndInTheStateOfTheLatestEvidence() throws Exception {
        // Login clears the CSRF token. Get the new one now, or each thread would fetch its own and overwrite the others'.
        read(ana);
        List<String> answers = List.of("never_seen", "seen_not_mastered", "partially_mastered", "well_mastered");
        List<Callable<State>> requests = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            String answer = answers.get(i % answers.size());
            requests.add(() -> record(ana, answer));
        }
        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            for (Future<State> result : executor.invokeAll(requests)) {
                result.get();
            }
        }

        List<Map<String, Object>> evidence = evidence();
        assertThat(evidence).hasSize(20);
        assertThat(read(ana).lastEvidenceId()).isEqualTo(evidence.getLast().get("id"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"never_seen", "seen_not_mastered", "partially_mastered", "well_mastered"})
    void previewMatchesWhatRecordingResultsInAndWritesNothing(String answer) throws Exception {
        List<Long> before = rowCounts();

        HttpResponse<String> preview = ana.post(PREVIEW, "{\"answers\":{\"" + slug + "\":\"" + answer + "\"}}");

        assertThat(preview.statusCode()).as(preview.body()).isEqualTo(200);
        assertThat(rowCounts()).isEqualTo(before);
        assertThat(preview.body())
                .isEqualTo("[{\"skill\":\"" + slug + "\",\"state\":\"" + record(ana, answer).state() + "\"}]");
    }

    /** The preview must hold also for someone who redoes the Diagnostic. */
    @Test
    void previewMatchesEvenWithEarlierEvidence() throws Exception {
        State earlier = record(ana, "partially_mastered");

        HttpResponse<String> preview = ana.post(PREVIEW, "{\"answers\":{\"" + slug + "\":\"never_seen\"}}");

        assertThat(read(ana)).isEqualTo(earlier);
        assertThat(preview.body()).contains("\"" + record(ana, "never_seen").state() + "\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"answers\":{\"SLUG\":\"mastered\"}}", "{\"answers\":{\"SLUG\":null}}",
            "{\"answers\":{\"SLUG\":2}}", "{\"answers\":{}}", "{\"answers\":[]}", "{}", "null", "", "{"})
    void previewRejectsAnInvalidBody(String body) throws Exception {
        HttpResponse<String> response = ana.post(PREVIEW, body.replace("SLUG", slug));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo("{\"error\":\"invalid_request\"}");
    }

    @Test
    void previewRejectsAnUnknownSkillAndRequiresASession() throws Exception {
        String body = "{\"answers\":{\"" + slug + "\":\"never_seen\",\"no-such-skill\":\"never_seen\"}}";

        HttpResponse<String> response = ana.post(PREVIEW, body);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo("{\"error\":\"invalid_skill\"}");
        assertThat(new ApiClient(port).post(PREVIEW, body).statusCode()).isEqualTo(401);
    }

    private List<Long> rowCounts() {
        return List.of(jdbc.queryForObject("select count(*) from evidence", Long.class),
                jdbc.queryForObject("select count(*) from user_skill_mastery", Long.class));
    }

    private String path() {
        return "/api/skills/" + slug + "/diagnostic";
    }

    /** Oldest first. */
    private List<Map<String, Object>> evidence() {
        return jdbc.queryForList("select * from evidence where skill_id = ? order by recorded_at", skill);
    }

    private long insert(String sql, Object... args) {
        return jdbc.queryForObject(sql + " returning id", Long.class, args);
    }

    private State record(ApiClient client, String answer) throws Exception {
        HttpResponse<String> response = client.post(path(), "{\"answer\":\"" + answer + "\"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return state(JsonPath.read(response.body(), "$"));
    }

    private State read(ApiClient client) throws Exception {
        HttpResponse<String> response = client.get("/api/skills/mastery");
        assertThat(response.statusCode()).isEqualTo(200);
        List<Map<String, String>> found = JsonPath.read(response.body(), "$[?(@.skill == '" + slug + "')]");
        assertThat(found).hasSize(1);
        return state(found.getFirst());
    }

    private static State state(Map<String, String> json) {
        String evidence = json.get("lastEvidenceId");
        String updatedAt = json.get("updatedAt");
        return new State(json.get("state"), evidence == null ? null : UUID.fromString(evidence),
                updatedAt == null ? null : Instant.parse(updatedAt));
    }

    record State(String state, UUID lastEvidenceId, Instant updatedAt) {
    }
}
