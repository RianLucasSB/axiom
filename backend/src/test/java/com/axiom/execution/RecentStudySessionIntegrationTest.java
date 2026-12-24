package com.axiom.execution;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

/** Recent history of Study Sessions, through HTTP and a real Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, StudySessionIntegrationTest.TestClock.class})
class RecentStudySessionIntegrationTest {

    private static final String TOPIC = "recent-topic";
    private static final String FROM_TOPIC = "\"topicSlug\":\"" + TOPIC + "\"";

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    StudySessionIntegrationTest.MutableClock clock;

    @Autowired
    JdbcTemplate jdbc;

    private long activityId;

    @BeforeEach
    void setUp() {
        long track = insert("insert into learning_tracks (slug, title, kind, sort_order)"
                + " values ('recent-track', 'T', 'TECHNICAL', 1)");
        long skill = insert("insert into skills (learning_track_id, slug, title, sort_order)"
                + " values (?, 'recent-skill', 'S', 1)", track);
        long module = insert("insert into modules (skill_id, slug, title, sort_order)"
                + " values (?, 'recent-module', 'M', 1)", skill);
        long topic = insert("insert into topics (module_id, slug, title, difficulty, estimated_hours, sort_order)"
                + " values (?, '" + TOPIC + "', 'Topic', 'FOUNDATIONAL', 5, 1)", module);
        activityId = insert("insert into activities (topic_id, type, title, estimated_duration_minutes, priority,"
                + " sort_order) values (?, 'VIDEO', 'Shared title', 30, 'HIGH', 1)", topic);
        clock.set(Instant.parse("2026-01-07T15:00:00Z"));
    }

    /** Not transactional, because the server runs in other threads. */
    @AfterEach
    void cleanUp() {
        jdbc.update("delete from study_sessions where topic_id in (select id from topics where slug = ?)", TOPIC);
        jdbc.update("delete from user_activity_overrides where activity_id = ?", activityId);
        jdbc.update("delete from activities where id = ?", activityId);
        for (String table : new String[] {"topics", "modules", "skills", "learning_tracks"}) {
            jdbc.update("delete from " + table + " where slug like 'recent-%'");
        }
    }

    @Test
    void withoutCompletedSessionsTheListIsEmpty() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port);
        assertThat(recent(ana)).isEmpty();

        String id = start(ana, FROM_TOPIC);
        assertThat(recent(ana)).as("in progress").isEmpty();
        post(ana, id, "pause");
        assertThat(recent(ana)).as("paused").isEmpty();
        post(ana, id, "finish");
        assertThat(recent(ana)).extracting("id").containsExactly(id);
    }

    @Test
    void listsOnlyTheLastSessionsMostRecentlyFinishedFirst() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port);
        for (int minutes = 1; minutes <= RecentStudySessionRepository.LIMIT + 2; minutes++) {
            study(ana, FROM_TOPIC, Duration.ofMinutes(minutes));
        }

        assertThat(recent(ana)).extracting("actualDurationMinutes").containsExactly(7, 6, 5, 4, 3);
    }

    @Test
    void showsPlannedAndActualDurationWithoutPauses() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port);
        String id = start(ana, "\"activityId\":" + activityId + ",\"plannedDurationMinutes\":45");
        clock.advance(Duration.ofMinutes(20));
        post(ana, id, "pause");
        clock.advance(Duration.ofMinutes(60));
        post(ana, id, "finish");

        assertThat(recent(ana)).containsExactly(Map.of("id", id, "topicSlug", TOPIC, "topicTitle", "Topic",
                "activityTitle", "Shared title", "endedOn", "2026-01-07", "plannedDurationMinutes", 45,
                "actualDurationMinutes", 20));
    }

    @Test
    void withoutPlanAndActivityBothAreNull() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port);
        study(ana, FROM_TOPIC, Duration.ofSeconds(30));

        assertThat(recent(ana)).singleElement().satisfies(session -> assertThat(session)
                .containsEntry("plannedDurationMinutes", null).containsEntry("activityTitle", null)
                .containsEntry("actualDurationMinutes", 0));
    }

    @ParameterizedTest
    @CsvSource({
            "America/Sao_Paulo, 2026-01-08T02:59:59Z, 2026-01-07",
            "America/Sao_Paulo, 2026-01-08T03:00:00Z, 2026-01-08",
            "Asia/Tokyo,        2026-01-07T15:00:00Z, 2026-01-08",
            // Java means 3 hours ahead of UTC; Postgres would read it as 3 hours behind.
            "UTC+3,             2026-01-07T21:00:00Z, 2026-01-08"})
    void theDateIsTheDayTheSessionEndedForTheUser(String timezone, Instant end, String date) throws Exception {
        ApiClient ana = TestUsers.signIn(context, port, timezone);
        clock.set(end.minusSeconds(60));
        study(ana, FROM_TOPIC, Duration.ofMinutes(1));

        assertThat(recent(ana)).extracting("endedOn").containsExactly(date);
    }

    @Test
    void theActivityAppearsAsTheUserEditedItAndTheSessionSurvivesItsRemoval() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port);
        ApiClient bia = TestUsers.signIn(context, port);
        study(ana, "\"activityId\":" + activityId, Duration.ofMinutes(10));
        study(bia, "\"activityId\":" + activityId, Duration.ofMinutes(10));

        assertThat(ana.put("/api/activities/" + activityId, """
                {"type":"VIDEO","title":"Ana's title","estimatedDurationMinutes":30,"priority":"HIGH"}""")
                .statusCode()).isEqualTo(200);
        assertThat(recent(ana)).extracting("activityTitle").containsExactly("Ana's title");

        assertThat(ana.delete("/api/activities/" + activityId).statusCode()).isEqualTo(204);
        assertThat(recent(ana)).singleElement().satisfies(session -> assertThat(session)
                .containsEntry("activityTitle", null).containsEntry("actualDurationMinutes", 10));
        assertThat(recent(bia)).extracting("activityTitle").containsExactly("Shared title");
    }

    @Test
    void eachUserSeesOnlyTheirOwnSessions() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port);
        ApiClient bia = TestUsers.signIn(context, port);
        study(ana, FROM_TOPIC, Duration.ofMinutes(20));

        assertThat(recent(bia)).isEmpty();
        assertThat(new ApiClient(port).get("/api/sessions/recent").statusCode()).isEqualTo(401);
    }

    private void study(ApiClient client, String fields, Duration duration) throws Exception {
        String id = start(client, fields);
        clock.advance(duration);
        post(client, id, "finish");
    }

    private static String start(ApiClient client, String fields) throws Exception {
        HttpResponse<String> response = client.post("/api/sessions", "{" + fields + "}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return JsonPath.read(response.body(), "$.id");
    }

    private static void post(ApiClient client, String id, String action) throws Exception {
        HttpResponse<String> response = client.post("/api/sessions/" + id + "/" + action, "");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    private static List<Map<String, Object>> recent(ApiClient client) throws Exception {
        HttpResponse<String> response = client.get("/api/sessions/recent");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JsonPath.read(response.body(), "$.sessions");
    }

    private long insert(String sql, Object... args) {
        return jdbc.queryForObject(sql + " returning id", Long.class, args);
    }
}
