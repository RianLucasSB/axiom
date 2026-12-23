package com.axiom.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.util.List;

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
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;

import com.axiom.TestcontainersConfiguration;
import com.axiom.identity.ApiClient;
import com.axiom.identity.TestUsers;

/** Generation, listing and per-user status of Activities, through HTTP and a real Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class ActivityIntegrationTest {

    private static final String TOPIC = "execution-topic";
    private static final String PATH = "/api/topics/" + TOPIC + "/activities";

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    ActivityCatalog catalog;

    @Autowired
    ActivityRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    long topic;

    @BeforeEach
    void createTopic() {
        long track = insert("insert into learning_tracks (slug, title, kind, sort_order) values ('execution-track', 'T', 'TECHNICAL', 1)");
        long skill = insert("insert into skills (learning_track_id, slug, title, sort_order)"
                + " values (?, 'execution-skill', 'S', 1)", track);
        long module = insert("insert into modules (skill_id, slug, title, sort_order)"
                + " values (?, 'execution-module', 'M', 1)", skill);
        topic = insert("insert into topics (module_id, slug, title, difficulty, estimated_hours, sort_order)"
                + " values (?, ?, 'Topic', 'FOUNDATIONAL', 5, 1)", module, TOPIC);
    }

    /** Not transactional, because the server runs in other threads. */
    @AfterEach
    void deleteCurriculum() {
        jdbc.update("delete from tasks");
        jdbc.update("delete from user_topic_progress where topic_id = ?", topic);
        jdbc.update("delete from user_activity_statuses");
        jdbc.update("delete from activities");
        jdbc.update("delete from learning_resources where topic_id = ?", topic);
        jdbc.update("delete from topics where id = ?", topic);
        jdbc.update("delete from modules where slug = 'execution-module'");
        jdbc.update("delete from skills where slug = 'execution-skill'");
        jdbc.update("delete from learning_tracks where slug = 'execution-track'");
    }

    @Test
    void generatesOneActivityPerPrimaryResource() throws Exception {
        resource("Second", "VIDEO", "PRIMARY", 2);
        resource("First", "COURSE", "PRIMARY", 1);
        resource("Extra", "BOOK", "COMPLEMENTARY", 3);
        resource("Exercise", "PRACTICE", "PRACTICE", 4);

        assertThat(catalog.generateFromPrimaryResources()).isEqualTo(2);

        String body = list(TestUsers.signIn(context, port)).body();
        assertThat(JsonPath.<List<String>>read(body, "$[*].title")).containsExactly("First", "Second");
        assertThat(JsonPath.<List<String>>read(body, "$[*].type")).containsExactly("COURSE", "VIDEO");
        assertThat(JsonPath.<List<Integer>>read(body, "$[*].estimatedDurationMinutes")).containsExactly(150, 150);
        assertThat(JsonPath.<List<String>>read(body, "$[*].priority")).containsExactly("HIGH", "HIGH");
        assertThat(JsonPath.<List<String>>read(body, "$[*].status")).containsExactly("NOT_STARTED", "NOT_STARTED");
    }

    @Test
    void repeatingTheGenerationKeepsIdsAndFollowsTheResource() {
        long resource = resource("Old title", "COURSE", "PRIMARY", 1);
        catalog.generateFromPrimaryResources();
        Long id = jdbc.queryForObject("select id from activities", Long.class);

        assertThat(catalog.generateFromPrimaryResources()).isZero();

        jdbc.update("update learning_resources set title = 'New title' where id = ?", resource);
        assertThat(catalog.generateFromPrimaryResources()).isEqualTo(1);
        assertThat(jdbc.queryForMap("select id, title from activities"))
                .containsEntry("id", id).containsEntry("title", "New title");
    }

    @Test
    void activityOfAResourceThatIsNoLongerPrimaryIsKept() {
        long resource = resource("Course", "COURSE", "PRIMARY", 1);
        catalog.generateFromPrimaryResources();
        jdbc.update("update learning_resources set priority = 'COMPLEMENTARY' where id = ?", resource);

        assertThat(catalog.generateFromPrimaryResources()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from activities", Integer.class)).isEqualTo(1);
    }

    @Test
    void listsByPriorityThenCurriculumOrder() throws Exception {
        activity("Low", "LOW", 1);
        activity("High 2", "HIGH", 4);
        activity("Medium", "MEDIUM", 2);
        activity("High 1", "HIGH", 3);

        assertThat(JsonPath.<List<String>>read(list(TestUsers.signIn(context, port)).body(), "$[*].title"))
                .containsExactly("High 1", "High 2", "Medium", "Low");
    }

    @Test
    void statusBelongsToEachUser() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port);
        ApiClient bia = TestUsers.signIn(context, port);
        long activity = activity("Course", "HIGH", 1);
        jdbc.update("insert into user_activity_statuses (user_id, activity_id, status) values (?::uuid, ?, 'DONE')",
                JsonPath.<String>read(bia.get("/api/me").body(), "$.id"), activity);

        assertThat(JsonPath.<String>read(list(bia).body(), "$[0].status")).isEqualTo("DONE");
        assertThat(JsonPath.<String>read(list(ana).body(), "$[0].status")).isEqualTo("NOT_STARTED");
    }

    @Test
    void completingAndReopeningPersistForTheCurrentUserOnly() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port);
        ApiClient bia = TestUsers.signIn(context, port);
        long activity = activity("Course", "HIGH", 1);

        for (String status : List.of("DONE", "DONE", "IN_PROGRESS", "NOT_STARTED", "DONE")) {
            setStatus(ana, activity, status);
            assertThat(JsonPath.<String>read(list(ana).body(), "$[0].status")).isEqualTo(status);
            assertThat(JsonPath.<String>read(list(bia).body(), "$[0].status")).isEqualTo("NOT_STARTED");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"status\":\"done\"}", "{\"status\":2}", "{\"status\":null}", "{}", "null", "", "{"})
    void rejectsAnInvalidStatus(String body) throws Exception {
        long activity = activity("Course", "HIGH", 1);

        assertError(TestUsers.signIn(context, port).put(statusPath(activity), body), 400, "invalid_request");
        assertThat(jdbc.queryForObject("select count(*) from user_activity_statuses", Integer.class)).isZero();
    }

    @Test
    void statusOfAnUnknownActivityOrWithoutASessionIsRefused() throws Exception {
        long activity = activity("Course", "HIGH", 1);
        ApiClient ana = TestUsers.signIn(context, port);
        String done = "{\"status\":\"DONE\"}";

        assertError(ana.put(statusPath(-1), done), 404, "not_found");
        assertError(ana.put("/api/activities/abc/status", done), 400, "invalid_request");
        assertError(new ApiClient(port).put(statusPath(activity), done), 401, "unauthenticated");
        assertThat(jdbc.queryForObject("select count(*) from user_activity_statuses", Integer.class)).isZero();
    }

    @Test
    void topicIsInProgressWhileAnyActivityIsStartedOrDone() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port);
        ApiClient bia = TestUsers.signIn(context, port);
        long first = activity("First", "HIGH", 1);
        long second = activity("Second", "HIGH", 2);
        assertThat(topicStatus(ana)).isEqualTo("not_started");

        setStatus(ana, first, "IN_PROGRESS");
        assertThat(topicStatus(ana)).isEqualTo("in_progress");
        assertThat(topicStatus(bia)).isEqualTo("not_started");

        // All of them done: concluding the Topic is still up to the user.
        setStatus(ana, first, "DONE");
        setStatus(ana, second, "DONE");
        assertThat(topicStatus(ana)).isEqualTo("in_progress");

        setStatus(ana, first, "NOT_STARTED");
        assertThat(topicStatus(ana)).isEqualTo("in_progress");
        setStatus(ana, second, "NOT_STARTED");
        assertThat(topicStatus(ana)).isEqualTo("not_started");
    }

    @ParameterizedTest
    @ValueSource(strings = {"not_started", "in_progress", "done"})
    void activitiesNeverReplaceTheTopicStatusTheUserHasChosen(String chosen) throws Exception {
        ApiClient ana = TestUsers.signIn(context, port);
        long activity = activity("Course", "HIGH", 1);
        assertThat(ana.put("/api/topics/" + TOPIC + "/progress", "{\"status\":\"" + chosen + "\"}").statusCode())
                .isEqualTo(200);
        String before = topicProgress(ana);

        setStatus(ana, activity, "DONE");
        assertThat(topicProgress(ana)).isEqualTo(before);
        setStatus(ana, activity, "NOT_STARTED");
        assertThat(topicProgress(ana)).isEqualTo(before);
    }

    @Test
    void completingThroughATaskAlsoStartsTheTopicAndReopeningTheTaskDoesNotUndoIt() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port);
        long activity = activity("Course", "HIGH", 1);
        String task = JsonPath.read(ana.post("/api/tasks",
                "{\"date\":\"2027-03-10\",\"sourceActivityId\":" + activity + "}").body(), "$.id");

        ana.put("/api/tasks/" + task + "/status", "{\"status\":\"DONE\"}");
        assertThat(topicStatus(ana)).isEqualTo("in_progress");
        ana.put("/api/tasks/" + task + "/status", "{\"status\":\"PENDING\"}");
        assertThat(topicStatus(ana)).isEqualTo("in_progress");

        // Reopening the Activity itself does, and leaves the Task alone.
        ana.put("/api/tasks/" + task + "/status", "{\"status\":\"DONE\"}");
        setStatus(ana, activity, "NOT_STARTED");
        assertThat(topicStatus(ana)).isEqualTo("not_started");
        assertThat(ana.get("/api/tasks?date=2027-03-10").body()).contains("\"status\":\"DONE\"");
    }

    /** ADR-0003. Compares whole rows, so an update that keeps the number of rows is caught too. */
    @Test
    void changingAnActivityKeepsMasteryEvidenceAndSavedTopicProgress() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port);
        long activity = activity("Course", "HIGH", 1);
        assertThat(ana.post("/api/skills/execution-skill/diagnostic", "{\"answer\":\"seen_not_mastered\"}").statusCode())
                .isEqualTo(201);
        String user = JsonPath.read(ana.get("/api/me").body(), "$.id");
        try {
            List<Object> before = rowsNotToTouch(user);

            for (String status : List.of("DONE", "NOT_STARTED", "DONE")) {
                setStatus(ana, activity, status);
            }

            assertThat(rowsNotToTouch(user)).isEqualTo(before);
        } finally {
            // Evidence only goes away with its user, and would keep the Skill from being deleted.
            jdbc.update("delete from users where id = ?::uuid", user);
        }
    }

    @Test
    void topicWithoutActivitiesIsEmptyAndUnknownTopicIsNotFound() throws Exception {
        ApiClient ana = TestUsers.signIn(context, port);

        assertThat(list(ana).body()).isEqualTo("[]");
        HttpResponse<String> unknown = ana.get("/api/topics/unknown/activities");
        assertThat(unknown.statusCode()).isEqualTo(404);
        assertThat(unknown.body()).isEqualTo("{\"error\":\"not_found\"}");
    }

    @Test
    void withoutAUserNothingIsRead() throws Exception {
        assertThat(new ApiClient(port).get(PATH).statusCode()).isEqualTo(401);
        assertThatThrownBy(() -> repository.findByTopicSlug(TOPIC))
                .isInstanceOf(AuthenticationCredentialsNotFoundException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"type = 'OTHER'", "priority = 'URGENT'", "estimated_duration_minutes = 0"})
    void databaseRejectsInvalidValues(String assignment) {
        activity("Course", "HIGH", 1);
        assertThatThrownBy(() -> jdbc.update("update activities set " + assignment))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static HttpResponse<String> list(ApiClient client) throws Exception {
        HttpResponse<String> response = client.get(PATH);
        assertThat(response.statusCode()).isEqualTo(200);
        return response;
    }

    private static String statusPath(long activity) {
        return "/api/activities/" + activity + "/status";
    }

    private static void setStatus(ApiClient client, long activity, String status) throws Exception {
        String body = "{\"status\":\"" + status + "\"}";
        HttpResponse<String> response = client.put(statusPath(activity), body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(body);
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(response.body()).isEqualTo("{\"error\":\"" + code + "\"}");
    }

    private static String topicStatus(ApiClient client) throws Exception {
        String status = JsonPath.read(client.get("/api/topics/" + TOPIC).body(), "$.progress.status");
        assertThat(JsonPath.<List<String>>read(client.get("/api/curriculum/tree").body(),
                "$..topics[?(@.slug == '" + TOPIC + "')].status")).containsExactly(status);
        return status;
    }

    private static String topicProgress(ApiClient client) throws Exception {
        return JsonPath.read(client.get("/api/topics/" + TOPIC).body(), "$.progress").toString();
    }

    private List<Object> rowsNotToTouch(String user) {
        return List.of(jdbc.queryForList("select * from evidence where user_id = ?::uuid", user),
                jdbc.queryForList("select * from user_skill_mastery where user_id = ?::uuid", user),
                jdbc.queryForList("select * from user_topic_progress where user_id = ?::uuid", user));
    }

    private long resource(String title, String type, String priority, int order) {
        return insert("insert into learning_resources (topic_id, type, title, priority, sort_order)"
                + " values (?, ?, ?, ?, ?)", topic, type, title, priority, order);
    }

    private long activity(String title, String priority, int order) {
        return insert("insert into activities (topic_id, type, title, estimated_duration_minutes, priority, sort_order)"
                + " values (?, 'COURSE', ?, 30, ?, ?)", topic, title, priority, order);
    }

    private long insert(String sql, Object... args) {
        return jdbc.queryForObject(sql + " returning id", Long.class, args);
    }
}
