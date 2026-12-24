package com.axiom.curriculum;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.springframework.jdbc.core.JdbcTemplate;

import com.axiom.TestcontainersConfiguration;
import com.axiom.identity.ApiClient;
import com.axiom.identity.TestUsers;

/** Learning Objectives and Learning Resources of a Topic through HTTP and a real Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class TopicContentIntegrationTest {

    private static final String TOPIC = "/api/topics/content-topic";
    private static final String OBJECTIVES = TOPIC + "/objectives";
    private static final String RESOURCES = TOPIC + "/resources";

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    ApiClient ana;
    ApiClient bia;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.update("insert into learning_tracks (slug, title, kind, sort_order) values ('content-track', 'T', 'TECHNICAL', 1)");
        jdbc.update("insert into skills (learning_track_id, slug, title, sort_order)"
                + " select id, 'content-skill', 'S', 1 from learning_tracks where slug = 'content-track'");
        jdbc.update("insert into modules (skill_id, slug, title, sort_order)"
                + " select id, 'content-module', 'M', 1 from skills where slug = 'content-skill'");
        jdbc.update("insert into topics (module_id, slug, title, difficulty, estimated_hours, sort_order)"
                + " select id, 'content-topic', 'T', 'FOUNDATIONAL', 4, 1 from modules where slug = 'content-module'");
        ana = TestUsers.signIn(context, port);
        bia = TestUsers.signIn(context, port);
    }

    /** Requests commit, and the database is shared with other test classes. */
    @AfterEach
    void cleanUp() {
        jdbc.execute("drop table if exists content_unknown_references");
        jdbc.update("delete from users"); // Takes everything that belongs to them along.
        for (String table : List.of("activities", "learning_objectives", "learning_resources")) {
            jdbc.update("delete from " + table + " where topic_id in (select id from topics where slug = 'content-topic')");
        }
        for (String table : List.of("topics", "modules", "skills", "learning_tracks")) {
            jdbc.update("delete from " + table + " where slug like 'content-%'");
        }
    }

    @Test
    void objectivesAreAddedAtTheEndEditedAndDeletedForEveryone() throws Exception {
        long first = created(ana.post(OBJECTIVES, "{\"description\":\" Explain X \"}"));
        long second = created(ana.post(OBJECTIVES, "{\"description\":\"Build Y\"}"));
        assertThat(objectives(bia)).containsExactly("Explain X", "Build Y");

        HttpResponse<String> edited = ana.put("/api/objectives/" + first, "{\"description\":\"Explain Z\"}");
        assertThat(edited.statusCode()).isEqualTo(200);
        assertThat(edited.body()).isEqualTo("{\"id\":" + first + ",\"description\":\"Explain Z\"}");
        assertThat(objectives(bia)).containsExactly("Explain Z", "Build Y");

        assertThat(ana.delete("/api/objectives/" + first).statusCode()).isEqualTo(204);
        assertError(ana.delete("/api/objectives/" + first), 404, "not_found");
        assertThat(objectives(bia)).containsExactly("Build Y");
        assertThat(second).isNotEqualTo(first);
    }

    @Test
    void resourcesAreAddedAtTheEndEditedAndDeleted() throws Exception {
        HttpResponse<String> answer = ana.post(RESOURCES, """
                {"type":"VIDEO","title":" Series ","url":" https://example.com/v ","priority":"PRIMARY","notes":"Free"}""");
        long id = created(answer);
        assertThat(answer.body()).isEqualTo("""
                {"id":%d,"type":"VIDEO","title":"Series","url":"https://example.com/v","priority":"PRIMARY",\
                "notes":"Free"}""".formatted(id));
        created(ana.post(RESOURCES, resource("Book", "")));
        assertThat(resources(ana, "title")).containsExactly("Series", "Book");
        assertThat(resources(ana, "url")).containsExactly("https://example.com/v", null);

        markResource(ana, id, "done");
        HttpResponse<String> edited = ana.put("/api/resources/" + id, """
                {"type":"COURSE","title":"Course","priority":"COMPLEMENTARY"}""");
        assertThat(edited.statusCode()).isEqualTo(200);
        assertThat(edited.body()).isEqualTo("""
                {"id":%d,"type":"COURSE","title":"Course","url":null,"priority":"COMPLEMENTARY","notes":null}"""
                .formatted(id));
        assertThat(resources(ana, "title")).containsExactly("Course", "Book");
        assertThat(resources(ana, "status")).containsExactly("done", "not_started");

        assertThat(ana.delete("/api/resources/" + id).statusCode()).isEqualTo(204);
        assertError(ana.delete("/api/resources/" + id), 404, "not_found");
        assertThat(resources(ana, "title")).containsExactly("Book");
    }

    @ParameterizedTest
    @ValueSource(strings = {"example.com", "ftp://example.com", "javascript:alert(1)", "https://", "https://a b.com"})
    void invalidUrlIsRejectedAndNothingChanges(String url) throws Exception {
        long id = created(ana.post(RESOURCES, resource("Kept", "https://example.com")));

        assertError(ana.post(RESOURCES, resource("New", url)), 400, "invalid_url");
        assertError(ana.put("/api/resources/" + id, resource("Changed", url)), 400, "invalid_url");

        assertThat(resources(ana, "title")).containsExactly("Kept");
        assertThat(resources(ana, "url")).containsExactly("https://example.com");
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "", "{", "{}",
            "{\"type\":\"VIDEO\",\"title\":\" \",\"priority\":\"PRIMARY\"}",
            "{\"type\":\"VIDEO\",\"title\":\"a\\u0000\",\"priority\":\"PRIMARY\"}",
            "{\"type\":\"video\",\"title\":\"X\",\"priority\":\"PRIMARY\"}",
            "{\"type\":1,\"title\":\"X\",\"priority\":\"PRIMARY\"}",
            "{\"type\":\"VIDEO\",\"title\":\"X\"}"})
    void invalidBodyIsRejected(String body) throws Exception {
        assertError(ana.post(RESOURCES, body), 400, "invalid_request");
        assertError(ana.post(OBJECTIVES, body), 400, "invalid_request");
        assertThat(resources(ana, "title")).isEmpty();
        assertThat(objectives(ana)).isEmpty();
    }

    @Test
    void textsHaveAMaximumLength() throws Exception {
        assertError(ana.post(OBJECTIVES, "{\"description\":\"" + "a".repeat(501) + "\"}"), 400, "invalid_request");
        assertError(ana.post(RESOURCES, resource("a".repeat(201), "")), 400, "invalid_request");
        created(ana.post(OBJECTIVES, "{\"description\":\"" + "a".repeat(500) + "\"}"));
    }

    @Test
    void whatDoesNotExistIsNotFound() throws Exception {
        assertError(ana.post("/api/topics/content-none/objectives", "{\"description\":\"X\"}"), 404, "not_found");
        assertError(ana.post("/api/topics/content-none/resources", resource("X", "")), 404, "not_found");
        assertError(ana.put("/api/objectives/9999999", "{\"description\":\"X\"}"), 404, "not_found");
        assertError(ana.put("/api/resources/9999999", resource("X", "")), 404, "not_found");
        assertError(ana.delete("/api/resources/abc"), 400, "invalid_request");
    }

    @Test
    void requiresASession() throws Exception {
        long id = created(ana.post(RESOURCES, resource("Kept", "")));
        ApiClient anonymous = new ApiClient(port);

        assertError(anonymous.post(OBJECTIVES, "{\"description\":\"X\"}"), 401, "unauthenticated");
        assertError(anonymous.put("/api/resources/" + id, resource("X", "")), 401, "unauthenticated");
        assertError(anonymous.delete("/api/resources/" + id), 401, "unauthenticated");
        assertThat(resources(ana, "title")).containsExactly("Kept");
    }

    @Test
    void deletingAResourceRemovesTheStatusOfEveryUserAndOnlyOfThatResource() throws Exception {
        long id = created(ana.post(RESOURCES, resource("Gone", "")));
        long other = created(ana.post(RESOURCES, resource("Kept", "")));
        markResource(ana, id, "done");
        markResource(bia, id, "in_progress");
        markResource(bia, other, "done");

        assertThat(ana.delete("/api/resources/" + id).statusCode()).isEqualTo(204);

        assertThat(jdbc.queryForList("select resource_id from user_resource_statuses", Long.class))
                .containsExactly(other);
        assertThat(resources(bia, "status")).containsExactly("done");
    }

    /** A status back to not started, and an Activity the user removed, say the same as no row at all. */
    @Test
    void activityNobodyUsedGoesWithTheResource() throws Exception {
        long id = created(ana.post(RESOURCES, resource("Gone", "")));
        long activity = generateActivity(id);
        markActivity(ana, activity, "DONE");
        markActivity(ana, activity, "NOT_STARTED");
        assertThat(bia.delete("/api/activities/" + activity).statusCode()).isEqualTo(204);

        assertThat(ana.delete("/api/resources/" + id).statusCode()).isEqualTo(204);

        assertThat(count("activities where id = " + activity)).isZero();
        assertThat(activities(ana)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"status", "session", "task", "edit"})
    void activityWithHistoryOfAnotherUserStaysWithoutTheResource(String history) throws Exception {
        long id = created(ana.post(RESOURCES, resource("Gone", "")));
        long activity = generateActivity(id);
        switch (history) {
            case "status" -> markActivity(bia, activity, "DONE");
            case "session" -> assertThat(bia.post("/api/sessions", "{\"activityId\":" + activity + "}").statusCode())
                    .isEqualTo(201);
            case "task" -> assertThat(bia.post("/api/tasks",
                    "{\"date\":\"2026-12-23\",\"sourceActivityId\":" + activity + "}").statusCode()).isEqualTo(201);
            default -> assertThat(bia.put("/api/activities/" + activity, """
                    {"type":"VIDEO","title":"Mine","estimatedDurationMinutes":5,"priority":"LOW"}""").statusCode())
                    .isEqualTo(200);
        }
        List<Integer> before = historyOf(activity);
        assertThat(before).contains(1);
        List<Map<String, Object>> seen = activities(bia);

        assertThat(ana.delete("/api/resources/" + id).statusCode()).isEqualTo(204);

        assertThat(historyOf(activity)).isEqualTo(before);
        assertThat(activities(bia)).isEqualTo(seen).hasSize(1);
        assertThat(count("activities where learning_resource_id is null and id = " + activity)).isEqualTo(1);
    }

    /** Tables of the future are not silently emptied: the deletion fails and everything is undone. */
    @Test
    void referenceFromAnUnknownTableBlocksTheDeletion() throws Exception {
        long id = created(ana.post(RESOURCES, resource("Kept", "")));
        long activity = generateActivity(id);
        markResource(bia, id, "done");
        jdbc.execute("create table content_unknown_references (ref bigint not null references learning_resources (id))");
        jdbc.update("insert into content_unknown_references values (?)", id);

        assertError(ana.delete("/api/resources/" + id), 409, "in_use");

        assertThat(resources(bia, "status")).containsExactly("done");
        assertThat(count("activities where learning_resource_id = " + id + " and id = " + activity)).isEqualTo(1);
    }

    /** ADR-0003. */
    @Test
    void editingContentWritesNoMasteryNorProgress() throws Exception {
        long id = created(ana.post(RESOURCES, resource("Gone", "")));
        markResource(ana, id, "done");
        ana.delete("/api/resources/" + id);

        for (String table : List.of("evidence", "user_skill_mastery", "user_topic_progress")) {
            assertThat(count(table)).as(table).isZero();
        }
    }

    /** What the generation does at startup. */
    private long generateActivity(long resource) {
        return jdbc.queryForObject("""
                insert into activities (topic_id, learning_resource_id, type, title, estimated_duration_minutes,
                    priority, sort_order)
                select topic_id, id, type, title, 240, 'HIGH', sort_order from learning_resources where id = ?
                returning id""", Long.class, resource);
    }

    private List<Integer> historyOf(long activity) {
        return List.of(count("user_activity_statuses where activity_id = " + activity),
                count("study_sessions where activity_id = " + activity),
                count("tasks where source_activity_id = " + activity),
                count("user_activity_overrides where activity_id = " + activity));
    }

    private int count(String from) {
        return jdbc.queryForObject("select count(*) from " + from, Integer.class);
    }

    private static void markResource(ApiClient client, long id, String status) throws Exception {
        assertThat(client.put("/api/resources/" + id + "/status", "{\"status\":\"" + status + "\"}").statusCode())
                .isEqualTo(200);
    }

    private static void markActivity(ApiClient client, long id, String status) throws Exception {
        assertThat(client.put("/api/activities/" + id + "/status", "{\"status\":\"" + status + "\"}").statusCode())
                .isEqualTo(200);
    }

    private static List<String> objectives(ApiClient client) throws Exception {
        return JsonPath.read(client.get(TOPIC).body(), "$.learningObjectives[*].description");
    }

    private static List<String> resources(ApiClient client, String field) throws Exception {
        return JsonPath.read(client.get(TOPIC).body(), "$.learningResources[*]." + field);
    }

    private static List<Map<String, Object>> activities(ApiClient client) throws Exception {
        return JsonPath.read(client.get(TOPIC + "/activities").body(), "$");
    }

    private static String resource(String title, String url) {
        return "{\"type\":\"VIDEO\",\"title\":\"%s\",\"url\":\"%s\",\"priority\":\"PRIMARY\"}".formatted(title, url);
    }

    private static long created(HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return JsonPath.<Number>read(response.body(), "$.id").longValue();
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(JsonPath.<String>read(response.body(), "$.error")).isEqualTo(code);
    }
}
