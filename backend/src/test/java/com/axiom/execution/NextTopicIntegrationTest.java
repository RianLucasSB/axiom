package com.axiom.execution;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

/** Which Topic is suggested next, through HTTP and a real Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class NextTopicIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    ApiClient ana;

    /** In curriculum order: "blocked" needs "base", which comes later; then English, a track of its own. */
    @BeforeEach
    void createCurriculum() throws Exception {
        long technical = module("next-technical", "TECHNICAL", 1);
        long blocked = topic(technical, "next-blocked", 1);
        long base = topic(technical, "next-base", 2);
        topic(module("next-english", "ENGLISH", 2), "next-speaking", 1);
        jdbc.update("insert into topic_prerequisites (topic_id, prerequisite_topic_id) values (?, ?)", blocked, base);
        activity(base, "Read", 1);
        activity(base, "Practise", 2);
        ana = TestUsers.signIn(context, port);
    }

    /** Not transactional, because the server runs in other threads. */
    @AfterEach
    void deleteCurriculum() {
        jdbc.update("delete from user_activity_statuses");
        jdbc.update("delete from user_topic_progress");
        jdbc.update("delete from activities");
        jdbc.update("delete from topic_prerequisites");
        jdbc.update("delete from topics where slug like 'next-%'");
        jdbc.update("delete from modules where slug like 'next-%'");
        jdbc.update("delete from skills where slug like 'next-%'");
        jdbc.update("delete from learning_tracks where slug like 'next-%'");
    }

    @Test
    void topicWithPendingPrerequisiteIsSkippedAndEnglishIsSuggestedApart() throws Exception {
        assertThat(slugs(ana)).containsExactly("next-base", "next-speaking");
        assertThat(JsonPath.<List<String>>read(next(ana), "$.topics[*].trackKind"))
                .containsExactly("TECHNICAL", "ENGLISH");
        assertThat(JsonPath.<List<String>>read(next(ana), "$.topics[0].activities[*].title"))
                .containsExactly("Read", "Practise");
    }

    @Test
    void startingThePrerequisiteIsNotEnoughAndFinishingItUnlocksTheTopic() throws Exception {
        progress("next-base", "in_progress");
        assertThat(slugs(ana)).containsExactly("next-base", "next-speaking");
        assertThat(JsonPath.<Boolean>read(next(ana), "$.topics[0].inProgress")).isTrue();

        progress("next-base", "done");
        assertThat(slugs(ana)).containsExactly("next-blocked", "next-speaking");
        assertThat(JsonPath.<List<String>>read(next(ana), "$.topics[0].satisfiedPrerequisites"))
                .containsExactly("next-base");
    }

    @Test
    void progressOfAnotherUserDoesNotCount() throws Exception {
        progress("next-base", "done");
        assertThat(slugs(TestUsers.signIn(context, port))).containsExactly("next-base", "next-speaking");
    }

    @Test
    void doneActivitiesAreLeftOut() throws Exception {
        jdbc.update("""
                insert into user_activity_statuses (user_id, activity_id, status)
                select ?::uuid, id, 'DONE' from activities where title = 'Read'""",
                JsonPath.<String>read(ana.get("/api/me").body(), "$.id"));
        assertThat(JsonPath.<List<String>>read(next(ana), "$.topics[0].activities[*].title"))
                .containsExactly("Practise");
    }

    @Test
    void aStartedActivityPutsTheTopicInProgressUnlessTheUserChoseAStatus() throws Exception {
        long read = jdbc.queryForObject("select id from activities where title = 'Read'", Long.class);
        assertThat(JsonPath.<Boolean>read(next(ana), "$.topics[0].inProgress")).isFalse();

        assertThat(ana.put("/api/activities/" + read + "/status", "{\"status\":\"DONE\"}").statusCode()).isEqualTo(200);
        assertThat(JsonPath.<Boolean>read(next(ana), "$.topics[0].inProgress")).isTrue();
        assertThat(JsonPath.<Boolean>read(next(TestUsers.signIn(context, port)), "$.topics[0].inProgress")).isFalse();

        progress("next-base", "not_started");
        assertThat(JsonPath.<Boolean>read(next(ana), "$.topics[0].inProgress")).isFalse();
    }

    @Test
    void nothingIsSuggestedWhenEverythingIsDone() throws Exception {
        for (String slug : List.of("next-base", "next-blocked", "next-speaking")) {
            progress(slug, "done");
        }
        assertThat(next(ana)).isEqualTo("{\"topics\":[]}");
    }

    @Test
    void requiresASession() throws Exception {
        assertThat(new ApiClient(port).get("/api/activities/next").statusCode()).isEqualTo(401);
    }

    private static String next(ApiClient client) throws Exception {
        var response = client.get("/api/activities/next");
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    private static List<String> slugs(ApiClient client) throws Exception {
        return JsonPath.read(next(client), "$.topics[*].slug");
    }

    private void progress(String slug, String status) throws Exception {
        assertThat(ana.put("/api/topics/" + slug + "/progress", "{\"status\":\"" + status + "\"}").statusCode())
                .isEqualTo(200);
    }

    private long module(String slug, String kind, int order) {
        long track = insert("insert into learning_tracks (slug, title, kind, sort_order) values (?, 'T', ?, ?)",
                slug, kind, order);
        long skill = insert("insert into skills (learning_track_id, slug, title, sort_order) values (?, ?, 'S', 1)",
                track, slug);
        return insert("insert into modules (skill_id, slug, title, sort_order) values (?, ?, 'M', 1)", skill, slug);
    }

    private long topic(long module, String slug, int order) {
        return insert("insert into topics (module_id, slug, title, difficulty, estimated_hours, sort_order)"
                + " values (?, ?, ?, 'FOUNDATIONAL', 5, ?)", module, slug, slug, order);
    }

    private void activity(long topic, String title, int order) {
        insert("insert into activities (topic_id, type, title, estimated_duration_minutes, priority, sort_order)"
                + " values (?, 'COURSE', ?, 30, 'HIGH', ?)", topic, title, order);
    }

    private long insert(String sql, Object... args) {
        return jdbc.queryForObject(sql + " returning id", Long.class, args);
    }
}
