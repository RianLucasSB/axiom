package com.axiom.curriculum;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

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

/** Content progress per Learning Track through HTTP and a real Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class TrackProgressIntegrationTest {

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

    ApiClient ana;

    /**
     * {@code technical} has three Topics, spread over two Skills and three Modules; {@code english} has one, and
     * {@code no-topics} has none. They are saved out of order.
     */
    @BeforeEach
    void setUp() throws Exception {
        learningTracks.save(new LearningTrack(null, "no-topics", "No Topics", TrackKind.TECHNICAL, 3));
        LearningTrack english = learningTracks.save(new LearningTrack(null, "english", "E", TrackKind.ENGLISH, 2));
        LearningTrack technical = learningTracks.save(new LearningTrack(null, "technical", "T", TrackKind.TECHNICAL, 1));
        Skill first = skills.save(new Skill(null, technical.id(), "s1", "S1", null, 1));
        Skill second = skills.save(new Skill(null, technical.id(), "s2", "S2", null, 2));
        Skill speaking = skills.save(new Skill(null, english.id(), "s3", "S3", null, 1));
        topic(first, "a");
        topic(first, "b");
        topic(second, "c");
        topic(speaking, "d");
        ana = TestUsers.signIn(context, port);
    }

    /** Requests only see committed data, so there is no rollback, and the database is shared with other test classes. */
    @AfterEach
    void cleanUp() {
        for (String table : List.of("user_topic_progress", "topics", "modules", "skills", "learning_tracks")) {
            jdbc.update("delete from " + table);
        }
    }

    @Test
    void withoutProgressEveryTrackIsListedWithZeroDone() throws Exception {
        assertThat(progress(ana)).containsExactly("technical TECHNICAL 0/3", "english ENGLISH 0/1",
                "no-topics TECHNICAL 0/0");
    }

    @Test
    void onlyDoneTopicsCountAndReopeningUncounts() throws Exception {
        put(ana, "a", "done");
        put(ana, "b", "in_progress");
        put(ana, "c", "done");
        put(ana, "d", "done");
        assertThat(progress(ana)).containsExactly("technical TECHNICAL 2/3", "english ENGLISH 1/1",
                "no-topics TECHNICAL 0/0");

        put(ana, "a", "in_progress");
        put(ana, "c", "not_started");
        assertThat(progress(ana)).startsWith("technical TECHNICAL 0/3");
    }

    @Test
    void eachUserSeesOnlyTheirOwnProgress() throws Exception {
        ApiClient bia = TestUsers.signIn(context, port);
        put(ana, "a", "done");
        put(bia, "a", "done");
        put(bia, "b", "done");

        assertThat(progress(ana)).startsWith("technical TECHNICAL 1/3");
        assertThat(progress(bia)).startsWith("technical TECHNICAL 2/3");
    }

    /** The exact fields: no Mastery next to the progress (ADR-0003). */
    @Test
    void answersOnlyContentProgress() throws Exception {
        List<Map<String, Object>> tracks = JsonPath.read(get(ana).body(), "$.tracks");

        assertThat(tracks).allSatisfy(track -> assertThat(track).containsOnlyKeys("id", "slug", "title", "kind",
                "doneTopics", "totalTopics"));
    }

    @Test
    void requiresASession() throws Exception {
        assertThat(get(new ApiClient(port)).statusCode()).isEqualTo(401);
    }

    private void topic(Skill skill, String slug) {
        Module module = modules.save(new Module(null, skill.id(), slug, "Module", 1));
        topics.save(new Topic(null, module.id(), slug, "Topic", Difficulty.FOUNDATIONAL, 4, 1));
    }

    private static void put(ApiClient client, String topic, String status) throws Exception {
        assertThat(client.put("/api/topics/" + topic + "/progress", "{\"status\":\"" + status + "\"}").statusCode())
                .isEqualTo(200);
    }

    private static HttpResponse<String> get(ApiClient client) throws Exception {
        return client.get("/api/curriculum/progress");
    }

    private static List<String> progress(ApiClient client) throws Exception {
        HttpResponse<String> response = get(client);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JsonPath.<List<Map<String, Object>>>read(response.body(), "$.tracks").stream()
                .map(track -> "%s %s %s/%s".formatted(track.get("slug"), track.get("kind"), track.get("doneTopics"),
                        track.get("totalTopics")))
                .toList();
    }
}
