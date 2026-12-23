package com.axiom.curriculum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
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

/** Content progress of a Topic through HTTP and a real Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class TopicProgressIntegrationTest {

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
    LearningTrack track;
    Skill skill;
    Module module;
    Topic topic;

    @BeforeEach
    void setUp() throws Exception {
        String slug = "progress-" + UUID.randomUUID();
        track = learningTracks.save(new LearningTrack(null, slug, "Track", TrackKind.TECHNICAL, 1));
        skill = skills.save(new Skill(null, track.id(), slug, "Skill", null, 1));
        module = modules.save(new Module(null, skill.id(), slug, "Module", 1));
        topic = topics.save(new Topic(null, module.id(), slug, "Topic", Difficulty.FOUNDATIONAL, 4, 1));
        ana = TestUsers.signIn(context, port);
    }

    /** Requests commit, so there is no rollback to rely on, and the database is shared with other test classes. */
    @AfterEach
    void cleanUp() {
        jdbc.update("delete from user_topic_progress where topic_id = ?", topic.id());
        topics.delete(topic);
        modules.delete(module);
        skills.delete(skill);
        learningTracks.delete(track);
    }

    @Test
    void startingAndCompletingSetTheTimestamps() throws Exception {
        Progress started = put(ana, "in_progress");
        assertThat(started.startedAt()).isNotNull();
        assertThat(started.completedAt()).isNull();

        Progress done = put(ana, "done");
        assertThat(done.startedAt()).isEqualTo(started.startedAt());
        assertThat(done.completedAt()).isAfter(started.startedAt());
    }

    @Test
    void completingDirectlySetsBothTimestamps() throws Exception {
        Progress done = put(ana, "done");

        assertThat(done.startedAt()).isNotNull();
        assertThat(done.completedAt()).isEqualTo(done.startedAt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"not_started", "in_progress", "done"})
    void repeatingAStatusKeepsTheTimestamps(String status) throws Exception {
        assertThat(put(ana, status)).isEqualTo(put(ana, status));
    }

    @Test
    void reopeningKeepsTheStartAndCompletingAgainSetsANewEnd() throws Exception {
        Progress firstTime = put(ana, "done");

        Progress reopened = put(ana, "in_progress");
        assertThat(reopened.startedAt()).isEqualTo(firstTime.startedAt());
        assertThat(reopened.completedAt()).isNull();

        assertThat(put(ana, "done").completedAt()).isAfter(firstTime.completedAt());
    }

    @Test
    void goingBackToNotStartedClearsTheTimestamps() throws Exception {
        Progress firstTime = put(ana, "done");

        assertThat(put(ana, "not_started")).isEqualTo(new Progress("not_started", null, null));
        assertThat(put(ana, "in_progress").startedAt()).isAfter(firstTime.startedAt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"status\":\"mastered\"}", "{\"status\":\"DONE\"}", "{\"status\":2}", "{\"status\":null}",
            "{}", "null", "", "{"})
    void invalidBodyIsRejectedAndWritesNothing(String body) throws Exception {
        HttpResponse<String> response = ana.put(path(), body);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo("{\"error\":\"invalid_request\"}");
        assertThat(savedStatuses()).isEmpty();
    }

    @Test
    void unknownTopicIsNotFound() throws Exception {
        HttpResponse<String> response = ana.put("/api/topics/no-such-topic/progress", "{\"status\":\"done\"}");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).isEqualTo("{\"error\":\"not_found\"}");
    }

    @Test
    void eachUserHasTheirOwnProgress() throws Exception {
        ApiClient bia = TestUsers.signIn(context, port);
        Progress anas = put(ana, "done");

        // Bia starts from scratch: nothing of Ana's row shows up or changes.
        Progress bias = put(bia, "in_progress");
        assertThat(bias.startedAt()).isAfter(anas.startedAt());
        put(bia, "not_started");

        assertThat(put(ana, "done")).isEqualTo(anas);
        assertThat(savedStatuses()).containsExactlyInAnyOrder("DONE", "NOT_STARTED");
    }

    @Test
    void withoutASessionNothingIsWritten() throws Exception {
        assertThat(new ApiClient(port).put(path(), "{\"status\":\"done\"}").statusCode()).isEqualTo(401);
        assertThat(savedStatuses()).isEmpty();
    }

    /**
     * ADR-0003: progress never touches Mastery or Evidence. Instead of naming those tables, records every write to any
     * table, so tables created later are covered without changing this test. Statement triggers also fire when a
     * statement matches no row, so a write to a still empty table is caught too.
     */
    @Test
    void changingProgressWritesToNoOtherTable() throws Exception {
        // The session's last access time is updated on every request.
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
            for (String status : List.of("in_progress", "done", "done", "in_progress", "not_started", "done")) {
                put(ana, status);
            }
            assertThat(jdbc.queryForList("select distinct table_name from write_log", String.class))
                    .containsExactly("user_topic_progress");
        } finally {
            jdbc.execute("drop function log_write() cascade");
            jdbc.execute("drop table write_log");
        }
    }

    @ParameterizedTest
    @CsvSource({
            "MASTERED,    now(), null,  user_topic_progress_status_check",
            "NOT_STARTED, now(), null,  user_topic_progress_started_at_check",
            "IN_PROGRESS, null,  null,  user_topic_progress_started_at_check",
            "DONE,        now(), null,  user_topic_progress_completed_at_check",
            "IN_PROGRESS, now(), now(), user_topic_progress_completed_at_check"})
    void databaseRejectsTimestampsThatDoNotMatchTheStatus(String status, String startedAt, String completedAt,
            String constraint) {
        assertThatThrownBy(() -> jdbc.update("""
                insert into user_topic_progress (user_id, topic_id, status, started_at, completed_at)
                select id, ?, ?, %s, %s from users limit 1""".formatted(startedAt, completedAt), topic.id(), status))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining(constraint);
    }

    private String path() {
        return "/api/topics/" + topic.slug() + "/progress";
    }

    private List<String> savedStatuses() {
        return jdbc.queryForList("select status from user_topic_progress where topic_id = ?", String.class, topic.id());
    }

    private Progress put(ApiClient client, String status) throws Exception {
        HttpResponse<String> response = client.put(path(), "{\"status\":\"" + status + "\"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        Progress progress = new Progress(JsonPath.read(response.body(), "$.status"),
                instant(response, "$.startedAt"), instant(response, "$.completedAt"));
        assertThat(progress.status()).isEqualTo(status);
        return progress;
    }

    private static Instant instant(HttpResponse<String> response, String path) {
        String value = JsonPath.read(response.body(), path);
        return value == null ? null : Instant.parse(value);
    }

    record Progress(String status, Instant startedAt, Instant completedAt) {
    }
}
