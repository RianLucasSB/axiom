package com.axiom.curriculum;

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

/** Consumption status of a Learning Resource through HTTP and a real Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class ResourceStatusIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    LearningTrackRepository learningTracks;

    @Autowired
    SkillRepository skills;

    @Autowired
    ModuleRepository modules;

    @Autowired
    TopicRepository topics;

    @Autowired
    LearningResourceRepository resources;

    ApiClient ana;
    LearningTrack track;
    Skill skill;
    Module module;
    Topic topic;
    LearningResource first;
    LearningResource second;

    @BeforeEach
    void setUp() throws Exception {
        String slug = "resource-" + UUID.randomUUID();
        track = learningTracks.save(new LearningTrack(null, slug, "Track", TrackKind.TECHNICAL, 1));
        skill = skills.save(new Skill(null, track.id(), slug, "Skill", null, 1));
        module = modules.save(new Module(null, skill.id(), slug, "Module", 1));
        topic = topics.save(new Topic(null, module.id(), slug, "Topic", Difficulty.FOUNDATIONAL, 4, 1));
        first = resources.save(new LearningResource(null, topic.id(), ResourceType.COURSE, "First", null,
                ResourcePriority.PRIMARY, null, 1));
        second = resources.save(new LearningResource(null, topic.id(), ResourceType.BOOK, "Second", null,
                ResourcePriority.COMPLEMENTARY, null, 2));
        ana = TestUsers.signIn(context, port);
    }

    /** Requests commit, so there is no rollback to rely on, and the database is shared with other test classes. */
    @AfterEach
    void cleanUp() {
        jdbc.update("delete from user_resource_statuses where resource_id in (?, ?)", first.id(), second.id());
        resources.deleteAll(List.of(first, second));
        topics.delete(topic);
        modules.delete(module);
        skills.delete(skill);
        learningTracks.delete(track);
    }

    @Test
    void savedStatusIsReadBackInTheTopicDetail() throws Exception {
        assertThat(statusesOf(ana)).containsExactly("not_started", "not_started");

        for (String status : List.of("in_progress", "done", "done", "in_progress", "not_started")) {
            put(ana, second, status);
            assertThat(statusesOf(ana)).containsExactly("not_started", status);
        }
        assertThat(savedStatuses()).containsExactly("NOT_STARTED");
    }

    @Test
    void markingResourcesDoesNotChangeTheTopicProgress() throws Exception {
        put(ana, first, "done");
        put(ana, second, "done");

        assertThat(JsonPath.<String>read(detail(ana), "$.progress.status")).isEqualTo("not_started");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"status\":\"mastered\"}", "{\"status\":\"DONE\"}", "{\"status\":2}", "{\"status\":null}",
            "{}", "null", "", "{"})
    void invalidBodyIsRejectedAndWritesNothing(String body) throws Exception {
        assertError(ana.put(path(first.id()), body), 400, "invalid_request");
        assertThat(savedStatuses()).isEmpty();
    }

    @Test
    void idMustBeOfAnExistingResource() throws Exception {
        assertError(ana.put(path(Long.MAX_VALUE), "{\"status\":\"done\"}"), 404, "not_found");
        assertError(ana.put(path("abc"), "{\"status\":\"done\"}"), 400, "invalid_request");
    }

    @Test
    void eachUserHasTheirOwnStatus() throws Exception {
        ApiClient bia = TestUsers.signIn(context, port);
        put(ana, first, "done");
        assertThat(statusesOf(bia)).containsExactly("not_started", "not_started");

        put(bia, first, "in_progress");
        assertThat(statusesOf(bia)).containsExactly("in_progress", "not_started");
        assertThat(statusesOf(ana)).containsExactly("done", "not_started");
    }

    @Test
    void withoutASessionNothingIsWritten() throws Exception {
        assertError(new ApiClient(port).put(path(first.id()), "{\"status\":\"done\"}"), 401, "unauthenticated");
        assertThat(savedStatuses()).isEmpty();
    }

    /** ADR-0003, checked as in {@link TopicProgressIntegrationTest#changingProgressWritesToNoOtherTable()}. */
    @Test
    void changingTheStatusWritesToNoOtherTable() throws Exception {
        List<String> tables = jdbc.queryForList("""
                select format('%I', tablename) from pg_tables
                where schemaname = 'public' and tablename not like 'spring_session%'""", String.class);
        jdbc.execute("create table write_log (table_name text not null)");
        jdbc.execute("""
                create function log_write() returns trigger language plpgsql as $$
                begin
                    insert into write_log values (tg_table_name);
                    return null;
                end $$""");
        try {
            for (String table : tables) {
                jdbc.execute("create trigger log_write after insert or update or delete or truncate on " + table
                        + " for each statement execute function log_write()");
            }
            for (String status : List.of("in_progress", "done", "done", "not_started")) {
                put(ana, first, status);
            }
            assertThat(jdbc.queryForList("select distinct table_name from write_log", String.class))
                    .containsExactly("user_resource_statuses");
        } finally {
            jdbc.execute("drop function log_write() cascade");
            jdbc.execute("drop table write_log");
        }
    }

    /** Whoever deletes a resource has to delete its statuses first, on purpose. */
    @Test
    void resourceWithAStatusCannotBeDeletedBeforeTheStatus() throws Exception {
        put(ana, first, "done");

        assertThatThrownBy(() -> jdbc.update("delete from learning_resources where id = ?", first.id()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("user_resource_statuses_resource_id_fkey");

        jdbc.update("delete from user_resource_statuses where resource_id = ?", first.id());
        assertThat(jdbc.update("delete from learning_resources where id = ?", first.id())).isEqualTo(1);
    }

    @Test
    void databaseRejectsAnUnknownStatus() {
        assertThatThrownBy(() -> jdbc.update("""
                insert into user_resource_statuses (user_id, resource_id, status)
                select id, ?, 'MASTERED' from users limit 1""", first.id()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("user_resource_statuses_status_check");
    }

    private static String path(Object id) {
        return "/api/resources/" + id + "/status";
    }

    private static void put(ApiClient client, LearningResource resource, String status) throws Exception {
        String body = "{\"status\":\"" + status + "\"}";
        HttpResponse<String> response = client.put(path(resource.id()), body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(body);
    }

    private String detail(ApiClient client) throws Exception {
        HttpResponse<String> response = client.get("/api/topics/" + topic.slug());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return response.body();
    }

    private List<String> statusesOf(ApiClient client) throws Exception {
        return JsonPath.read(detail(client), "$.learningResources[*].status");
    }

    private List<String> savedStatuses() {
        return jdbc.queryForList("select status from user_resource_statuses where resource_id in (?, ?)", String.class,
                first.id(), second.id());
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(response.body()).isEqualTo("{\"error\":\"" + code + "\"}");
    }
}
