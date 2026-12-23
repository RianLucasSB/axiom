package com.axiom.goals;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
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

/** Goals and Career Tracks through real login, HTTP and Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class GoalApiIntegrationTest {

    private static final String FULL = """
            {"title":"Vaga de FDE","description":"Em empresa de IA","priority":"HIGH","targetDate":"2027-06-30",
             "careerTrackId":"fde-ai-engineer"}""";
    private static final String MINIMAL = """
            {"title":"Vaga internacional","priority":"LOW","careerTrackId":"software-engineer"}""";

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    ApiClient ana;

    @BeforeEach
    void setUp() throws Exception {
        ana = TestUsers.signIn(context, port);
    }

    @Test
    void migrationSeedsTheTwoCareerTracks() throws Exception {
        assertThat(ana.get("/api/career-tracks").body()).isEqualTo("""
                [{"id":"fde-ai-engineer","name":"FDE/AI Engineer"},\
                {"id":"software-engineer","name":"Software Engineer"}]""");
    }

    @Test
    void createsAndReadsAGoal() throws Exception {
        String id = createdId(ana.post("/api/goals", FULL));

        HttpResponse<String> read = ana.get("/api/goals/" + id);
        assertThat(read.statusCode()).isEqualTo(200);
        assertThat(read.body()).isEqualTo("""
                {"id":"%s","title":"Vaga de FDE","description":"Em empresa de IA","priority":"HIGH",\
                "targetDate":"2027-06-30","careerTrackId":"fde-ai-engineer"}""".formatted(id));
    }

    @Test
    void descriptionAndTargetDateAreOptional() throws Exception {
        HttpResponse<String> created = ana.post("/api/goals", MINIMAL);

        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(created.body()).contains("\"description\":null", "\"targetDate\":null");
    }

    @Test
    void listsByPriorityThenTargetDate() throws Exception {
        assertThat(ana.get("/api/goals").body()).isEqualTo("[]");
        create("Baixa", "LOW", "\"2026-01-01\"");
        create("Média", "MEDIUM", "\"2026-01-01\"");
        create("Alta sem data", "HIGH", "null");
        create("Alta depois", "HIGH", "\"2028-01-01\"");
        create("Alta antes", "HIGH", "\"2027-01-01\"");

        List<String> titles = JsonPath.read(ana.get("/api/goals").body(), "$[*].title");
        assertThat(titles).containsExactly("Alta antes", "Alta depois", "Alta sem data", "Média", "Baixa");
    }

    @Test
    void updateReplacesTheWholeGoal() throws Exception {
        String id = createdId(ana.post("/api/goals", FULL));

        HttpResponse<String> updated = ana.put("/api/goals/" + id, MINIMAL);

        assertThat(updated.statusCode()).isEqualTo(200);
        assertThat(updated.body()).isEqualTo("""
                {"id":"%s","title":"Vaga internacional","description":null,"priority":"LOW","targetDate":null,\
                "careerTrackId":"software-engineer"}""".formatted(id));
        assertThat(ana.get("/api/goals/" + id).body()).isEqualTo(updated.body());
    }

    @Test
    void deletesAGoal() throws Exception {
        String id = createdId(ana.post("/api/goals", FULL));

        assertThat(ana.delete("/api/goals/" + id).statusCode()).isEqualTo(204);

        assertError(ana.get("/api/goals/" + id), 404, "not_found");
        assertError(ana.put("/api/goals/" + id, FULL), 404, "not_found");
        assertError(ana.delete("/api/goals/" + id), 404, "not_found");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"title\":\"X\",\"priority\":\"HIGH\"}",
            "{\"title\":\"X\",\"priority\":\"HIGH\",\"careerTrackId\":null}",
            "{\"title\":\"X\",\"priority\":\"HIGH\",\"careerTrackId\":\"data-scientist\"}",
            "{\"title\":\"X\",\"priority\":\"HIGH\",\"careerTrackId\":\"\\u0000\"}"})
    void requiresAValidCareerTrack(String body) throws Exception {
        String id = createdId(ana.post("/api/goals", FULL));

        assertError(ana.post("/api/goals", body), 400, "invalid_career_track");
        assertError(ana.put("/api/goals/" + id, body), 400, "invalid_career_track");
        assertThat(ana.get("/api/goals").body()).contains("Vaga de FDE").doesNotContain("\"X\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"priority\":\"HIGH\",\"careerTrackId\":\"fde-ai-engineer\"}",
            "{\"title\":\"  \",\"priority\":\"HIGH\",\"careerTrackId\":\"fde-ai-engineer\"}",
            "{\"title\":\"a\\u0000b\",\"priority\":\"HIGH\",\"careerTrackId\":\"fde-ai-engineer\"}",
            "{\"title\":\"X\",\"careerTrackId\":\"fde-ai-engineer\"}",
            "{\"title\":\"X\",\"priority\":\"URGENT\",\"careerTrackId\":\"fde-ai-engineer\"}",
            "{\"title\":\"X\",\"priority\":\"HIGH\",\"targetDate\":\"2027-02-30\",\"careerTrackId\":\"fde-ai-engineer\"}",
            "{\"title\":\"X\",\"priority\":\"HIGH\",\"targetDate\":\"+99999999-01-01\",\"careerTrackId\":\"fde-ai-engineer\"}",
            "null",
            "{"})
    void rejectsInvalidValues(String body) throws Exception {
        assertError(ana.post("/api/goals", body), 400, "invalid_request");
        assertThat(ana.get("/api/goals").body()).isEqualTo("[]");
    }

    @Test
    void limitsTextLength() throws Exception {
        String body = "{\"title\":\"%s\",\"description\":\"%s\",\"priority\":\"LOW\",\"careerTrackId\":\"software-engineer\"}";

        assertThat(ana.post("/api/goals", body.formatted("t".repeat(200), "d".repeat(2000))).statusCode())
                .isEqualTo(201);
        assertError(ana.post("/api/goals", body.formatted("t".repeat(201), "d")), 400, "invalid_request");
        assertError(ana.post("/api/goals", body.formatted("t", "d".repeat(2001))), 400, "invalid_request");
    }

    @Test
    void rejectsAnIdThatIsNotAUuid() throws Exception {
        assertError(ana.get("/api/goals/abc"), 400, "invalid_request");
    }

    @Test
    void anotherUserCannotReadOrChange() throws Exception {
        ApiClient bia = TestUsers.signIn(context, port);
        String biasGoal = createdId(bia.post("/api/goals", FULL));

        assertThat(ana.get("/api/goals").body()).isEqualTo("[]");
        assertError(ana.get("/api/goals/" + biasGoal), 404, "not_found");
        assertError(ana.put("/api/goals/" + biasGoal, MINIMAL), 404, "not_found");
        assertError(ana.delete("/api/goals/" + biasGoal), 404, "not_found");
        assertThat(ana.get("/api/goals/" + biasGoal).body())
                .isEqualTo(ana.get("/api/goals/" + UUID.randomUUID()).body());

        assertThat(bia.get("/api/goals/" + biasGoal).body()).contains("Vaga de FDE");
    }

    @Test
    void requiresASession() throws Exception {
        ApiClient anonymous = new ApiClient(port);

        assertError(anonymous.get("/api/goals"), 401, "unauthenticated");
        assertError(anonymous.post("/api/goals", FULL), 401, "unauthenticated");
        assertError(anonymous.get("/api/career-tracks"), 401, "unauthenticated");
    }

    @Test
    void databaseRefusesAnUnknownCareerTrackOrPriority() {
        String insert = """
                insert into goals (user_id, title, priority, career_track_id)
                select id, 'X', ?, ? from users limit 1""";

        assertThatThrownBy(() -> jdbc.update(insert, "HIGH", "data-scientist"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("goals_career_track_id_fkey");
        assertThatThrownBy(() -> jdbc.update(insert, "URGENT", "fde-ai-engineer"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("goals_priority_check");
    }

    private void create(String title, String priority, String targetDate) throws Exception {
        createdId(ana.post("/api/goals", """
                {"title":"%s","priority":"%s","targetDate":%s,"careerTrackId":"fde-ai-engineer"}"""
                .formatted(title, priority, targetDate)));
    }

    private static String createdId(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(201);
        return JsonPath.read(response.body(), "$.id");
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.body()).isEqualTo("{\"error\":\"" + code + "\"}");
    }
}
