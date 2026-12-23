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
