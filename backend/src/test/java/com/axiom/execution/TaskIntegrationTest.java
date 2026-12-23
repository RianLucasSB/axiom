package com.axiom.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;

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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.axiom.TestcontainersConfiguration;
import com.axiom.identity.ApiClient;
import com.axiom.identity.TestUsers;

/** The plan of the day and its effect on Activities, through real login, HTTP and Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class TaskIntegrationTest {

    /** A Wednesday. */
    private static final String DAY = "2027-03-10";

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    ApiClient ana;
    long activity;

    @BeforeEach
    void setUp() throws Exception {
        ana = TestUsers.signIn(context, port);
        long track = insert("insert into learning_tracks (slug, title, kind, sort_order) values ('task-track', 'T', 'TECHNICAL', 1)");
        long skill = insert("insert into skills (learning_track_id, slug, title, sort_order)"
                + " values (?, 'task-skill', 'S', 1)", track);
        long module = insert("insert into modules (skill_id, slug, title, sort_order)"
                + " values (?, 'task-module', 'M', 1)", skill);
        long topic = insert("insert into topics (module_id, slug, title, difficulty, estimated_hours, sort_order)"
                + " values (?, 'task-topic', 'Topic', 'FOUNDATIONAL', 5, 1)", module);
        long resource = insert("insert into learning_resources (topic_id, type, title, priority, sort_order)"
                + " values (?, 'COURSE', 'Course', 'PRIMARY', 1)", topic);
        activity = insert("insert into activities (topic_id, learning_resource_id, type, title,"
                + " estimated_duration_minutes, priority, sort_order) values (?, ?, 'COURSE', 'Course', 300, 'HIGH', 1)",
                topic, resource);
    }

    /** Not transactional, because the server runs in other threads. */
    @AfterEach
    void cleanUp() {
        jdbc.update("delete from tasks");
        jdbc.update("delete from user_activity_statuses");
        jdbc.update("delete from activities");
        jdbc.update("delete from learning_resources where topic_id in (select id from topics where slug = 'task-topic')");
        jdbc.update("delete from topics where slug = 'task-topic'");
        jdbc.update("delete from modules where slug = 'task-module'");
        jdbc.update("delete from skills where slug = 'task-skill'");
        jdbc.update("delete from learning_tracks where slug = 'task-track'");
    }

    @Test
    void addingAnActivityToADayCreatesALinkedTask() throws Exception {
        HttpResponse<String> created = ana.post("/api/tasks", linked(DAY));

        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(created.body()).isEqualTo("""
                {"id":"%s","date":"2027-03-10","title":"Course","sourceActivityId":%d,"status":"PENDING"}"""
                .formatted(JsonPath.<String>read(created.body(), "$.id"), activity));
        assertThat(ana.get("/api/tasks?date=" + DAY).body()).isEqualTo("[" + created.body() + "]");
        assertThat(activityStatus(ana)).isEqualTo("NOT_STARTED");
    }

    @Test
    void linkedTaskMayHaveItsOwnTitleAndKeepsItWhenTheActivityChanges() throws Exception {
        createdId(ana.post("/api/tasks", """
                {"date":"2027-03-10","title":" Aulas 1 a 3 ","sourceActivityId":%d}""".formatted(activity)));
        createdId(ana.post("/api/tasks", linked("2027-03-11")));
        jdbc.update("update activities set title = 'Renamed'");

        assertThat(titles("week=" + DAY)).containsExactly("Aulas 1 a 3", "Course");
    }

    @Test
    void createsAStandaloneTask() throws Exception {
        HttpResponse<String> created = ana.post("/api/tasks", standalone(DAY, "Revisar currículo"));

        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(created.body())
                .contains("\"title\":\"Revisar currículo\"", "\"sourceActivityId\":null", "\"status\":\"PENDING\"");
    }

    @Test
    void activityEntersEachDayOnceButStandaloneTasksMayRepeat() throws Exception {
        createdId(ana.post("/api/tasks", linked(DAY)));

        assertError(ana.post("/api/tasks", linked(DAY)), 409, "activity_already_planned");
        createdId(ana.post("/api/tasks", linked("2027-03-11")));
        createdId(ana.post("/api/tasks", standalone(DAY, "Ler")));
        createdId(ana.post("/api/tasks", standalone(DAY, "Ler")));

        assertThat(titles("date=" + DAY)).containsExactly("Course", "Ler", "Ler");
    }

    @Test
    void listsADayAndAWeekFromMondayToSunday() throws Exception {
        assertThat(ana.get("/api/tasks?date=" + DAY).body()).isEqualTo("[]");
        for (String[] task : new String[][] {{"2027-03-15", "next monday"}, {"2027-03-14", "sunday"},
                {DAY, "wednesday 1"}, {"2027-03-08", "monday"}, {DAY, "wednesday 2"}, {"2027-03-07", "last sunday"}}) {
            createdId(ana.post("/api/tasks", standalone(task[0], task[1])));
        }

        assertThat(titles("date=" + DAY)).containsExactly("wednesday 1", "wednesday 2");
        for (String day : List.of("2027-03-08", DAY, "2027-03-14")) {
            assertThat(titles("week=" + day)).containsExactly("monday", "wednesday 1", "wednesday 2", "sunday");
        }
        assertThat(titles("week=2027-03-07")).containsExactly("last sunday");
    }

    @Test
    void acceptsTheFirstAndLastSupportedDates() throws Exception {
        for (String date : List.of("0001-01-01", "9999-12-31")) {
            createdId(ana.post("/api/tasks", standalone(date, date)));
            assertThat(titles("date=" + date)).containsExactly(date);
            assertThat(titles("week=" + date)).containsExactly(date);
        }
    }

    @Test
    void completingALinkedTaskCompletesTheActivityAndNothingElse() throws Exception {
        ApiClient bia = TestUsers.signIn(context, port);
        String id = createdId(ana.post("/api/tasks", linked(DAY)));

        for (int i = 0; i < 2; i++) {
            HttpResponse<String> done = setStatus(ana, id, "DONE");
            assertThat(done.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<String>read(done.body(), "$.status")).isEqualTo("DONE");
        }

        assertThat(activityStatus(ana)).isEqualTo("DONE");
        assertThat(activityStatus(bia)).isEqualTo("NOT_STARTED");
        for (String table : List.of("evidence", "user_skill_mastery", "user_topic_progress")) {
            assertThat(jdbc.queryForObject("select count(*) from " + table + " where user_id = ?::uuid",
                    Integer.class, userId(ana))).as(table).isZero();
        }
    }

    @Test
    void completingAnActivityThatWasInProgressReplacesItsStatus() throws Exception {
        jdbc.update("insert into user_activity_statuses (user_id, activity_id, status)"
                + " values (?::uuid, ?, 'IN_PROGRESS')", userId(ana), activity);

        setStatus(ana, createdId(ana.post("/api/tasks", linked(DAY))), "DONE");

        assertThat(activityStatus(ana)).isEqualTo("DONE");
    }

    @Test
    void completingAStandaloneTaskTouchesNoActivity() throws Exception {
        String id = createdId(ana.post("/api/tasks", standalone(DAY, "Ler")));

        assertThat(setStatus(ana, id, "DONE").statusCode()).isEqualTo(200);

        assertThat(jdbc.queryForObject("select count(*) from user_activity_statuses", Integer.class)).isZero();
    }

    @Test
    void reopeningOrRemovingATaskKeepsTheActivityDone() throws Exception {
        String id = createdId(ana.post("/api/tasks", linked(DAY)));
        setStatus(ana, id, "DONE");

        assertThat(setStatus(ana, id, "PENDING").body()).contains("\"status\":\"PENDING\"");
        assertThat(activityStatus(ana)).isEqualTo("DONE");

        assertThat(ana.delete("/api/tasks/" + id).statusCode()).isEqualTo(204);
        assertThat(ana.get("/api/tasks?date=" + DAY).body()).isEqualTo("[]");
        assertThat(activityStatus(ana)).isEqualTo("DONE");
        assertError(ana.delete("/api/tasks/" + id), 404, "not_found");
    }

    @Test
    void activityInAPlanCannotBeDeleted() throws Exception {
        String id = createdId(ana.post("/api/tasks", linked(DAY)));

        HttpResponse<String> refused = ana.delete("/api/topics/task-topic");
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("\"error\":\"in_use\"", "Há Tasks no plano do dia");
        assertThat(ana.get("/api/tasks?date=" + DAY).body()).contains(id);

        ana.delete("/api/tasks/" + id);
        assertThat(ana.delete("/api/topics/task-topic").statusCode()).isEqualTo(204);
    }

    @Test
    void rejectsAnUnknownActivity() throws Exception {
        assertError(ana.post("/api/tasks", """
                {"date":"2027-03-10","sourceActivityId":-1}"""), 400, "invalid_activity");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"date\":\"2027-03-10\"}",
            "{\"date\":\"2027-03-10\",\"title\":\"  \"}",
            "{\"date\":\"2027-03-10\",\"title\":\"a\\u0000b\"}",
            "{\"title\":\"X\"}",
            "{\"date\":\"2027-02-30\",\"title\":\"X\"}",
            "{\"date\":\"+10000-01-01\",\"title\":\"X\"}",
            "{\"date\":\"2027-03-10\",\"sourceActivityId\":\"abc\"}",
            "null",
            "{"})
    void rejectsAnInvalidTask(String body) throws Exception {
        assertError(ana.post("/api/tasks", body), 400, "invalid_request");
        assertThat(jdbc.queryForObject("select count(*) from tasks", Integer.class)).isZero();
    }

    @Test
    void limitsTheTitleLength() throws Exception {
        assertThat(ana.post("/api/tasks", standalone(DAY, "t".repeat(200))).statusCode()).isEqualTo(201);
        assertError(ana.post("/api/tasks", standalone(DAY, "t".repeat(201))), 400, "invalid_request");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "?date=", "?date=10/03/2027", "?date=2027-02-30", "?week=abc", "?week=0000-01-01",
            "?date=2027-03-10&week=2027-03-10"})
    void rejectsAnInvalidPeriod(String query) throws Exception {
        assertError(ana.get("/api/tasks" + query), 400, "invalid_request");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"status\":\"done\"}", "{\"status\":1}", "{\"status\":\"IN_PROGRESS\"}", "null"})
    void rejectsAnInvalidStatus(String body) throws Exception {
        String id = createdId(ana.post("/api/tasks", linked(DAY)));

        assertError(ana.put("/api/tasks/" + id + "/status", body), 400, "invalid_request");
        assertThat(ana.get("/api/tasks?date=" + DAY).body()).contains("PENDING");
        assertThat(activityStatus(ana)).isEqualTo("NOT_STARTED");
    }

    @Test
    void rejectsAnIdThatIsNotAUuid() throws Exception {
        assertError(ana.delete("/api/tasks/abc"), 400, "invalid_request");
    }

    @Test
    void anotherUserCannotReadOrChange() throws Exception {
        ApiClient bia = TestUsers.signIn(context, port);
        String biasTask = createdId(bia.post("/api/tasks", linked(DAY)));

        assertThat(ana.get("/api/tasks?date=" + DAY).body()).isEqualTo("[]");
        assertThat(ana.get("/api/tasks?week=" + DAY).body()).isEqualTo("[]");
        assertError(setStatus(ana, biasTask, "DONE"), 404, "not_found");
        assertError(ana.delete("/api/tasks/" + biasTask), 404, "not_found");
        assertError(setStatus(ana, UUID.randomUUID().toString(), "DONE"), 404, "not_found");

        assertThat(activityStatus(ana)).isEqualTo("NOT_STARTED");
        assertThat(bia.get("/api/tasks?date=" + DAY).body()).contains(biasTask, "PENDING");
        // The limit of once a day is per user.
        createdId(ana.post("/api/tasks", linked(DAY)));
    }

    @Test
    void requiresASession() throws Exception {
        ApiClient anonymous = new ApiClient(port);

        assertError(anonymous.get("/api/tasks?date=" + DAY), 401, "unauthenticated");
        assertError(anonymous.post("/api/tasks", standalone(DAY, "X")), 401, "unauthenticated");
    }

    @ParameterizedTest
    @ValueSource(strings = {"status = 'IN_PROGRESS'", "title = ' '", "source_activity_id = -1"})
    void databaseRejectsInvalidValues(String assignment) throws Exception {
        createdId(ana.post("/api/tasks", linked(DAY)));

        assertThatThrownBy(() -> jdbc.update("update tasks set " + assignment))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private String linked(String date) {
        return "{\"date\":\"%s\",\"sourceActivityId\":%d}".formatted(date, activity);
    }

    private static String standalone(String date, String title) {
        return "{\"date\":\"%s\",\"title\":\"%s\"}".formatted(date, title);
    }

    private static HttpResponse<String> setStatus(ApiClient client, String id, String status) throws Exception {
        return client.put("/api/tasks/" + id + "/status", "{\"status\":\"" + status + "\"}");
    }

    private List<String> titles(String query) throws Exception {
        HttpResponse<String> response = ana.get("/api/tasks?" + query);
        assertThat(response.statusCode()).isEqualTo(200);
        return JsonPath.read(response.body(), "$[*].title");
    }

    /** As the Activity listing shows it. */
    private static String activityStatus(ApiClient client) throws Exception {
        return JsonPath.read(client.get("/api/topics/task-topic/activities").body(), "$[0].status");
    }

    private static String userId(ApiClient client) throws Exception {
        return JsonPath.read(client.get("/api/me").body(), "$.id");
    }

    private static String createdId(HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return JsonPath.read(response.body(), "$.id");
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(response.body()).isEqualTo("{\"error\":\"" + code + "\"}");
    }

    private long insert(String sql, Object... args) {
        return jdbc.queryForObject(sql + " returning id", Long.class, args);
    }
}
