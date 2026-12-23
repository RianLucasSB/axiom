package com.axiom.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.axiom.TestcontainersConfiguration;
import com.axiom.identity.ApiClient;
import com.axiom.identity.TestUsers;

/** Study Notes through HTTP and a real Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class StudyNoteIntegrationTest {

    private static final String TOPIC = "note-topic";
    private static final String OTHER_TOPIC = "note-other-topic";

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    ApiClient ana;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.update("insert into learning_tracks (slug, title, kind, sort_order)"
                + " values ('note-track', 'T', 'TECHNICAL', 1)");
        jdbc.update("insert into skills (learning_track_id, slug, title, sort_order)"
                + " select id, 'note-skill', 'S', 1 from learning_tracks where slug = 'note-track'");
        jdbc.update("insert into modules (skill_id, slug, title, sort_order)"
                + " select id, 'note-module', 'M', 1 from skills where slug = 'note-skill'");
        for (String slug : List.of(TOPIC, OTHER_TOPIC)) {
            jdbc.update("insert into topics (module_id, slug, title, difficulty, estimated_hours, sort_order)"
                    + " select id, ?, 'Topic', 'FOUNDATIONAL', 5, 1 from modules where slug = 'note-module'", slug);
        }
        ana = TestUsers.signIn(context, port);
    }

    /** Not transactional, because the server runs in other threads. */
    @AfterEach
    void cleanUp() {
        jdbc.update("delete from study_notes");
        jdbc.update("delete from study_sessions where topic_id in (select id from topics where slug like 'note-%')");
        for (String table : List.of("topics", "modules", "skills", "learning_tracks")) {
            jdbc.update("delete from " + table + " where slug like 'note-%'");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"summary", "explanation", "question", "example"})
    void createsReadsEditsAndDeletes(String type) throws Exception {
        HttpResponse<String> created = ana.post("/api/notes", """
                {"topicSlug":"note-topic","type":"%s","content":"    code\\n\\n**bold** <b>é</b>\\n"}""".formatted(type));

        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        assertThat(JsonPath.<Map<String, Object>>read(created.body(), "$"))
                .containsOnlyKeys("id", "type", "content", "topicSlug", "studySessionId", "createdAt")
                .containsEntry("type", type)
                .containsEntry("content", "    code\n\n**bold** <b>é</b>\n")
                .containsEntry("topicSlug", TOPIC)
                .containsEntry("studySessionId", null);
        String path = "/api/notes/" + id(created);
        assertThat(ana.get(path).body()).isEqualTo(created.body());

        HttpResponse<String> edited = ana.put(path, """
                {"type":"question","content":"Why?","topicSlug":"note-other-topic"}""");
        assertThat(edited.statusCode()).as(edited.body()).isEqualTo(200);
        assertThat(JsonPath.<Map<String, Object>>read(edited.body(), "$"))
                .containsEntry("id", id(created))
                .containsEntry("type", "question")
                .containsEntry("content", "Why?")
                .containsEntry("topicSlug", TOPIC)
                .containsEntry("createdAt", JsonPath.read(created.body(), "$.createdAt"));
        assertThat(ana.get(path).body()).isEqualTo(edited.body());

        assertThat(ana.delete(path).statusCode()).isEqualTo(204);
        assertError(ana.get(path), 404, "not_found");
        assertError(ana.delete(path), 404, "not_found");
        assertThat(noteCount()).isZero();
    }

    @Test
    void aNoteTakenInASessionAlsoRecordsItsTopic() throws Exception {
        String session = startSession(ana, TOPIC);

        String note = create(ana, "\"studySessionId\":\"" + session + "\"");

        assertThat(jdbc.queryForMap("""
                select t.slug, n.study_session_id::text as session from study_notes n join topics t on t.id = n.topic_id
                where n.id = ?::uuid""", note)).containsEntry("slug", TOPIC).containsEntry("session", session);
        // Naming the Topic as well is fine, as long as it is the same.
        create(ana, "\"topicSlug\":\"note-topic\",\"studySessionId\":\"" + session + "\"");
        assertError(ana.post("/api/notes", body("\"topicSlug\":\"note-other-topic\",\"studySessionId\":\"" + session
                + "\"")), 400, "invalid_topic");
        assertThat(noteCount()).isEqualTo(2);
    }

    @Test
    void listsNewestFirstAndFiltersByTopicAndSession() throws Exception {
        assertThat(ana.get("/api/notes").body()).isEqualTo("[]");
        String session = startSession(ana, TOPIC);
        String ofTopic = create(ana, "\"topicSlug\":\"note-topic\"");
        String ofOther = create(ana, "\"topicSlug\":\"note-other-topic\"");
        String ofSession = create(ana, "\"studySessionId\":\"" + session + "\"");

        assertThat(list(ana, "")).containsExactly(ofSession, ofOther, ofTopic);
        assertThat(list(ana, "?topicSlug=note-topic")).containsExactly(ofSession, ofTopic);
        assertThat(list(ana, "?topicSlug=note-other-topic")).containsExactly(ofOther);
        assertThat(list(ana, "?studySessionId=" + session)).containsExactly(ofSession);
        assertThat(list(ana, "?topicSlug=note-other-topic&studySessionId=" + session)).isEmpty();
        assertThat(list(ana, "?topicSlug=no-such-topic")).isEmpty();
        assertThat(list(ana, "?topicSlug=%00")).isEmpty();
        assertThat(list(ana, "?studySessionId=" + UUID.randomUUID())).isEmpty();
        assertError(ana.get("/api/notes?studySessionId=x"), 400, "invalid_request");
    }

    @Test
    void notesBelongToEachUser() throws Exception {
        ApiClient bia = TestUsers.signIn(context, port);
        String session = startSession(ana, TOPIC);
        String note = create(ana, "\"studySessionId\":\"" + session + "\"");
        String saved = ana.get("/api/notes/" + note).body();

        assertError(bia.get("/api/notes/" + note), 404, "not_found");
        assertError(bia.put("/api/notes/" + note, body("\"topicSlug\":\"note-topic\"")), 404, "not_found");
        assertError(bia.delete("/api/notes/" + note), 404, "not_found");
        assertThat(list(bia, "")).isEmpty();
        assertThat(list(bia, "?topicSlug=note-topic")).isEmpty();
        assertThat(list(bia, "?studySessionId=" + session)).isEmpty();
        // The same answer as for a session that does not exist.
        for (String id : List.of(session, UUID.randomUUID().toString())) {
            assertError(bia.post("/api/notes", body("\"studySessionId\":\"" + id + "\"")), 400,
                    "invalid_study_session");
        }

        assertThat(ana.get("/api/notes/" + note).body()).isEqualTo(saved);
        assertThat(noteCount()).isEqualTo(1);
    }

    @Test
    void aTopicOrASessionIsRequired() throws Exception {
        assertError(ana.post("/api/notes", "{\"type\":\"summary\",\"content\":\"x\"}"), 400,
                "topic_or_session_required");
        assertError(ana.post("/api/notes", body("\"topicSlug\":null,\"studySessionId\":null")), 400,
                "topic_or_session_required");
        assertError(ana.post("/api/notes", body("\"topicSlug\":\"no-such-topic\"")), 400, "invalid_topic");
        assertError(ana.post("/api/notes", body("\"topicSlug\":\"\\u0000\"")), 400, "invalid_topic");
        assertThat(noteCount()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "{", "{}", "{\"content\":\"x\"}", "{\"type\":\"summary\"}",
            "{\"type\":\"SUMMARY\",\"content\":\"x\"}", "{\"type\":\"other\",\"content\":\"x\"}",
            "{\"type\":1,\"content\":\"x\"}", "{\"type\":\"summary\",\"content\":\"\"}",
            "{\"type\":\"summary\",\"content\":\" \\n\\t\"}", "{\"type\":\"summary\",\"content\":\"a\\u0000\"}"})
    void invalidTypeOrContentIsRejected(String body) throws Exception {
        String note = create(ana, "\"topicSlug\":\"note-topic\"");
        String saved = ana.get("/api/notes/" + note).body();

        assertError(ana.post("/api/notes", body.replaceFirst("^\\{\"", "{\"topicSlug\":\"note-topic\",\"")), 400,
                "invalid_request");
        assertError(ana.put("/api/notes/" + note, body), 400, "invalid_request");

        assertThat(ana.get("/api/notes/" + note).body()).isEqualTo(saved);
        assertThat(noteCount()).isEqualTo(1);
    }

    @Test
    void contentHasAMaximumLength() throws Exception {
        String longest = "a".repeat(StudyNoteController.MAX_CONTENT_LENGTH);
        String request = "{\"topicSlug\":\"note-topic\",\"type\":\"summary\",\"content\":\"%s\"}";
        HttpResponse<String> created = ana.post("/api/notes", request.formatted(longest));

        assertThat(created.statusCode()).isEqualTo(201);
        assertError(ana.post("/api/notes", request.formatted(longest + "a")), 400, "content_too_long");
        assertError(ana.put("/api/notes/" + id(created), request.formatted(longest + "a")), 400, "content_too_long");
        assertThat(ana.get("/api/notes/" + id(created)).body()).isEqualTo(created.body());
    }

    @Test
    void malformedIdAndMissingSignInAreRejected() throws Exception {
        String note = create(ana, "\"topicSlug\":\"note-topic\"");
        ApiClient anonymous = new ApiClient(port);

        assertError(ana.get("/api/notes/not-a-uuid"), 400, "invalid_request");
        assertError(anonymous.get("/api/notes"), 401, "unauthenticated");
        assertError(anonymous.post("/api/notes", body("\"topicSlug\":\"note-topic\"")), 401, "unauthenticated");
        assertError(anonymous.delete("/api/notes/" + note), 401, "unauthenticated");
        assertThat(noteCount()).isEqualTo(1);
    }

    @Test
    void topicWithNotesOfAnyUserIsNotDeleted() throws Exception {
        String note = create(TestUsers.signIn(context, port), "\"topicSlug\":\"note-topic\"");

        HttpResponse<String> refused = ana.delete("/api/topics/note-topic");

        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body())
                .isEqualTo("{\"error\":\"in_use\",\"message\":\"Há Study Notes ligadas a este Topic.\"}");
        assertThat(noteCount()).isEqualTo(1);

        jdbc.update("delete from study_notes where id = ?::uuid", note);
        assertThat(ana.delete("/api/topics/note-topic").statusCode()).isEqualTo(204);
    }

    @Test
    void sessionWithNotesIsNotDeletedByTheDatabase() throws Exception {
        String session = startSession(ana, TOPIC);
        create(ana, "\"studySessionId\":\"" + session + "\"");

        assertThatThrownBy(() -> jdbc.update("delete from study_sessions where id = ?::uuid", session))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("study_notes_study_session_id_fkey");
        assertThat(noteCount()).isEqualTo(1);
    }

    @Test
    void deletingTheUserTakesSessionsAndNotesAlong() throws Exception {
        create(ana, "\"studySessionId\":\"" + startSession(ana, TOPIC) + "\"");

        assertThat(jdbc.update("delete from users where id = (select user_id from study_notes)")).isEqualTo(1);

        assertThat(noteCount()).isZero();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "topic_id = null, study_session_id = null | study_notes_topic_or_session_check",
            "type = 'summary'                         | study_notes_type_check",
            "content = E' \\n\\t'                     | study_notes_content_not_blank_check"})
    void databaseRejectsInvalidNotes(String assignment, String constraint) throws Exception {
        String note = create(ana, "\"topicSlug\":\"note-topic\"");

        assertThatThrownBy(() -> jdbc.update("update study_notes set " + assignment + " where id = ?::uuid", note))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining(constraint);
    }

    @Test
    void databaseRejectsANoteInSomeoneElsesSession() throws Exception {
        String biasSession = startSession(TestUsers.signIn(context, port), TOPIC);
        String note = create(ana, "\"topicSlug\":\"note-topic\"");

        assertThatThrownBy(() -> jdbc.update("update study_notes set study_session_id = ?::uuid where id = ?::uuid",
                biasSession, note))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("study_notes_study_session_id_fkey");
    }

    /** ADR-0003: a note is not Evidence. Records every write to any table, including ones created later. */
    @Test
    void notesWriteToNoOtherTable() throws Exception {
        String session = startSession(ana, TOPIC);
        // The session's last access time is updated on every request.
        List<String> tables = jdbc.queryForList("""
                select format('%I', tablename) from pg_tables
                where schemaname = 'public' and tablename not like 'spring_session%'""", String.class);
        jdbc.execute("create table note_write_log (table_name text not null)");
        jdbc.execute("""
                create function note_log_write() returns trigger language plpgsql as $$
                begin
                    insert into note_write_log values (tg_table_name);
                    return null;
                end $$""");
        try {
            for (String table : tables) {
                jdbc.execute("create trigger note_log_write after insert or update or delete or truncate on " + table
                        + " for each statement execute function note_log_write()");
            }
            String note = create(ana, "\"studySessionId\":\"" + session + "\"");
            ana.put("/api/notes/" + note, "{\"type\":\"explanation\",\"content\":\"In my own words\"}");
            ana.delete("/api/notes/" + note);

            assertThat(jdbc.queryForList("select table_name from note_write_log", String.class))
                    .containsExactly("study_notes", "study_notes", "study_notes");
        } finally {
            jdbc.execute("drop function note_log_write() cascade");
            jdbc.execute("drop table note_write_log");
        }
    }

    private String startSession(ApiClient client, String topic) throws Exception {
        return id(client.post("/api/sessions", "{\"topicSlug\":\"" + topic + "\"}"));
    }

    private static String create(ApiClient client, String links) throws Exception {
        HttpResponse<String> response = client.post("/api/notes", body(links));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return id(response);
    }

    private static String body(String links) {
        return "{" + links + ",\"type\":\"summary\",\"content\":\"A note\"}";
    }

    private static List<String> list(ApiClient client, String query) throws Exception {
        HttpResponse<String> response = client.get("/api/notes" + query);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JsonPath.read(response.body(), "$[*].id");
    }

    private static String id(HttpResponse<String> response) {
        return JsonPath.read(response.body(), "$.id");
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(JsonPath.<String>read(response.body(), "$.error")).isEqualTo(code);
    }

    private int noteCount() {
        return jdbc.queryForObject("select count(*) from study_notes", Integer.class);
    }
}
