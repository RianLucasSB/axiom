package com.axiom.curriculum;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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

/** Moving Modules and Topics up and down through HTTP and a real Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class CurriculumMoveIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    ApiClient ana;

    /** move-skill has the Modules move-a, move-b and move-c, and move-a has the Topics move-1 to move-4. */
    @BeforeEach
    void setUp() throws Exception {
        ana = TestUsers.signIn(context, port);
        jdbc.update("insert into learning_tracks (slug, title, kind, sort_order) values ('move-track', 'T', 'TECHNICAL', 1)");
        jdbc.update("""
                insert into skills (learning_track_id, slug, title, sort_order)
                select id, 'move-skill', 'S', 1 from learning_tracks where slug = 'move-track'""");
        for (String module : List.of("move-a", "move-b", "move-c")) {
            create("/api/modules", "{\"skillSlug\":\"move-skill\",\"slug\":\"" + module + "\",\"title\":\"M\"}");
        }
        for (String topic : List.of("move-1", "move-2", "move-3", "move-4")) {
            createTopic("move-a", topic);
        }
        createTopic("move-b", "move-other");
    }

    /** Requests commit, and the database is shared with other test classes. */
    @AfterEach
    void cleanUp() {
        jdbc.update("delete from user_topic_progress");
        jdbc.update("delete from users"); // Takes Evidence along.
        for (String table : List.of("topics", "modules", "skills", "learning_tracks")) {
            jdbc.update("delete from " + table + " where slug like 'move-%'");
        }
    }

    @Test
    void movesATopicWithinItsModule() throws Exception {
        HttpResponse<String> moved = move("topics", "move-3", "UP");
        assertThat(moved.statusCode()).isEqualTo(200);
        assertThat(moved.body()).isEqualTo("""
                {"slug":"move-3","moduleSlug":"move-a","title":"T","difficulty":"FOUNDATIONAL","estimatedHours":4,\
                "sortOrder":2}""");
        assertThat(topics()).containsExactly("move-1", "move-3", "move-2", "move-4");

        move("topics", "move-1", "DOWN");
        assertThat(topics()).containsExactly("move-3", "move-1", "move-2", "move-4");
        // What the page reads after a reload.
        assertThat(JsonPath.<List<String>>read(ana.get("/api/curriculum/tree").body(),
                "$..modules[?(@.slug == 'move-a')].topics[*].slug"))
                .containsExactly("move-3", "move-1", "move-2", "move-4");
    }

    @Test
    void movesAModuleWithItsTopics() throws Exception {
        HttpResponse<String> moved = move("modules", "move-a", "DOWN");
        assertThat(moved.statusCode()).isEqualTo(200);
        assertThat(moved.body()).isEqualTo("""
                {"slug":"move-a","skillSlug":"move-skill","title":"M","sortOrder":2}""");
        assertThat(modules()).containsExactly("move-b", "move-a", "move-c");
        assertThat(topics()).containsExactly("move-1", "move-2", "move-3", "move-4");
    }

    @Test
    void atTheEdgeNothingChanges() throws Exception {
        assertThat(move("topics", "move-1", "UP").statusCode()).isEqualTo(200);
        assertThat(move("topics", "move-4", "DOWN").statusCode()).isEqualTo(200);
        assertThat(move("topics", "move-other", "DOWN").statusCode()).isEqualTo(200);
        assertThat(topics()).containsExactly("move-1", "move-2", "move-3", "move-4");
        assertThat(parentOf("move-4")).isEqualTo("move-a");
        assertThat(parentOf("move-other")).isEqualTo("move-b");
    }

    /** An import can leave both: it writes 1, 2, 3... and does not touch rows created through the API. */
    @Test
    void tiesAndGapsInTheOrderDoNotGetInTheWay() throws Exception {
        jdbc.update("update topics set sort_order = 1 where slug in ('move-1', 'move-2', 'move-3')");
        jdbc.update("update topics set sort_order = 9 where slug = 'move-4'");

        move("topics", "move-3", "UP");

        assertThat(topics()).containsExactly("move-1", "move-3", "move-2", "move-4");
        assertThat(jdbc.queryForList("select sort_order from topics where slug like 'move-_' order by sort_order",
                Integer.class)).containsExactly(1, 2, 3, 4);
    }

    /** Without the lock, moves that read the same order would overwrite each other and lose or repeat positions. */
    @Test
    void simultaneousMovesAddUp() throws Exception {
        ApiClient bia = TestUsers.signIn(context, port);
        for (int round = 0; round < 10; round++) {
            List<String> before = topics();
            String first = before.get(0);
            List<Callable<Integer>> calls = new ArrayList<>();
            for (ApiClient client : List.of(ana, bia, ana)) {
                calls.add(() -> move(client, "topics", first, "DOWN").statusCode());
            }
            try (var threads = Executors.newFixedThreadPool(calls.size())) {
                for (Future<Integer> call : threads.invokeAll(calls)) {
                    assertThat(call.get()).isEqualTo(200);
                }
            }
            // Three moves down take the first of four to the end, and keep the others in order.
            assertThat(topics()).containsExactly(before.get(1), before.get(2), before.get(3), first);
        }
        assertThat(jdbc.queryForList("select sort_order from topics where slug like 'move-_' order by sort_order",
                Integer.class)).containsExactly(1, 2, 3, 4);
    }

    /**
     * ADR-0003: the order is structure, so moving never touches Mastery, Evidence or progress. Records every write to
     * any table, as in {@link TopicProgressIntegrationTest}, and compares what the user reads before and after.
     */
    @Test
    void movingWritesOnlyTheOrderAndKeepsMasteryAndProgress() throws Exception {
        assertThat(ana.put("/api/topics/move-2/progress", "{\"status\":\"done\"}").statusCode()).isEqualTo(200);
        assertThat(ana.post("/api/skills/move-skill/diagnostic", "{\"answer\":\"seen_not_mastered\"}").statusCode())
                .isLessThan(300);
        List<Object> before = userState();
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
            move("topics", "move-2", "UP");
            move("modules", "move-a", "DOWN");
            assertThat(jdbc.queryForList("select distinct table_name from write_log", String.class))
                    .containsExactlyInAnyOrder("topics", "modules");
        } finally {
            jdbc.execute("drop function log_write() cascade");
            jdbc.execute("drop table write_log");
        }
        assertThat(topics()).startsWith("move-2");
        assertThat(userState()).isEqualTo(before);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"direction\":\"up\"}", "{\"direction\":\"LEFT\"}", "{\"direction\":0}",
            "{\"direction\":null}", "{}", "null", "", "{"})
    void invalidDirectionIsRejected(String body) throws Exception {
        assertError(ana.post("/api/topics/move-2/move", body), 400, "invalid_request");
        assertError(ana.post("/api/modules/move-b/move", body), 400, "invalid_request");
        assertThat(topics()).containsExactly("move-1", "move-2", "move-3", "move-4");
        assertThat(modules()).containsExactly("move-a", "move-b", "move-c");
    }

    @Test
    void movingWhatDoesNotExistIsNotFound() throws Exception {
        assertError(move("topics", "move-none", "UP"), 404, "not_found");
        assertError(move("modules", "move-none", "UP"), 404, "not_found");
    }

    @Test
    void requiresASession() throws Exception {
        assertError(move(new ApiClient(port), "topics", "move-2", "UP"), 401, "unauthenticated");
        assertThat(topics()).containsExactly("move-1", "move-2", "move-3", "move-4");
    }

    private HttpResponse<String> move(String level, String slug, String direction) throws Exception {
        return move(ana, level, slug, direction);
    }

    private static HttpResponse<String> move(ApiClient client, String level, String slug, String direction)
            throws Exception {
        return client.post("/api/" + level + "/" + slug + "/move", "{\"direction\":\"" + direction + "\"}");
    }

    private List<String> topics() {
        return jdbc.queryForList("""
                select t.slug from topics t join modules m on m.id = t.module_id
                where m.slug = 'move-a' order by t.sort_order, t.id""", String.class);
    }

    private List<String> modules() {
        return jdbc.queryForList("select slug from modules where slug like 'move-%' order by sort_order, id", String.class);
    }

    private String parentOf(String topic) {
        return jdbc.queryForObject("select m.slug from topics t join modules m on m.id = t.module_id where t.slug = ?",
                String.class, topic);
    }

    private List<Object> userState() {
        return List.of(jdbc.queryForList("select * from user_topic_progress"),
                jdbc.queryForList("select * from evidence"), jdbc.queryForList("select * from user_skill_mastery"));
    }

    private void createTopic(String module, String slug) throws Exception {
        create("/api/topics", """
                {"moduleSlug":"%s","slug":"%s","title":"T","difficulty":"FOUNDATIONAL","estimatedHours":4}"""
                .formatted(module, slug));
    }

    private void create(String path, String body) throws Exception {
        HttpResponse<String> response = ana.post(path, body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(JsonPath.<String>read(response.body(), "$.error")).isEqualTo(code);
    }
}
