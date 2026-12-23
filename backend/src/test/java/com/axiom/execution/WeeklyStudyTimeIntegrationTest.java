package com.axiom.execution;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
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

/** Hours studied in the current week, through HTTP and a real Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, StudySessionIntegrationTest.TestClock.class})
class WeeklyStudyTimeIntegrationTest {

    private static final String SAO_PAULO = "America/Sao_Paulo";
    /** A Wednesday. */
    private static final Instant WEDNESDAY = Instant.parse("2026-01-07T15:00:00Z");

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    StudySessionIntegrationTest.MutableClock clock;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        createTopic("week-technical", "TECHNICAL");
        createTopic("week-english", "ENGLISH");
        clock.set(WEDNESDAY);
    }

    /** Not transactional, because the server runs in other threads. */
    @AfterEach
    void cleanUp() {
        jdbc.update("delete from study_sessions where topic_id in (select id from topics where slug like 'week-%')");
        for (String table : new String[] {"topics", "modules", "skills", "learning_tracks"}) {
            jdbc.update("delete from " + table + " where slug like 'week-%'");
        }
    }

    @Test
    void aWeekWithoutSessionsIsZero() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port, SAO_PAULO);

        assertThat(currentWeek(ana)).isEqualTo(Map.of("weekStart", "2026-01-05", "weekEnd", "2026-01-11",
                "timezone", SAO_PAULO, "totalSeconds", 0, "technicalSeconds", 0, "englishSeconds", 0));
    }

    @Test
    void sumsCompletedSessionsWithoutRoundingEachOneAndKeepsEnglishApart() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port);
        study(ana, "week-technical", Duration.ofMillis(90_600));
        study(ana, "week-technical", Duration.ofMillis(90_600));
        study(ana, "week-english", Duration.ofMinutes(30));

        assertThat(currentWeek(ana)).containsEntry("totalSeconds", 1981)
                .containsEntry("technicalSeconds", 181).containsEntry("englishSeconds", 1800);
    }

    @Test
    void pausesAndUnfinishedSessionsDoNotCount() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port);
        String id = start(ana, "week-technical");
        clock.advance(Duration.ofMinutes(10));
        post(ana, id, "pause");
        assertThat(currentWeek(ana)).containsEntry("totalSeconds", 0);

        clock.advance(Duration.ofMinutes(50));
        post(ana, id, "finish");
        start(ana, "week-technical");
        clock.advance(Duration.ofMinutes(5));

        assertThat(currentWeek(ana)).containsEntry("totalSeconds", 600);
    }

    /** Each session lasts one minute and ends at the given instant; {@code now} is still in the week of January 5. */
    @ParameterizedTest
    @CsvSource({
            // Monday 00:00 in Sao Paulo is 03:00 UTC.
            "America/Sao_Paulo, 2026-01-05T02:59:59Z, 0",
            "America/Sao_Paulo, 2026-01-05T03:00:00Z, 60",
            // Monday 00:00 in Tokyo is still Sunday 15:00 UTC.
            "Asia/Tokyo,        2026-01-04T14:59:59Z, 0",
            "Asia/Tokyo,        2026-01-04T15:00:00Z, 60",
            "UTC,               2026-01-04T23:59:59Z, 0",
            "UTC,               2026-01-05T00:00:00Z, 60",
            // Java means 3 hours ahead of UTC; Postgres would read it as 3 hours behind.
            "UTC+3,             2026-01-04T20:59:59Z, 0",
            "UTC+3,             2026-01-04T21:00:00Z, 60"})
    void theWeekStartsOnMondayAtMidnightOfTheUser(String timezone, Instant end, int seconds) throws Exception {
        ApiClient ana = TestUsers.signIn(context, port, timezone);
        clock.set(end.minusSeconds(60));
        study(ana, "week-technical", Duration.ofMinutes(1));
        clock.set(WEDNESDAY);

        assertThat(currentWeek(ana)).containsEntry("weekStart", "2026-01-05").containsEntry("totalSeconds", seconds);
    }

    @Test
    void theWeekEndsOnSundayAtMidnightOfTheUser() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port, SAO_PAULO);
        study(ana, "week-technical", Duration.ofMinutes(1));

        // Already Monday in UTC.
        clock.set(Instant.parse("2026-01-12T02:59:59Z"));
        assertThat(currentWeek(ana)).containsEntry("weekStart", "2026-01-05").containsEntry("totalSeconds", 60);
        clock.set(Instant.parse("2026-01-12T03:00:00Z"));
        assertThat(currentWeek(ana)).containsEntry("weekStart", "2026-01-12").containsEntry("totalSeconds", 0);
    }

    @Test
    void aSessionThatCrossesTheTurnBelongsWholeToTheWeekInWhichItEnded() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port, SAO_PAULO);
        // From Sunday 23:30 to Monday 00:30 in Sao Paulo.
        clock.set(Instant.parse("2026-01-05T02:30:00Z"));
        study(ana, "week-technical", Duration.ofHours(1));

        assertThat(currentWeek(ana)).containsEntry("weekStart", "2026-01-05").containsEntry("totalSeconds", 3600);
    }

    /** New York moved to daylight saving time on Sunday, March 8, 2026, so that week ends at 04:00 UTC, not 05:00. */
    @Test
    void theLimitsFollowDaylightSavingTime() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port, "America/New_York");
        clock.set(Instant.parse("2026-03-09T03:58:00Z"));
        study(ana, "week-technical", Duration.ofMinutes(1));
        assertThat(currentWeek(ana)).containsEntry("weekStart", "2026-03-02").containsEntry("totalSeconds", 60);

        clock.set(Instant.parse("2026-03-09T04:00:00Z"));
        assertThat(currentWeek(ana)).containsEntry("weekStart", "2026-03-09").containsEntry("totalSeconds", 0);
    }

    @Test
    void eachUserSeesOnlyTheirOwnHours() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port);
        ApiClient bia = TestUsers.signIn(context, port);
        study(ana, "week-technical", Duration.ofMinutes(20));

        assertThat(currentWeek(bia)).containsEntry("totalSeconds", 0);
        assertThat(new ApiClient(port).get("/api/sessions/current-week").statusCode()).isEqualTo(401);
    }

    private void study(ApiClient client, String topic, Duration duration) throws Exception {
        String id = start(client, topic);
        clock.advance(duration);
        post(client, id, "finish");
    }

    private static String start(ApiClient client, String topic) throws Exception {
        HttpResponse<String> response = client.post("/api/sessions", "{\"topicSlug\":\"" + topic + "\"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return JsonPath.read(response.body(), "$.id");
    }

    private static void post(ApiClient client, String id, String action) throws Exception {
        HttpResponse<String> response = client.post("/api/sessions/" + id + "/" + action, "");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    private static Map<String, Object> currentWeek(ApiClient client) throws Exception {
        HttpResponse<String> response = client.get("/api/sessions/current-week");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JsonPath.read(response.body(), "$");
    }

    private void createTopic(String slug, String kind) {
        long track = insert("insert into learning_tracks (slug, title, kind, sort_order) values (?, 'T', ?, 1)",
                slug, kind);
        long skill = insert("insert into skills (learning_track_id, slug, title, sort_order) values (?, ?, 'S', 1)",
                track, slug);
        long module = insert("insert into modules (skill_id, slug, title, sort_order) values (?, ?, 'M', 1)",
                skill, slug);
        insert("insert into topics (module_id, slug, title, difficulty, estimated_hours, sort_order)"
                + " values (?, ?, 'Topic', 'FOUNDATIONAL', 5, 1)", module, slug);
    }

    private long insert(String sql, Object... args) {
        return jdbc.queryForObject(sql + " returning id", Long.class, args);
    }
}
