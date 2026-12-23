package com.axiom.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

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

/** Creating, editing and removing Activities, always with a second user who must not notice anything. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class ActivityEditIntegrationTest {

    private static final String TOPIC = "editing-topic";
    private static final String PATH = "/api/topics/" + TOPIC + "/activities";
    private static final String VALUES = body("PRACTICE", "Mine", "45", "MEDIUM");
    private static final String DONE = "{\"status\":\"DONE\"}";

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    ActivityCatalog catalog;

    @Autowired
    JdbcTemplate jdbc;

    ApiClient ana;
    ApiClient bia;
    long topic;
    /** Generated from a primary resource. */
    long shared;

    @BeforeEach
    void createSharedActivity() throws Exception {
        long track = insert("insert into learning_tracks (slug, title, kind, sort_order) values ('editing-track', 'T', 'TECHNICAL', 1)");
        long skill = insert("insert into skills (learning_track_id, slug, title, sort_order)"
                + " values (?, 'editing-skill', 'S', 1)", track);
        long module = insert("insert into modules (skill_id, slug, title, sort_order)"
                + " values (?, 'editing-module', 'M', 1)", skill);
        topic = insert("insert into topics (module_id, slug, title, difficulty, estimated_hours, sort_order)"
                + " values (?, ?, 'Topic', 'FOUNDATIONAL', 2, 1)", module, TOPIC);
        insert("insert into learning_resources (topic_id, type, title, priority, sort_order)"
                + " values (?, 'COURSE', 'Shared', 'PRIMARY', 1)", topic);
        catalog.generateFromPrimaryResources();
        shared = jdbc.queryForObject("select id from activities where topic_id = ?", Long.class, topic);
        ana = TestUsers.signIn(context, port);
        bia = TestUsers.signIn(context, port);
    }

    /** Not transactional, because the server runs in other threads. Deleting the users must take their data along. */
    @AfterEach
    void deleteEverything() throws Exception {
        for (ApiClient client : List.of(ana, bia)) {
            jdbc.update("delete from users where id = ?::uuid", id(client));
        }
        jdbc.update("delete from activities where topic_id = ?", topic);
        jdbc.update("delete from learning_resources where topic_id = ?", topic);
        jdbc.update("delete from topics where id = ?", topic);
        jdbc.update("delete from modules where slug = 'editing-module'");
        jdbc.update("delete from skills where slug = 'editing-skill'");
        jdbc.update("delete from learning_tracks where slug = 'editing-track'");
    }

    @Test
    void createdActivityPersistsForItsOwnerOnly() throws Exception {
        HttpResponse<String> created = ana.post(PATH, body("PRACTICE", "  Mine ", "45", "MEDIUM"));

        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(JsonPath.<Map<String, Object>>read(created.body(), "$")).containsEntry("title", "Mine")
                .containsEntry("type", "PRACTICE").containsEntry("estimatedDurationMinutes", 45)
                .containsEntry("priority", "MEDIUM").containsEntry("status", "NOT_STARTED");
        assertThat(JsonPath.<Map<String, Object>>read(ana.get(PATH).body(), "$[1]"))
                .isEqualTo(JsonPath.read(created.body(), "$"));
        assertThat(titles(bia)).containsExactly("Shared");
        assertThat(ana.post("/api/topics/unknown/activities", VALUES).statusCode()).isEqualTo(404);
    }

    @Test
    void ownActivityIsEditedAndRemoved() throws Exception {
        long mine = create(ana);

        HttpResponse<String> updated = ana.put(path(mine), body("BOOK", "Renamed", "60000", "HIGH"));
        assertThat(updated.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<Map<String, Object>>read(updated.body(), "$")).containsEntry("type", "BOOK")
                .containsEntry("title", "Renamed").containsEntry("estimatedDurationMinutes", 60000)
                .containsEntry("priority", "HIGH");
        assertThat(titles(ana)).containsExactly("Shared", "Renamed");

        assertThat(ana.delete(path(mine)).statusCode()).isEqualTo(204);
        assertThat(titles(ana)).containsExactly("Shared");
        assertError(ana.delete(path(mine)), 404, "not_found");
        assertError(ana.put(path(mine), VALUES), 404, "not_found");
    }

    @Test
    void editingASharedActivityIsPersonalAndSurvivesTheGeneration() throws Exception {
        setDone(ana, shared);
        assertThat(ana.put(path(shared), VALUES).statusCode()).isEqualTo(200);
        assertThat(ana.put(path(shared), body("PRACTICE", "Mine again", "50", "LOW")).statusCode()).isEqualTo(200);

        // The generation has a change to apply, so it does write to the shared row.
        jdbc.update("update learning_resources set title = 'Shared v2' where topic_id = ?", topic);
        assertThat(catalog.generateFromPrimaryResources()).isEqualTo(1);

        assertThat(JsonPath.<Map<String, Object>>read(ana.get(PATH).body(), "$[0]"))
                .containsEntry("id", (int) shared).containsEntry("title", "Mine again")
                .containsEntry("type", "PRACTICE").containsEntry("estimatedDurationMinutes", 50)
                .containsEntry("priority", "LOW").containsEntry("status", "DONE");
        assertThat(JsonPath.<Map<String, Object>>read(bia.get(PATH).body(), "$[0]"))
                .containsEntry("title", "Shared v2").containsEntry("type", "COURSE")
                .containsEntry("estimatedDurationMinutes", 120).containsEntry("priority", "HIGH");
    }

    @Test
    void removingASharedActivityIsPersonalAndSurvivesTheGeneration() throws Exception {
        setDone(bia, shared);
        assertThat(ana.put(path(shared), VALUES).statusCode()).isEqualTo(200);
        assertThat(ana.delete(path(shared)).statusCode()).isEqualTo(204);

        jdbc.update("update learning_resources set title = 'Shared v2' where topic_id = ?", topic);
        assertThat(catalog.generateFromPrimaryResources()).isEqualTo(1);

        assertThat(titles(ana)).isEmpty();
        assertThat(JsonPath.<List<String>>read(bia.get(PATH).body(), "$[*].status")).containsExactly("DONE");
        assertThat(titles(bia)).containsExactly("Shared v2");
        assertNotUsable(ana, shared);
    }

    @Test
    void someoneElsesActivityLooksLikeOneThatDoesNotExist() throws Exception {
        long mine = create(ana);

        assertNotUsable(bia, mine);

        assertThat(titles(ana)).containsExactly("Shared", "Mine");
        assertThat(count("tasks") + count("study_sessions") + count("user_activity_statuses")).isZero();
        assertThat(suggested(ana)).containsExactly("Shared", "Mine");
        assertThat(suggested(bia)).containsExactly("Shared");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void removingKeepsSessionsAndTasksWithoutTheLink(boolean owned) throws Exception {
        long activity = owned ? create(ana) : shared;
        String title = owned ? "Mine" : "Shared";
        String finished = start(ana, activity);
        assertThat(ana.post("/api/sessions/" + finished + "/finish", "").statusCode()).isEqualTo(200);
        // As if it had taken 25 minutes.
        jdbc.update("update study_sessions set accumulated_ms = 1500000, actual_duration_minutes = 25 where id = ?::uuid",
                finished);
        String active = start(ana, activity);
        String task = plan(ana, activity);
        assertThat(ana.put("/api/tasks/" + task + "/status", DONE).statusCode()).isEqualTo(200);
        String othersSession = owned ? null : start(bia, activity);
        if (!owned) {
            plan(bia, activity);
        }

        assertThat(ana.delete(path(activity)).statusCode()).isEqualTo(204);

        assertThat(JsonPath.<Map<String, Object>>read(ana.get("/api/sessions/" + finished).body(), "$"))
                .containsEntry("activityId", null).containsEntry("activityTitle", null)
                .containsEntry("topicSlug", TOPIC).containsEntry("actualDurationMinutes", 25)
                .containsEntry("status", "completed");
        assertThat(ana.post("/api/sessions/" + active + "/finish", "").statusCode()).isEqualTo(200);
        assertThat(JsonPath.<Map<String, Object>>read(ana.get("/api/tasks?date=2027-03-10").body(), "$[0]"))
                .containsEntry("id", task).containsEntry("title", title).containsEntry("status", "DONE")
                .containsEntry("sourceActivityId", null);
        if (!owned) {
            assertThat(JsonPath.<Integer>read(bia.get("/api/sessions/" + othersSession).body(), "$.activityId"))
                    .isEqualTo((int) shared);
            assertThat(JsonPath.<Integer>read(bia.get("/api/tasks?date=2027-03-10").body(), "$[0].sourceActivityId"))
                    .isEqualTo((int) shared);
        }
    }

    @Test
    void editedTitleReachesSessionsAndNewTasks() throws Exception {
        String session = start(ana, shared);
        ana.put(path(shared), VALUES);

        assertThat(JsonPath.<String>read(ana.get("/api/sessions/" + session).body(), "$.activityTitle"))
                .isEqualTo("Mine");
        plan(ana, shared);
        assertThat(JsonPath.<String>read(ana.get("/api/tasks?date=2027-03-10").body(), "$[0].title"))
                .isEqualTo("Mine");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void removedActivityNoLongerPutsTheTopicInProgress(boolean owned) throws Exception {
        long activity = owned ? create(ana) : shared;
        setDone(ana, activity);
        assertThat(topicStatus(ana)).isEqualTo("in_progress");
        assertThat(topicStatus(bia)).isEqualTo("not_started");

        ana.delete(path(activity));

        assertThat(topicStatus(ana)).isEqualTo("not_started");
        assertThat(JsonPath.<Boolean>read(ana.get("/api/activities/next").body(), "$.topics[0].inProgress")).isFalse();
    }

    /** ADR-0003. Compares whole rows, so an update that keeps the number of rows is caught too. */
    @Test
    void masteryEvidenceAndSavedTopicProgressNeverChange() throws Exception {
        assertThat(ana.post("/api/skills/editing-skill/diagnostic", "{\"answer\":\"seen_not_mastered\"}").statusCode())
                .isEqualTo(201);
        ana.put("/api/topics/" + TOPIC + "/progress", "{\"status\":\"done\"}");
        List<Object> before = rowsNotToTouch();

        long mine = create(ana);
        setDone(ana, mine);
        ana.put(path(mine), VALUES);
        ana.put(path(shared), VALUES);
        ana.delete(path(mine));
        ana.delete(path(shared));

        assertThat(rowsNotToTouch()).isEqualTo(before);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.5", "60001", "null", "\"abc\"", "1e400"})
    void rejectsAnInvalidDuration(String minutes) throws Exception {
        assertRejected(body("BOOK", "Title", minutes, "HIGH"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "null", "{", "",
            "{\"type\":\"OTHER\",\"title\":\"T\",\"estimatedDurationMinutes\":1,\"priority\":\"HIGH\"}",
            "{\"type\":1,\"title\":\"T\",\"estimatedDurationMinutes\":1,\"priority\":\"HIGH\"}",
            "{\"type\":\"BOOK\",\"title\":\"  \",\"estimatedDurationMinutes\":1,\"priority\":\"HIGH\"}",
            "{\"type\":\"BOOK\",\"title\":\"a\\u0000b\",\"estimatedDurationMinutes\":1,\"priority\":\"HIGH\"}",
            "{\"type\":\"BOOK\",\"title\":\"T\",\"estimatedDurationMinutes\":1,\"priority\":\"high\"}"})
    void rejectsAnInvalidBody(String body) throws Exception {
        assertRejected(body);
    }

    @Test
    void titleHasALimit() throws Exception {
        assertRejected(body("BOOK", "a".repeat(201), "1", "HIGH"));
        assertThat(ana.post(PATH, body("BOOK", "a".repeat(200), "1", "HIGH")).statusCode()).isEqualTo(201);
    }

    @Test
    void requiresASession() throws Exception {
        ApiClient anonymous = new ApiClient(port);

        assertError(anonymous.post(PATH, VALUES), 401, "unauthenticated");
        assertError(anonymous.put(path(shared), VALUES), 401, "unauthenticated");
        assertError(anonymous.delete(path(shared)), 401, "unauthenticated");
        assertError(ana.delete("/api/activities/abc"), 400, "invalid_request");
    }

    @Test
    void personalChangesKeepTheTopicFromBeingDeleted() throws Exception {
        ana.delete(path(shared));
        assertThat(bia.delete("/api/topics/" + TOPIC).body())
                .contains("in_use").contains("editou ou removeu Activities deste Topic");
        assertThat(titles(bia)).containsExactly("Shared");
    }

    @Test
    void databaseRefusesAnIncompleteChangeAndAnOwnerOnAGeneratedActivity() throws Exception {
        String user = id(ana);
        assertThatThrownBy(() -> jdbc.update("insert into user_activity_overrides (user_id, activity_id, title)"
                + " values (?::uuid, ?, 'Only a title')", user, shared))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("update activities set user_id = ?::uuid where id = ?", user, shared))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void assertRejected(String body) throws Exception {
        assertError(ana.post(PATH, body), 400, "invalid_request");
        assertError(ana.put(path(shared), body), 400, "invalid_request");
        assertThat(titles(ana)).containsExactly("Shared");
    }

    /** Every way to reach an Activity by its id. */
    private static void assertNotUsable(ApiClient client, long activity) throws Exception {
        assertError(client.put(path(activity), VALUES), 404, "not_found");
        assertError(client.delete(path(activity)), 404, "not_found");
        assertError(client.put(path(activity) + "/status", DONE), 404, "not_found");
        assertError(client.post("/api/sessions", "{\"activityId\":" + activity + "}"), 400, "invalid_activity");
        assertError(client.post("/api/tasks", "{\"date\":\"2027-03-10\",\"sourceActivityId\":" + activity + "}"), 400,
                "invalid_activity");
    }

    private static long create(ApiClient client) throws Exception {
        return JsonPath.<Integer>read(client.post(PATH, VALUES).body(), "$.id");
    }

    private static void setDone(ApiClient client, long activity) throws Exception {
        assertThat(client.put(path(activity) + "/status", DONE).statusCode()).isEqualTo(200);
    }

    private static String start(ApiClient client, long activity) throws Exception {
        return JsonPath.read(client.post("/api/sessions", "{\"activityId\":" + activity + "}").body(), "$.id");
    }

    private static String plan(ApiClient client, long activity) throws Exception {
        return JsonPath.read(client.post("/api/tasks",
                "{\"date\":\"2027-03-10\",\"sourceActivityId\":" + activity + "}").body(), "$.id");
    }

    private static List<String> titles(ApiClient client) throws Exception {
        return JsonPath.read(client.get(PATH).body(), "$[*].title");
    }

    private static List<String> suggested(ApiClient client) throws Exception {
        return JsonPath.read(client.get("/api/activities/next").body(), "$.topics[*].activities[*].title");
    }

    private static String topicStatus(ApiClient client) throws Exception {
        return JsonPath.read(client.get("/api/topics/" + TOPIC).body(), "$.progress.status");
    }

    private static String id(ApiClient client) throws Exception {
        return JsonPath.read(client.get("/api/me").body(), "$.id");
    }

    private static String path(long activity) {
        return "/api/activities/" + activity;
    }

    private static String body(String type, String title, String minutes, String priority) {
        return "{\"type\":\"" + type + "\",\"title\":\"" + title + "\",\"estimatedDurationMinutes\":" + minutes
                + ",\"priority\":\"" + priority + "\"}";
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(response.body()).isEqualTo("{\"error\":\"" + code + "\"}");
    }

    private List<Object> rowsNotToTouch() throws Exception {
        String user = id(ana);
        return List.of(jdbc.queryForList("select * from evidence where user_id = ?::uuid", user),
                jdbc.queryForList("select * from user_skill_mastery where user_id = ?::uuid", user),
                jdbc.queryForList("select * from user_topic_progress where user_id = ?::uuid", user));
    }

    private int count(String table) throws Exception {
        return jdbc.queryForObject("select count(*) from " + table + " where user_id in (?::uuid, ?::uuid)",
                Integer.class, id(ana), id(bia));
    }

    private long insert(String sql, Object... args) {
        return jdbc.queryForObject(sql + " returning id", Long.class, args);
    }
}
