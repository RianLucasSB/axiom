package com.axiom.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.axiom.TestcontainersConfiguration;
import com.axiom.identity.ApiClient;
import com.axiom.identity.TestUsers;

/** Starting, pausing, resuming, finishing and reading Study Sessions, through HTTP and a real Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, StudySessionIntegrationTest.TestClock.class})
class StudySessionIntegrationTest {

    private static final String TOPIC = "session-topic";
    private static final String FROM_TOPIC = "{\"topicSlug\":\"" + TOPIC + "\"}";

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    MutableClock clock;

    @Autowired
    JdbcTemplate jdbc;

    long topic;
    long activity;
    ApiClient ana;

    @BeforeEach
    void setUp() throws Exception {
        long track = insert("insert into learning_tracks (slug, title, kind, sort_order)"
                + " values ('session-track', 'T', 'TECHNICAL', 1)");
        long skill = insert("insert into skills (learning_track_id, slug, title, sort_order)"
                + " values (?, 'session-skill', 'S', 1)", track);
        long module = insert("insert into modules (skill_id, slug, title, sort_order)"
                + " values (?, 'session-module', 'M', 1)", skill);
        topic = insert("insert into topics (module_id, slug, title, difficulty, estimated_hours, sort_order)"
                + " values (?, ?, 'Topic', 'FOUNDATIONAL', 5, 1)", module, TOPIC);
        activity = insert("insert into activities"
                + " (topic_id, type, title, estimated_duration_minutes, priority, sort_order)"
                + " values (?, 'COURSE', 'Course', 30, 'HIGH', 1)", topic);
        ana = TestUsers.signIn(context, port);
    }

    /** Not transactional, because the server runs in other threads. */
    @AfterEach
    void cleanUp() {
        jdbc.update("delete from study_sessions where topic_id = ?", topic);
        jdbc.update("delete from activities where topic_id = ?", topic);
        jdbc.update("delete from topics where id = ?", topic);
        jdbc.update("delete from modules where slug = 'session-module'");
        jdbc.update("delete from skills where slug = 'session-skill'");
        jdbc.update("delete from learning_tracks where slug = 'session-track'");
    }

    @Test
    void startingFromATopicCreatesASessionInProgress() throws Exception {
        HttpResponse<String> response = ana.post("/api/sessions",
                "{\"topicSlug\":\"" + TOPIC + "\",\"plannedDurationMinutes\":50}");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        assertThat(JsonPath.<Map<String, Object>>read(response.body(), "$"))
                .containsEntry("status", "in_progress")
                .containsEntry("topicSlug", TOPIC)
                .containsEntry("topicTitle", "Topic")
                .containsEntry("activityId", null)
                .containsEntry("activityTitle", null)
                .containsEntry("plannedDurationMinutes", 50)
                .containsEntry("actualDurationMinutes", null)
                .containsEntry("endedAt", null)
                .hasEntrySatisfying("startedAt", startedAt -> assertThat(startedAt).isNotNull());
        assertThat(jdbc.queryForMap("select status, topic_id from study_sessions where id = ?::uuid", id(response)))
                .containsEntry("status", "IN_PROGRESS").containsEntry("topic_id", topic);
    }

    @Test
    void startingFromAnActivityAlsoRecordsItsTopic() throws Exception {
        HttpResponse<String> response = ana.post("/api/sessions", "{\"activityId\":" + activity + "}");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        assertThat(JsonPath.<Map<String, Object>>read(response.body(), "$"))
                .containsEntry("topicSlug", TOPIC)
                .containsEntry("activityId", (int) activity)
                .containsEntry("activityTitle", "Course")
                .containsEntry("plannedDurationMinutes", null);
    }

    @ParameterizedTest
    @CsvSource({"PT25M59S, 25", "PT30S, 0"})
    void finishingRecordsTheEndAndTheWholeMinutesSinceTheStart(Duration elapsed, int minutes) throws Exception {
        String id = start(ana);
        clock.advance(elapsed);

        assertSession(finish(ana, id), "completed", elapsed.toSeconds(), minutes);
        assertThat(jdbc.queryForMap("""
                select status, actual_duration_minutes, ended_at > started_at as ended
                from study_sessions where id = ?::uuid""", id))
                .containsEntry("status", "COMPLETED")
                .containsEntry("actual_duration_minutes", minutes)
                .containsEntry("ended", true);
    }

    @Test
    void tenMinutesAPauseOfFiveAndTenMoreAreTwentyMinutes() throws Exception {
        String id = start(ana);
        clock.advance(Duration.ofMinutes(10));
        assertSession(post(ana, id, "pause"), "paused", 600, null);
        clock.advance(Duration.ofMinutes(5));
        assertSession(post(ana, id, "resume"), "in_progress", 600, null);
        clock.advance(Duration.ofMinutes(10));

        assertSession(finish(ana, id), "completed", 1200, 20);
    }

    @Test
    void finishingAPausedSessionDoesNotCountThePause() throws Exception {
        String id = start(ana);
        clock.advance(Duration.ofMinutes(10));
        post(ana, id, "pause");
        clock.advance(Duration.ofMinutes(5));

        assertSession(finish(ana, id), "completed", 600, 10);
        assertThat(jdbc.queryForMap("""
                select accumulated_ms, running_since, ended_at - started_at = interval '15 minutes' as whole
                from study_sessions where id = ?::uuid""", id))
                .containsEntry("accumulated_ms", 600_000L).containsEntry("running_since", null)
                .containsEntry("whole", true);
    }

    @Test
    void shortIntervalsAreNotRoundedAtEachPause() throws Exception {
        String id = start(ana);
        for (int i = 0; i < 4; i++) {
            clock.advance(Duration.ofMillis(15_900));
            post(ana, id, "pause");
            post(ana, id, "resume");
        }
        assertSession(finish(ana, id), "completed", 63, 1);
    }

    @Test
    void pausingOrResumingInTheWrongStateIsAConflict() throws Exception {
        String id = start(ana);
        assertError(post(ana, id, "resume"), 409, "session_not_paused");
        post(ana, id, "pause");
        assertError(post(ana, id, "pause"), 409, "session_not_in_progress");
        // A paused session is still the active one.
        assertError(ana.post("/api/sessions", FROM_TOPIC), 409, "session_already_in_progress");
        finish(ana, id);
        assertError(post(ana, id, "pause"), 409, "session_not_in_progress");
        assertError(post(ana, id, "resume"), 409, "session_not_paused");
    }

    @Test
    void someoneElsesSessionCannotBePausedOrResumed() throws Exception {
        ApiClient bia = TestUsers.signIn(context, port);
        String id = start(ana);
        assertError(post(bia, id, "pause"), 404, "not_found");
        post(ana, id, "pause");
        assertError(post(bia, id, "resume"), 404, "not_found");
        assertThat(post(ana, id, "resume").statusCode()).isEqualTo(200);
    }

    @Test
    void aSecondSessionIsAConflictUntilTheFirstIsFinished() throws Exception {
        String first = start(ana);

        assertError(ana.post("/api/sessions", FROM_TOPIC), 409, "session_already_in_progress");
        assertThat(sessionCount()).isEqualTo(1);

        finish(ana, first);
        assertThat(start(ana)).isNotEqualTo(first);
    }

    @Test
    void simultaneousStartsCreateOnlyOneSession() throws Exception {
        // Gets the CSRF token first; otherwise each thread would fetch its own and overwrite the others'.
        ana.get("/api/auth/methods");

        assertThat(simultaneously(8, () -> ana.post("/api/sessions", FROM_TOPIC).statusCode()))
                .containsOnlyOnce(201).containsOnly(201, 409);
        assertThat(sessionCount()).isEqualTo(1);
    }

    @Test
    void simultaneousFinishesFinishOnlyOnce() throws Exception {
        String id = start(ana);

        assertThat(simultaneously(8, () -> finish(ana, id).statusCode()))
                .containsOnlyOnce(200).containsOnly(200, 409);
    }

    @Test
    void finishingAgainIsAConflictAndKeepsTheRecord() throws Exception {
        String id = start(ana);
        finish(ana, id);
        Map<String, Object> saved = jdbc.queryForMap("select * from study_sessions where id = ?::uuid", id);

        assertError(finish(ana, id), 409, "session_not_in_progress");
        assertThat(jdbc.queryForMap("select * from study_sessions where id = ?::uuid", id)).isEqualTo(saved);
    }

    @Test
    void readingASessionMeasuresTheTimeInEachStateWithoutChangingIt() throws Exception {
        String id = start(ana);
        Map<String, Object> saved = jdbc.queryForMap("select * from study_sessions where id = ?::uuid", id);
        clock.advance(Duration.ofMinutes(10));
        assertSession(read(ana, id), "in_progress", 600, null);
        assertThat(jdbc.queryForMap("select * from study_sessions where id = ?::uuid", id)).isEqualTo(saved);

        post(ana, id, "pause");
        clock.advance(Duration.ofMinutes(5));
        assertSession(read(ana, id), "paused", 600, null);

        String finished = finish(ana, id).body();
        assertThat(read(ana, id).body()).isEqualTo(finished);
    }

    @Test
    void theActiveSessionIsTheOneInProgressOrPaused() throws Exception {
        assertThat(ana.get("/api/sessions/active").statusCode()).isEqualTo(204);

        String id = start(ana);
        assertThat(ana.get("/api/sessions/active").body()).isEqualTo(read(ana, id).body());
        post(ana, id, "pause");
        assertThat(ana.get("/api/sessions/active").body()).isEqualTo(read(ana, id).body());

        finish(ana, id);
        assertThat(ana.get("/api/sessions/active").statusCode()).isEqualTo(204);
    }

    @Test
    void someoneElsesSessionCannotBeRead() throws Exception {
        ApiClient bia = TestUsers.signIn(context, port);
        String id = start(ana);

        assertError(read(bia, id), 404, "not_found");
        assertThat(bia.get("/api/sessions/active").statusCode()).isEqualTo(204);
        assertError(read(ana, UUID.randomUUID().toString()), 404, "not_found");
        assertError(read(ana, "not-a-uuid"), 400, "invalid_request");
        assertThat(new ApiClient(port).get("/api/sessions/active").statusCode()).isEqualTo(401);
        assertThat(new ApiClient(port).get("/api/sessions/" + id).statusCode()).isEqualTo(401);
    }

    @Test
    void sessionsBelongToEachUser() throws Exception {
        ApiClient bia = TestUsers.signIn(context, port);
        String anas = start(ana);

        assertError(finish(bia, anas), 404, "not_found");
        // Ana's session does not count against Bia's limit.
        finish(bia, start(bia));
        assertThat(finish(ana, anas).statusCode()).isEqualTo(200);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "null", "", "{", "{\"topicSlug\":\"session-topic\",\"activityId\":1}",
            "{\"activityId\":\"x\"}", "{\"topicSlug\":\"session-topic\",\"plannedDurationMinutes\":0}",
            "{\"topicSlug\":\"session-topic\",\"plannedDurationMinutes\":1441}"})
    void invalidBodyIsRejected(String body) throws Exception {
        assertError(ana.post("/api/sessions", body), 400, "invalid_request");
        assertThat(sessionCount()).isZero();
    }

    @Test
    void unknownTopicActivityOrSessionIsRejected() throws Exception {
        assertError(ana.post("/api/sessions", "{\"topicSlug\":\"no-such-topic\"}"), 400, "invalid_topic");
        assertError(ana.post("/api/sessions", "{\"topicSlug\":\"\\u0000\"}"), 400, "invalid_topic");
        assertError(ana.post("/api/sessions", "{\"activityId\":-1}"), 400, "invalid_activity");
        assertError(finish(ana, UUID.randomUUID().toString()), 404, "not_found");
        assertError(finish(ana, "not-a-uuid"), 400, "invalid_request");
    }

    @Test
    void withoutASignedInUserNothingIsWritten() throws Exception {
        assertThat(new ApiClient(port).post("/api/sessions", FROM_TOPIC).statusCode()).isEqualTo(401);
        assertThat(sessionCount()).isZero();
    }

    @Test
    void databaseRejectsASecondSessionInProgress() throws Exception {
        start(ana);

        assertThatThrownBy(() -> jdbc.update("""
                insert into study_sessions (user_id, topic_id, status, started_at, running_since)
                select user_id, topic_id, 'IN_PROGRESS', now(), now() from study_sessions where topic_id = ?""", topic))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("study_sessions_one_active_per_user_idx");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "status = 'OTHER'                                     | study_sessions_status_check",
            "status = 'COMPLETED'                                 | study_sessions_completed_check",
            "status = 'PAUSED'                                    | study_sessions_timer_check",
            "accumulated_ms = -1                                  | study_sessions_accumulated_ms_check",
            "ended_at = now()                                     | study_sessions_completed_check",
            "status = 'COMPLETED', ended_at = now()               | study_sessions_completed_check",
            "status = 'COMPLETED', actual_duration_minutes = 0, running_since = null, ended_at = started_at - interval '1 minute' | study_sessions_ended_at_check",
            "status = 'COMPLETED', actual_duration_minutes = -1, ended_at = now() | study_sessions_actual_duration_minutes_check",
            "planned_duration_minutes = 0                         | study_sessions_planned_duration_minutes_check"})
    void databaseRejectsInconsistentSessions(String assignment, String constraint) throws Exception {
        String id = start(ana);

        assertThatThrownBy(() -> jdbc.update("update study_sessions set " + assignment + " where id = ?::uuid", id))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining(constraint);
    }

    private static String start(ApiClient client) throws Exception {
        HttpResponse<String> response = client.post("/api/sessions", FROM_TOPIC);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return id(response);
    }

    private static HttpResponse<String> read(ApiClient client, String id) throws Exception {
        return client.get("/api/sessions/" + id);
    }

    private static HttpResponse<String> finish(ApiClient client, String id) throws Exception {
        return post(client, id, "finish");
    }

    private static HttpResponse<String> post(ApiClient client, String id, String action) throws Exception {
        return client.post("/api/sessions/" + id + "/" + action, "");
    }

    private void assertSession(HttpResponse<String> response, String status, long elapsedSeconds, Integer minutes) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(JsonPath.<Map<String, Object>>read(response.body(), "$"))
                .containsEntry("status", status)
                .containsEntry("elapsedSeconds", (int) elapsedSeconds)
                .containsEntry("actualDurationMinutes", minutes)
                .containsEntry("serverTime", clock.instant().toString())
                .containsEntry("endedAt", minutes == null ? null : clock.instant().toString());
    }

    private static String id(HttpResponse<String> response) {
        return JsonPath.read(response.body(), "$.id");
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(response.body()).isEqualTo("{\"error\":\"" + code + "\"}");
    }

    private int sessionCount() {
        return jdbc.queryForObject("select count(*) from study_sessions where topic_id = ?", Integer.class, topic);
    }

    private static List<Integer> simultaneously(int times, Callable<Integer> request)
            throws Exception {
        CountDownLatch ready = new CountDownLatch(times);
        List<Integer> results = new ArrayList<>();
        try (ExecutorService threads = Executors.newFixedThreadPool(times)) {
            List<Future<Integer>> pending = new ArrayList<>();
            for (int i = 0; i < times; i++) {
                pending.add(threads.submit(() -> {
                    ready.countDown();
                    ready.await();
                    return request.call();
                }));
            }
            for (Future<Integer> result : pending) {
                results.add(result.get());
            }
        }
        return results;
    }

    private long insert(String sql, Object... args) {
        return jdbc.queryForObject(sql + " returning id", Long.class, args);
    }

    @TestConfiguration
    static class TestClock {

        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock();
        }
    }

    /** Stands still until told to move. */
    static class MutableClock extends Clock {

        private volatile Instant now = Instant.parse("2026-01-05T12:00:00.123Z");

        void set(Instant instant) {
            now = instant;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(now, zone);
        }
    }
}
