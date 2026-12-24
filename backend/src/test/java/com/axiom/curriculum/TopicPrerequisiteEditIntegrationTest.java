package com.axiom.curriculum;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import com.axiom.TestcontainersConfiguration;
import com.axiom.identity.ApiClient;
import com.axiom.identity.TestUsers;

/** Adding and removing prerequisites through HTTP and a real Postgres, never letting a cycle in. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class TopicPrerequisiteEditIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transaction;

    ApiClient ana;

    /** Topics pre-a, pre-b, pre-c and pre-d, titled A to D, in this order and without prerequisites. */
    @BeforeEach
    void setUp() throws Exception {
        jdbc.update("insert into learning_tracks (slug, title, kind, sort_order) values ('pre-track', 'T', 'TECHNICAL', 1)");
        jdbc.update("insert into skills (learning_track_id, slug, title, sort_order)"
                + " select id, 'pre-skill', 'S', 1 from learning_tracks where slug = 'pre-track'");
        jdbc.update("insert into modules (skill_id, slug, title, sort_order)"
                + " select id, 'pre-module', 'M', 1 from skills where slug = 'pre-skill'");
        jdbc.update("""
                insert into topics (module_id, slug, title, difficulty, estimated_hours, sort_order)
                select m.id, 'pre-' || lower(v.title), v.title, 'FOUNDATIONAL', 4, v.n
                from modules m, (values ('A', 1), ('B', 2), ('C', 3), ('D', 4)) v(title, n)
                where m.slug = 'pre-module'""");
        ana = TestUsers.signIn(context, port);
    }

    /** Requests commit, and the database is shared with other test classes. */
    @AfterEach
    void cleanUp() {
        jdbc.update("delete from user_topic_progress");
        jdbc.update("delete from users");
        jdbc.update("delete from topic_prerequisites where topic_id in (select id from topics where slug like 'pre-%')");
        for (String table : List.of("topics", "modules", "skills", "learning_tracks")) {
            jdbc.update("delete from " + table + " where slug like 'pre-%'");
        }
    }

    @Test
    void addsInCurriculumOrderAndShowsInTheTopicAndInTheTree() throws Exception {
        assertThat(ana.put("/api/topics/pre-b/progress", "{\"status\":\"done\"}").statusCode()).isEqualTo(200);
        assertThat(add("pre-d", "pre-c").statusCode()).isEqualTo(200);
        HttpResponse<String> added = add("pre-d", "pre-b");

        assertThat(added.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<List<String>>read(added.body(), "$.prerequisites[*].slug"))
                .containsExactly("pre-b", "pre-c");
        assertThat(JsonPath.<List<String>>read(added.body(), "$.prerequisites[*].status"))
                .containsExactly("done", "not_started");
        assertThat(prerequisitesInTopic("pre-d")).containsExactly("pre-b", "pre-c");
        assertThat(prerequisitesInTree("pre-d")).containsExactly("pre-b", "pre-c");
    }

    @Test
    void removesFromTheTopicAndFromTheTree() throws Exception {
        add("pre-d", "pre-b");
        add("pre-d", "pre-c");

        assertThat(remove("pre-d", "pre-b").statusCode()).isEqualTo(204);

        assertThat(prerequisitesInTopic("pre-d")).containsExactly("pre-c");
        assertThat(prerequisitesInTree("pre-d")).containsExactly("pre-c");
        assertError(remove("pre-d", "pre-b"), 404, "not_found");
    }

    @Test
    void addingTwiceKeepsOne() throws Exception {
        add("pre-a", "pre-b");
        assertThat(add("pre-a", "pre-b").statusCode()).isEqualTo(200);
        assertThat(edges()).containsExactly("pre-a -> pre-b");
    }

    @Test
    void aTopicIsNotItsOwnPrerequisite() throws Exception {
        assertCycle(add("pre-a", "pre-a"), "pre-a", "pre-a");
        assertThat(edges()).isEmpty();
    }

    @Test
    void directCycleIsRefused() throws Exception {
        add("pre-a", "pre-b");
        assertCycle(add("pre-b", "pre-a"), "pre-b", "pre-a", "pre-b");
        assertThat(edges()).containsExactly("pre-a -> pre-b");
    }

    /** A -> B -> C -> A. */
    @Test
    void transitiveCycleIsRefusedAndTheAnswerTellsThePath() throws Exception {
        add("pre-a", "pre-b");
        add("pre-b", "pre-c");
        add("pre-c", "pre-d"); // Not part of the cycle.

        HttpResponse<String> refused = add("pre-c", "pre-a");

        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).isEqualTo("""
                {"error":"prerequisite_cycle","message":"Os pré-requisitos formariam um ciclo: C → A → B → C.",\
                "cycle":[{"slug":"pre-c","title":"C"},{"slug":"pre-a","title":"A"},{"slug":"pre-b","title":"B"},\
                {"slug":"pre-c","title":"C"}]}""");
        assertThat(edges()).containsExactly("pre-a -> pre-b", "pre-b -> pre-c", "pre-c -> pre-d");

        // Without one of the links there is no cycle any more.
        assertThat(remove("pre-b", "pre-c").statusCode()).isEqualTo(204);
        assertThat(add("pre-c", "pre-a").statusCode()).isEqualTo(200);
    }

    @Test
    void sharedPrerequisiteIsNotACycle() throws Exception {
        add("pre-a", "pre-b");
        add("pre-a", "pre-c");
        add("pre-b", "pre-d");
        assertThat(add("pre-c", "pre-d").statusCode()).isEqualTo(200);
    }

    /** Each one is fine on its own; only the two together form the cycle. */
    @RepeatedTest(5)
    void simultaneousAdditionsDoNotFormACycle() throws Exception {
        add("pre-b", "pre-c");
        CyclicBarrier start = new CyclicBarrier(2);
        ApiClient bia = TestUsers.signIn(context, port);

        List<Integer> statuses = inParallel(
                () -> {
                    start.await();
                    return ana.put("/api/topics/pre-a/prerequisites/pre-b", "").statusCode();
                },
                () -> {
                    start.await();
                    return bia.put("/api/topics/pre-c/prerequisites/pre-a", "").statusCode();
                });

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(edges()).hasSize(2);
    }

    /** The race above, made certain: the other writer has inserted its row but not committed when the request comes. */
    @Test
    void waitsForAnotherWriterAndSeesItsRow() throws Exception {
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<HttpResponse<String>> request = transaction.execute(status -> {
                jdbc.update("""
                        insert into topic_prerequisites (topic_id, prerequisite_topic_id)
                        select t.id, p.id from topics t, topics p where t.slug = 'pre-a' and p.slug = 'pre-b'""");
                Future<HttpResponse<String>> pending = executor.submit(() -> add("pre-b", "pre-a"));
                awaitBlockedRequest();
                return pending;
            });
            assertCycle(request.get(10, TimeUnit.SECONDS), "pre-b", "pre-a", "pre-b");
        }
        assertThat(edges()).containsExactly("pre-a -> pre-b");
    }

    @Test
    void bothTopicsMustExist() throws Exception {
        assertError(add("pre-none", "pre-a"), 404, "not_found");
        assertError(add("pre-a", "pre-none"), 404, "prerequisite_not_found");
        assertError(remove("pre-none", "pre-a"), 404, "not_found");
    }

    @Test
    void requiresASession() throws Exception {
        add("pre-a", "pre-b");
        ApiClient anonymous = new ApiClient(port);
        assertError(anonymous.put("/api/topics/pre-a/prerequisites/pre-c", ""), 401, "unauthenticated");
        assertError(anonymous.delete("/api/topics/pre-a/prerequisites/pre-b"), 401, "unauthenticated");
        assertThat(edges()).containsExactly("pre-a -> pre-b");
    }

    private HttpResponse<String> add(String topic, String prerequisite) throws Exception {
        return ana.put("/api/topics/" + topic + "/prerequisites/" + prerequisite, "");
    }

    private HttpResponse<String> remove(String topic, String prerequisite) throws Exception {
        return ana.delete("/api/topics/" + topic + "/prerequisites/" + prerequisite);
    }

    private List<String> prerequisitesInTopic(String slug) throws Exception {
        return JsonPath.read(ana.get("/api/topics/" + slug).body(), "$.prerequisites[*].slug");
    }

    private List<String> prerequisitesInTree(String slug) throws Exception {
        return JsonPath.read(ana.get("/api/curriculum/tree").body(),
                "$..topics[?(@.slug == '" + slug + "')].prerequisites[*].slug");
    }

    private List<String> edges() {
        return jdbc.queryForList("""
                select t.slug || ' -> ' || p.slug from topic_prerequisites tp
                join topics t on t.id = tp.topic_id join topics p on p.id = tp.prerequisite_topic_id
                where t.slug like 'pre-%' order by 1""", String.class);
    }

    private void awaitBlockedRequest() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (jdbc.queryForObject("""
                select count(*) from pg_locks
                where relation = 'topic_prerequisites'::regclass and not granted""", Integer.class) == 0) {
            assertThat(System.nanoTime()).as("the request should wait for the other writer").isLessThan(deadline);
            Thread.onSpinWait();
        }
    }

    private static List<Integer> inParallel(Callable<Integer> first, Callable<Integer> second) throws Exception {
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Integer> one = executor.submit(first);
            Future<Integer> two = executor.submit(second);
            return List.of(one.get(20, TimeUnit.SECONDS), two.get(20, TimeUnit.SECONDS));
        }
    }

    private static void assertCycle(HttpResponse<String> response, String... slugs) {
        assertError(response, 409, "prerequisite_cycle");
        assertThat(JsonPath.<List<String>>read(response.body(), "$.cycle[*].slug")).containsExactly(slugs);
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(JsonPath.<String>read(response.body(), "$.error")).isEqualTo(code);
    }
}
