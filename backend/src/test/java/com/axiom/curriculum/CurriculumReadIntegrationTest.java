package com.axiom.curriculum;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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
import com.axiom.curriculum.TrackDefinition.TopicEntry;
import com.axiom.identity.ApiClient;
import com.axiom.identity.TestUsers;

/** Curriculum tree and Topic detail through HTTP and a real Postgres, filled by the importer. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class CurriculumReadIntegrationTest {

    static final Path REAL_CURRICULUM = Path.of("../curriculum");

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    CurriculumImporter importer;

    @TempDir
    Path root;

    ApiClient ana;

    @BeforeEach
    void signIn() throws Exception {
        ana = TestUsers.signIn(context, port);
    }

    /** Requests only see committed data, so there is no rollback, and the database is shared with other test classes. */
    @AfterEach
    void deleteCurriculum() {
        for (String table : List.of("user_topic_progress", "user_resource_statuses", "topic_prerequisites",
                "learning_objectives", "learning_resources", "topics", "modules", "skills", "learning_tracks")) {
            jdbc.update("delete from " + table);
        }
    }

    @Test
    void treeHasTheWholeRealCurriculumInTheOrderOfTheYamls() throws Exception {
        List<TrackDefinition> definitions = CurriculumFiles.read(REAL_CURRICULUM);
        importer.importAll(definitions);

        String tree = ok("/api/curriculum/tree");

        assertThat(topicPaths(tree)).isNotEmpty().isEqualTo(topicPaths(definitions));
        assertThat(JsonPath.<List<String>>read(tree, "$.tracks[*].slug"))
                .isEqualTo(definitions.stream().map(definition -> definition.file().slug()).toList());
        assertThat(JsonPath.<List<String>>read(tree, "$.tracks[?(@.kind == 'ENGLISH')].slug"))
                .containsExactly("english");
    }

    @Test
    void orderComesFromSortOrderAndNotFromTheIds() throws Exception {
        importSmallCurriculum();
        // Created after its siblings, so it has the highest ids, but goes first in every level.
        jdbc.update("insert into learning_tracks (slug, title, kind, sort_order) values ('new', 'N', 'TECHNICAL', 0)");
        jdbc.update("""
                insert into skills (learning_track_id, slug, title, sort_order)
                select id, 'new', 'N', 0 from learning_tracks where slug = 'first-track'""");
        jdbc.update("""
                insert into modules (skill_id, slug, title, sort_order)
                select id, 'new', 'N', 0 from skills where slug = 'first-skill'""");
        jdbc.update("""
                insert into topics (module_id, slug, title, difficulty, estimated_hours, sort_order)
                select id, 'new', 'N', 'ADVANCED', 1, 0 from modules where slug = 'first-module'""");

        String tree = ok("/api/curriculum/tree");

        assertThat(JsonPath.<List<String>>read(tree, "$.tracks[*].slug"))
                .containsExactly("new", "first-track", "second-track");
        assertThat(JsonPath.<List<String>>read(tree, "$.tracks[1].skills[*].slug"))
                .containsExactly("new", "first-skill");
        assertThat(JsonPath.<List<String>>read(tree, "$.tracks[1].skills[1].modules[*].slug"))
                .containsExactly("new", "first-module");
        assertThat(JsonPath.<List<String>>read(tree, "$.tracks[1].skills[1].modules[1].topics[*].slug"))
                .containsExactly("new", "first-topic");
        // Levels without children are listed too.
        assertThat(JsonPath.<List<Object>>read(tree, "$.tracks[0].skills")).isEmpty();
        assertThat(JsonPath.<List<Object>>read(tree, "$.tracks[1].skills[0].modules")).isEmpty();
        assertThat(JsonPath.<List<Object>>read(tree, "$.tracks[1].skills[1].modules[0].topics")).isEmpty();
    }

    @Test
    void treeIsEmptyBeforeTheFirstImport() throws Exception {
        assertThat(ok("/api/curriculum/tree")).isEqualTo("{\"tracks\":[]}");
    }

    @Test
    void topicHasItsPlaceObjectivesAndResources() throws Exception {
        importSmallCurriculum();

        Map<String, Object> topic = JsonPath.read(ok("/api/topics/first-topic"), "$");
        Object progress = topic.remove("progress"); // the only object without an id
        withoutIds(topic).put("progress", progress);

        assertThat(topic).isEqualTo(JsonPath.<Map<String, Object>>read("""
                {
                  "slug": "first-topic", "title": "First topic", "difficulty": "FOUNDATIONAL", "estimatedHours": 4,
                  "learningTrack": {"slug": "first-track", "title": "First", "kind": "TECHNICAL"},
                  "skill": {"slug": "first-skill", "title": "First skill"},
                  "module": {"slug": "first-module", "title": "First module"},
                  "learningObjectives": [{"description": "Explain it"}, {"description": "Apply it"}],
                  "learningResources": [
                    {"type": "COURSE", "title": "Course", "url": "https://example.com/course", "priority": "PRIMARY",
                     "notes": "Notes", "status": "not_started"},
                    {"type": "PRACTICE", "title": "Exercise", "url": null, "priority": "PRACTICE", "notes": null,
                     "status": "not_started"}
                  ],
                  "prerequisites": [],
                  "progress": {"status": "not_started", "startedAt": null, "completedAt": null}
                }""", "$"));
    }

    @Test
    void topicListsOnlyItsDirectPrerequisitesInCurriculumOrder() throws Exception {
        CurriculumFixture files = new CurriculumFixture(root);
        files.replace("02-second/track.yaml", "[second-topic]", "[second-topic, last-topic]");
        files.write("02-second/topics.yaml", """
                - id: second-topic
                  title: Second topic
                  prerequisites: [first-topic]
                  difficulty: advanced
                  estimated_hours: 8
                - id: last-topic
                  title: Last topic
                  prerequisites: [second-topic, first-topic]
                  difficulty: advanced
                  estimated_hours: 8
                """);
        importer.importAll(CurriculumFiles.read(root));

        assertThat(JsonPath.<List<String>>read(ok("/api/topics/last-topic"), "$.prerequisites[*].slug"))
                .containsExactly("first-topic", "second-topic");
        String second = ok("/api/topics/second-topic");
        assertThat(JsonPath.<List<String>>read(second, "$.prerequisites[*].slug")).containsExactly("first-topic");
        assertThat(JsonPath.<Integer>read(second, "$.prerequisites[0].id"))
                .isEqualTo(JsonPath.<Integer>read(ok("/api/topics/first-topic"), "$.id"));
        assertThat(JsonPath.<String>read(second, "$.learningTrack.kind")).isEqualTo("ENGLISH");
    }

    @Test
    void readsBackTheProgressThatWasSaved() throws Exception {
        importSmallCurriculum();
        assertThat(this.<String>read(ana, "/api/topics/first-topic", "$.progress.status")).isEqualTo("not_started");
        assertThat(treeStatuses(ana)).containsExactly("not_started", "not_started");

        for (String status : List.of("in_progress", "done", "in_progress", "not_started")) {
            Map<String, Object> saved = JsonPath.read(putProgress(ana, "first-topic", status), "$");

            assertThat(this.<Map<String, Object>>read(ana, "/api/topics/first-topic", "$.progress")).isEqualTo(saved)
                    .containsEntry("status", status);
            assertThat(treeStatuses(ana)).containsExactly(status, "not_started");
        }
    }

    @Test
    void prerequisitesTellWhetherTheUserIsDoneWithThem() throws Exception {
        importSmallCurriculum();
        String inTree = "$.tracks[1].skills[0].modules[0].topics[0].prerequisites";
        assertThat(this.<List<Object>>read(ana, "/api/curriculum/tree",
                "$.tracks[0].skills[0].modules[0].topics[0].prerequisites")).isEmpty();

        for (String status : List.of("not_started", "in_progress", "done")) {
            putProgress(ana, "first-topic", status);

            List<Map<String, Object>> prerequisites = read(ana, "/api/curriculum/tree", inTree);
            assertThat(prerequisites).singleElement().satisfies(prerequisite -> assertThat(prerequisite)
                    .containsOnlyKeys("id", "slug", "title", "status")
                    .containsEntry("slug", "first-topic").containsEntry("title", "First topic")
                    .containsEntry("status", status));
            assertThat(this.<List<Map<String, Object>>>read(ana, "/api/topics/second-topic", "$.prerequisites"))
                    .isEqualTo(prerequisites);
        }
    }

    @Test
    void progressOfAnotherUserNeverShowsUp() throws Exception {
        importSmallCurriculum();
        ApiClient bia = TestUsers.signIn(context, port);
        putProgress(ana, "first-topic", "done");

        assertThat(treeStatuses(bia)).containsExactly("not_started", "not_started");
        assertThat(this.<Map<String, Object>>read(bia, "/api/topics/first-topic", "$.progress"))
                .containsEntry("status", "not_started").containsEntry("startedAt", null)
                .containsEntry("completedAt", null);
        assertThat(this.<String>read(bia, "/api/topics/second-topic", "$.prerequisites[0].status"))
                .isEqualTo("not_started");

        putProgress(bia, "first-topic", "in_progress");
        assertThat(treeStatuses(bia)).containsExactly("in_progress", "not_started");
        assertThat(treeStatuses(ana)).containsExactly("done", "not_started");
    }

    @Test
    void unknownTopicIsNotFound() throws Exception {
        HttpResponse<String> response = ana.get("/api/topics/no-such-topic");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).isEqualTo("{\"error\":\"not_found\"}");
    }

    /** The answer without a session does not tell whether the Topic exists. */
    @ParameterizedTest
    @ValueSource(strings = {"/api/curriculum/tree", "/api/topics/first-topic", "/api/topics/no-such-topic"})
    void requiresASession(String path) throws Exception {
        importSmallCurriculum();

        HttpResponse<String> response = new ApiClient(port).get(path);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).isEqualTo("{\"error\":\"unauthenticated\"}");
    }

    private void importSmallCurriculum() throws Exception {
        importer.importAll(CurriculumFiles.read(new CurriculumFixture(root).root));
    }

    private String ok(String path) throws Exception {
        return ok(ana.get(path));
    }

    private static String ok(HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return response.body();
    }

    private <T> T read(ApiClient client, String path, String jsonPath) throws Exception {
        return JsonPath.read(ok(client.get(path)), jsonPath);
    }

    private List<String> treeStatuses(ApiClient client) throws Exception {
        return read(client, "/api/curriculum/tree", "$.tracks[*].skills[*].modules[*].topics[*].status");
    }

    private static String putProgress(ApiClient client, String slug, String status) throws Exception {
        return ok(client.put("/api/topics/" + slug + "/progress", "{\"status\":\"" + status + "\"}"));
    }

    /** One line per Topic, in order, with everything the tree says about it and its ancestors. */
    private static List<String> topicPaths(List<TrackDefinition> definitions) {
        List<String> paths = new ArrayList<>();
        for (TrackDefinition definition : definitions) {
            Map<String, TopicEntry> topics = definition.topics().stream()
                    .collect(Collectors.toMap(TopicEntry::id, Function.identity()));
            var track = definition.file();
            track.skills().forEach(skill -> skill.modules().forEach(module -> module.topics().forEach(id -> {
                TopicEntry topic = topics.get(id);
                paths.add(String.join(" | ", track.slug(), track.title(), track.kind().name(),
                        skill.slug(), skill.title(), String.valueOf(skill.description()),
                        module.slug(), module.title(), id, topic.title(), topic.difficulty().name(),
                        topic.estimatedHours().toString()));
            })));
        }
        return paths;
    }

    private static List<String> topicPaths(String tree) {
        List<String> paths = new ArrayList<>();
        for (Map<String, Object> track : children(JsonPath.read(tree, "$"), "tracks")) {
            for (Map<String, Object> skill : children(track, "skills")) {
                for (Map<String, Object> module : children(skill, "modules")) {
                    for (Map<String, Object> topic : children(module, "topics")) {
                        paths.add(String.join(" | ", text(track, "slug"), text(track, "title"), text(track, "kind"),
                                text(skill, "slug"), text(skill, "title"), text(skill, "description"),
                                text(module, "slug"), text(module, "title"), text(topic, "slug"),
                                text(topic, "title"), text(topic, "difficulty"), text(topic, "estimatedHours")));
                    }
                }
            }
        }
        return paths;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> children(Map<String, Object> parent, String name) {
        return (List<Map<String, Object>>) parent.get(name);
    }

    private static String text(Map<String, Object> node, String name) {
        return String.valueOf(node.get(name));
    }

    /** Checks that every object has an id and removes it, because ids change on each run. */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> withoutIds(Map<String, Object> node) {
        assertThat(node.remove("id")).isInstanceOf(Integer.class);
        for (Object value : node.values()) {
            if (value instanceof Map<?, ?> child) {
                withoutIds((Map<String, Object>) child);
            } else if (value instanceof List<?> list) {
                list.forEach(item -> withoutIds((Map<String, Object>) item));
            }
        }
        return node;
    }
}
