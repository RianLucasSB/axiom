package com.axiom.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.axiom.TestcontainersConfiguration;

/** The first-access gate exposed by {@code /api/me}, over real HTTP and Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class OnboardingIntegrationTest {

    static final String PASSWORD = "correct-horse-battery";
    static final String REQUIRED = "\"onboardingRequired\":true";
    static final String NOT_REQUIRED = "\"onboardingRequired\":false";

    @LocalServerPort
    int port;

    @Autowired
    UserRepository users;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JdbcTemplate jdbc;

    String email;
    UUID user;
    ApiClient client;

    @BeforeEach
    void signIn() throws Exception {
        jdbc.update("delete from login_attempts");
        email = "ana-" + UUID.randomUUID() + "@onboarding.test";
        user = createUser(email);
        client = new ApiClient(port);
        assertThat(client.login(email, PASSWORD).body()).contains(REQUIRED);
    }

    /** The database is shared, and Evidence, which only goes away with its user, would hold on to the Skill. */
    @AfterEach
    void cleanUp() {
        jdbc.update("delete from users where email like '%@onboarding.test'");
        jdbc.update("delete from skills where slug like 'onboarding-%'");
        jdbc.update("delete from learning_tracks where slug like 'onboarding-%'");
    }

    @ParameterizedTest
    @ValueSource(strings = {"DIAGNOSTIC", "ASSESSMENT_RESULT", "SELF_EXPLANATION", "PRACTICAL_APPLICATION"})
    void isRequiredUntilTheFirstEvidenceOfAnyType(String type) throws Exception {
        assertThat(client.get("/api/me").body()).contains(REQUIRED);

        recordEvidence(user, type);

        assertThat(client.get("/api/me").body()).contains(NOT_REQUIRED);
        assertThat(new ApiClient(port).login(email, PASSWORD).body()).contains(NOT_REQUIRED);
    }

    @Test
    void evidenceOfAnotherUserDoesNotCount() throws Exception {
        recordEvidence(createUser("bia-" + UUID.randomUUID() + "@onboarding.test"), "DIAGNOSTIC");

        assertThat(client.get("/api/me").body()).contains(REQUIRED);
    }

    @Test
    void theUserCannotTurnItOff() throws Exception {
        String off = "{" + NOT_REQUIRED + "}";

        assertThat(client.put("/api/me", off).statusCode()).isEqualTo(405);
        assertThat(client.post("/api/me", off).statusCode()).isEqualTo(405);
        client.post("/api/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\","
                + NOT_REQUIRED + "}");

        assertThat(client.get("/api/me").body()).contains(REQUIRED);
    }

    private UUID createUser(String address) {
        return users.createWithPassword(address, "Test", "UTC", passwordEncoder.encode(PASSWORD)).id();
    }

    private void recordEvidence(UUID owner, String type) {
        String suffix = UUID.randomUUID().toString();
        long track = jdbc.queryForObject("""
                insert into learning_tracks (slug, title, kind, sort_order) values (?, 'Track', 'TECHNICAL', 1)
                returning id""", Long.class, "onboarding-" + suffix);
        long skill = jdbc.queryForObject("""
                insert into skills (learning_track_id, slug, title, sort_order) values (?, ?, 'Skill', 1)
                returning id""", Long.class, track, "onboarding-" + suffix);
        jdbc.update("""
                insert into evidence (user_id, skill_id, type, diagnostic_answer, summary)
                values (?, ?, ?, ?, 'Test')""",
                owner, skill, type, type.equals("DIAGNOSTIC") ? "NEVER_SEEN" : null);
    }
}
