package com.axiom.curriculum;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;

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

/** Creating, editing and deleting Skills, Modules and Topics through HTTP and a real Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class CurriculumEditIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    ApiClient ana;

    /** edit-track > edit-skill > edit-module > edit-topic. */
    @BeforeEach
    void setUp() throws Exception {
        jdbc.update("insert into learning_tracks (slug, title, kind, sort_order) values ('edit-track', 'T', 'TECHNICAL', 1)");
        ana = TestUsers.signIn(context, port);
        create("/api/skills", skill("edit-track", "edit-skill"));
        create("/api/modules", module("edit-skill", "edit-module"));
        create("/api/topics", topic("edit-module", "edit-topic"));
    }

    /** Requests commit, and the database is shared with other test classes. */
    @AfterEach
    void cleanUp() {
        jdbc.execute("drop table if exists edit_unknown_references");
        jdbc.update("delete from user_activity_statuses");
        jdbc.update("delete from user_topic_progress");
        jdbc.update("delete from user_resource_statuses");
        jdbc.update("delete from users"); // Takes Evidence along.
        jdbc.update("delete from activities");
        for (String table : List.of("topic_prerequisites", "learning_objectives", "learning_resources")) {
            jdbc.update("delete from " + table + " where topic_id in (select id from topics where slug like 'edit-%')");
        }
        for (String table : List.of("topics", "modules", "skills", "learning_tracks")) {
            jdbc.update("delete from " + table + " where slug like 'edit-%'");
        }
    }

    @Test
    void createsEachLevelAtTheEndOfItsParent() throws Exception {
        HttpResponse<String> skill = ana.post("/api/skills", """
                {"learningTrackSlug":"edit-track","slug":"edit-new","title":" New ","description":"What it is"}""");
        assertThat(skill.statusCode()).isEqualTo(201);
        assertThat(skill.body()).isEqualTo("""
                {"slug":"edit-new","learningTrackSlug":"edit-track","title":"New","description":"What it is",\
                "sortOrder":2}""");

        // The same slug may be used at different levels.
        HttpResponse<String> module = ana.post("/api/modules", module("edit-skill", "edit-new"));
        assertThat(module.statusCode()).isEqualTo(201);
        assertThat(module.body()).isEqualTo("""
                {"slug":"edit-new","skillSlug":"edit-skill","title":"Title","sortOrder":2}""");

        HttpResponse<String> topic = ana.post("/api/topics", topic("edit-module", "edit-new"));
        assertThat(topic.statusCode()).isEqualTo(201);
        assertThat(topic.body()).isEqualTo("""
                {"slug":"edit-new","moduleSlug":"edit-module","title":"Title","difficulty":"FOUNDATIONAL",\
                "estimatedHours":4,"sortOrder":2}""");
        assertThat(jdbc.queryForMap("select title, difficulty, estimated_hours from topics where slug = 'edit-new'"))
                .containsEntry("title", "Title").containsEntry("difficulty", "FOUNDATIONAL")
                .containsEntry("estimated_hours", 4);
    }

    @Test
    void editsEachLevelKeepingSlugParentAndOrder() throws Exception {
        List<Long> ids = ids();

        HttpResponse<String> skill = ana.put("/api/skills/edit-skill", """
                {"title":"Renamed","slug":"edit-other","learningTrackSlug":"edit-other"}""");
        assertThat(skill.statusCode()).isEqualTo(200);
        assertThat(skill.body()).isEqualTo("""
                {"slug":"edit-skill","learningTrackSlug":"edit-track","title":"Renamed","description":null,\
                "sortOrder":1}""");

        HttpResponse<String> module = ana.put("/api/modules/edit-module", "{\"title\":\"Renamed\"}");
        assertThat(module.statusCode()).isEqualTo(200);
        assertThat(module.body()).isEqualTo("""
                {"slug":"edit-module","skillSlug":"edit-skill","title":"Renamed","sortOrder":1}""");

        HttpResponse<String> topic = ana.put("/api/topics/edit-topic", """
                {"title":"Renamed","difficulty":"ADVANCED","estimatedHours":10}""");
        assertThat(topic.statusCode()).isEqualTo(200);
        assertThat(topic.body()).isEqualTo("""
                {"slug":"edit-topic","moduleSlug":"edit-module","title":"Renamed","difficulty":"ADVANCED",\
                "estimatedHours":10,"sortOrder":1}""");

        assertThat(ids()).isEqualTo(ids);
        assertThat(jdbc.queryForObject("select title from topics where slug = 'edit-topic'", String.class))
                .isEqualTo("Renamed");
    }

    @Test
    void deletesFromTheBottomUp() throws Exception {
        for (String path : List.of("/api/topics/edit-topic", "/api/modules/edit-module", "/api/skills/edit-skill")) {
            assertThat(ana.delete(path).statusCode()).isEqualTo(204);
            assertError(ana.delete(path), 404, "not_found");
        }
        assertThat(ids()).isEmpty();
    }

    @Test
    void duplicateSlugIsAConflict() throws Exception {
        assertError(ana.post("/api/skills", skill("edit-track", "edit-skill")), 409, "slug_taken");
        assertError(ana.post("/api/modules", module("edit-skill", "edit-module")), 409, "slug_taken");
        assertError(ana.post("/api/topics", topic("edit-module", "edit-topic")), 409, "slug_taken");
        assertThat(ids()).hasSize(3);
    }

    @Test
    void parentMustExist() throws Exception {
        assertError(ana.post("/api/skills", skill("edit-none", "edit-new")), 400, "invalid_learning_track");
        assertError(ana.post("/api/modules", module("edit-none", "edit-new")), 400, "invalid_skill");
        assertError(ana.post("/api/topics", topic("edit-none", "edit-new")), 400, "invalid_module");
        assertError(ana.post("/api/topics", topic("\\u0000", "edit-new")), 400, "invalid_module");
    }

    @Test
    void editingWhatDoesNotExistIsNotFound() throws Exception {
        assertError(ana.put("/api/skills/edit-none", skill("edit-track", "x")), 404, "not_found");
        assertError(ana.put("/api/modules/edit-none", module("edit-skill", "x")), 404, "not_found");
        assertError(ana.put("/api/topics/edit-none", topic("edit-module", "x")), 404, "not_found");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Edit-New", "edit_new", "edit--new", "-edit", "edit new", "edição", "edit-new\\n"})
    void slugMustBeKebabCase(String slug) throws Exception {
        assertError(ana.post("/api/skills", skill("edit-track", slug)), 400, "invalid_request");
        assertError(ana.post("/api/modules", module("edit-skill", slug)), 400, "invalid_request");
        assertError(ana.post("/api/topics", topic("edit-module", slug)), 400, "invalid_request");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\"title\":\" \",\"difficulty\":\"ADVANCED\",\"estimatedHours\":4",
            "\"title\":\"a\\u0000\",\"difficulty\":\"ADVANCED\",\"estimatedHours\":4",
            "\"title\":\"X\",\"estimatedHours\":4",
            "\"title\":\"X\",\"difficulty\":\"advanced\",\"estimatedHours\":4",
            "\"title\":\"X\",\"difficulty\":2,\"estimatedHours\":4",
            "\"title\":\"X\",\"difficulty\":\"ADVANCED\"",
            "\"title\":\"X\",\"difficulty\":\"ADVANCED\",\"estimatedHours\":0",
            "\"title\":\"X\",\"difficulty\":\"ADVANCED\",\"estimatedHours\":-1",
            "\"title\":\"X\",\"difficulty\":\"ADVANCED\",\"estimatedHours\":1.5",
            "\"title\":\"X\",\"difficulty\":\"ADVANCED\",\"estimatedHours\":1001",
            "\"title\":\"X\",\"difficulty\":\"ADVANCED\",\"estimatedHours\":\"many\""})
    void invalidTopicIsRejected(String fields) throws Exception {
        assertError(ana.post("/api/topics", "{\"moduleSlug\":\"edit-module\",\"slug\":\"edit-new\"," + fields + "}"),
                400, "invalid_request");
        assertError(ana.put("/api/topics/edit-topic", "{" + fields + "}"), 400, "invalid_request");
        assertThat(jdbc.queryForObject("select title from topics where slug = 'edit-topic'", String.class))
                .isEqualTo("Title");
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "", "{", "{}"})
    void unreadableBodyIsRejected(String body) throws Exception {
        for (String path : List.of("/api/skills/edit-skill", "/api/modules/edit-module", "/api/topics/edit-topic")) {
            assertError(ana.put(path, body), 400, "invalid_request");
        }
    }

    @Test
    void topicUsedAsPrerequisiteIsNotDeletedAndTheAnswerSaysByWhom() throws Exception {
        create("/api/topics", topic("edit-module", "edit-dependent"));
        jdbc.update("""
                insert into topic_prerequisites (topic_id, prerequisite_topic_id)
                select t.id, p.id from topics t, topics p where t.slug = 'edit-dependent' and p.slug = 'edit-topic'""");

        HttpResponse<String> refused = ana.delete("/api/topics/edit-topic");

        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).isEqualTo("""
                {"error":"topic_is_prerequisite","message":"O Topic é pré-requisito de: Title.",\
                "dependents":[{"slug":"edit-dependent","title":"Title"}]}""");

        // The dependent one can go, and takes the prerequisite it declared along.
        assertThat(ana.delete("/api/topics/edit-dependent").statusCode()).isEqualTo(204);
        assertThat(ana.delete("/api/topics/edit-topic").statusCode()).isEqualTo(204);
    }

    @Test
    void parentWithChildrenIsNotDeleted() throws Exception {
        assertInUse(ana.delete("/api/skills/edit-skill"), "A Skill ainda tem Modules. Exclua-os antes.");
        assertInUse(ana.delete("/api/modules/edit-module"), "O Module ainda tem Topics. Exclua-os antes.");
        assertThat(ids()).hasSize(3);
    }

    @Test
    void topicWithProgressOfAnyUserIsNotDeleted() throws Exception {
        assertThat(TestUsers.signIn(context, port).put("/api/topics/edit-topic/progress", "{\"status\":\"in_progress\"}")
                .statusCode()).isEqualTo(200);

        assertInUse(ana.delete("/api/topics/edit-topic"), "Há progresso registrado neste Topic.");
        assertThat(count("user_topic_progress")).isEqualTo(1);
    }

    @Test
    void skillWithEvidenceIsNotDeleted() throws Exception {
        ana.delete("/api/topics/edit-topic");
        ana.delete("/api/modules/edit-module");
        jdbc.update("""
                insert into evidence (user_id, skill_id, type, diagnostic_answer, summary)
                select u.id, s.id, 'DIAGNOSTIC', 'NEVER_SEEN', 'x' from users u, skills s where s.slug = 'edit-skill' limit 1""");

        assertInUse(ana.delete("/api/skills/edit-skill"), "Há Evidence registrada para esta Skill.");
        assertThat(count("evidence")).isEqualTo(1);
    }

    @Test
    void unusedTopicIsDeletedWithItsDefinitionAndGeneratedActivities() throws Exception {
        addDetails();

        assertThat(ana.delete("/api/topics/edit-topic").statusCode()).isEqualTo(204);

        assertThat(details()).containsOnly(0);
    }

    @Test
    void topicWithActivityStatusIsNotDeletedAndKeepsItsDefinition() throws Exception {
        addDetails();
        jdbc.update("""
                insert into user_activity_statuses (user_id, activity_id, status)
                select u.id, a.id, 'DONE' from users u, activities a limit 1""");

        assertInUse(ana.delete("/api/topics/edit-topic"), "Há progresso registrado em Activities deste Topic.");

        assertThat(details()).containsOnly(1);
        assertThat(count("user_activity_statuses")).isEqualTo(1);
    }

    @Test
    void topicWithResourceStatusOfAnyUserIsNotDeletedAndKeepsItsDefinition() throws Exception {
        addDetails();
        Long resource = jdbc.queryForObject("""
                select r.id from learning_resources r join topics t on t.id = r.topic_id
                where t.slug = 'edit-topic'""", Long.class);
        assertThat(TestUsers.signIn(context, port).put("/api/resources/" + resource + "/status",
                "{\"status\":\"done\"}").statusCode()).isEqualTo(200);

        assertInUse(ana.delete("/api/topics/edit-topic"), "Há progresso registrado em recursos deste Topic.");

        assertThat(details()).containsOnly(1);
        assertThat(count("user_resource_statuses")).isEqualTo(1);
    }

    @Test
    void topicWithAnActivityThatWasNotGeneratedIsNotDeleted() throws Exception {
        addDetails();
        jdbc.update("update activities set learning_resource_id = null");

        assertInUse(ana.delete("/api/topics/edit-topic"),
                "O Topic tem Activities que não foram geradas dos recursos dele.");
        assertThat(details()).containsOnly(1);
    }

    /** Other modules will add tables that point here. A deferred constraint only fails at commit. */
    @ParameterizedTest
    @CsvSource({"topics, ''", "topics, on delete restrict", "topics, deferrable initially deferred",
            "learning_resources, ''", "activities, ''"})
    void referenceFromAnUnknownTableBlocksTheDeletion(String table, String options) throws Exception {
        addDetails();
        jdbc.execute("create table edit_unknown_references (ref bigint not null references " + table + " (id) "
                + options + ")");
        jdbc.update("insert into edit_unknown_references select id from " + table
                + (table.equals("topics") ? " where slug = 'edit-topic'" : ""));

        assertInUse(ana.delete("/api/topics/edit-topic"), "Há outros dados que dependem deste item.");
        assertThat(details()).containsOnly(1);
    }

    /** With "cascade" or "set null", deleting a Topic would silently delete or detach user data instead of failing. */
    @Test
    void noForeignKeyToTheCurriculumActsOnDelete() {
        assertThat(jdbc.queryForList("""
                select conname from pg_constraint
                where contype = 'f' and confdeltype not in ('a', 'r') and confrelid in ('learning_tracks'::regclass,
                    'skills'::regclass, 'modules'::regclass, 'topics'::regclass, 'learning_resources'::regclass,
                    'activities'::regclass)""", String.class)).isEmpty();
    }

    @Test
    void requiresASession() throws Exception {
        ApiClient anonymous = new ApiClient(port);

        assertError(anonymous.post("/api/topics", topic("edit-module", "edit-new")), 401, "unauthenticated");
        assertError(anonymous.put("/api/skills/edit-skill", skill("edit-track", "x")), 401, "unauthenticated");
        assertError(anonymous.delete("/api/topics/edit-topic"), 401, "unauthenticated");
        assertThat(ids()).hasSize(3);
    }

    /** One objective, one resource, the Activity generated from it, and one prerequisite of the Topic itself. */
    private void addDetails() throws Exception {
        create("/api/topics", topic("edit-module", "edit-prerequisite"));
        jdbc.update("""
                insert into topic_prerequisites (topic_id, prerequisite_topic_id)
                select t.id, p.id from topics t, topics p
                where t.slug = 'edit-topic' and p.slug = 'edit-prerequisite'""");
        jdbc.update("insert into learning_objectives (topic_id, description, sort_order)"
                + " select id, 'Explain', 1 from topics where slug = 'edit-topic'");
        jdbc.update("insert into learning_resources (topic_id, type, title, priority, sort_order)"
                + " select id, 'COURSE', 'Course', 'PRIMARY', 1 from topics where slug = 'edit-topic'");
        jdbc.update("""
                insert into activities (topic_id, learning_resource_id, type, title, estimated_duration_minutes,
                    priority, sort_order)
                select r.topic_id, r.id, r.type, r.title, 240, 'HIGH', 1
                from learning_resources r join topics t on t.id = r.topic_id where t.slug = 'edit-topic'""");
    }

    private List<Integer> details() {
        return List.of(count("topics where slug = 'edit-topic'"), count("topic_prerequisites"),
                count("learning_objectives"), count("learning_resources"), count("activities"));
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    /** Skills, Modules and Topics of this test, by id. */
    private List<Long> ids() {
        return jdbc.queryForList("""
                select id from skills where slug like 'edit-%' union all
                select id from modules where slug like 'edit-%' union all
                select id from topics where slug like 'edit-%'""", Long.class);
    }

    private void create(String path, String body) throws Exception {
        HttpResponse<String> response = ana.post(path, body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
    }

    private static String skill(String track, String slug) {
        return "{\"learningTrackSlug\":\"%s\",\"slug\":\"%s\",\"title\":\"Title\"}".formatted(track, slug);
    }

    private static String module(String skill, String slug) {
        return "{\"skillSlug\":\"%s\",\"slug\":\"%s\",\"title\":\"Title\"}".formatted(skill, slug);
    }

    private static String topic(String module, String slug) {
        return """
                {"moduleSlug":"%s","slug":"%s","title":"Title","difficulty":"FOUNDATIONAL","estimatedHours":4}"""
                .formatted(module, slug);
    }

    private static void assertInUse(HttpResponse<String> response, String message) {
        assertError(response, 409, "in_use");
        assertThat(JsonPath.<String>read(response.body(), "$.message")).isEqualTo(message);
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(JsonPath.<String>read(response.body(), "$.error")).isEqualTo(code);
    }
}
