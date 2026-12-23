package com.axiom.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.axiom.TestcontainersConfiguration;

/** Local login over real HTTP and Postgres. Logs at DEBUG to prove credentials stay out of them even then. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "logging.level.org.springframework.web=DEBUG",
        "logging.level.org.springframework.security=DEBUG",
        "logging.level.org.springframework.session=DEBUG"})
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class PasswordLoginIntegrationTest {

    static final String PASSWORD = "correct-horse-battery";
    static final String WRONG_PASSWORD = "wrong-horse-battery";

    @LocalServerPort
    int port;

    @Autowired
    UserRepository users;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    LoginThrottle throttle;

    @Autowired
    JdbcTemplate jdbc;

    UserAdminCommand admin;
    ApiClient client;
    String email;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from login_attempts");
        admin = new UserAdminCommand(users, passwordEncoder, throttle);
        client = new ApiClient(port);
        email = "ana-" + UUID.randomUUID() + "@example.com";
        admin.createUser(email, "Ana", "America/Sao_Paulo", PASSWORD);
    }

    @Test
    void meWithoutSessionIs401() throws Exception {
        HttpResponse<String> response = client.get("/api/me");

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).isEqualTo("{\"error\":\"unauthenticated\"}");
    }

    @Test
    void loginThenMeThenLogout() throws Exception {
        assertThat(client.login(email, PASSWORD).statusCode()).isEqualTo(200);

        HttpResponse<String> me = client.get("/api/me");
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(me.body()).contains("\"email\":\"" + email + "\"", "\"name\":\"Ana\"",
                "\"timezone\":\"America/Sao_Paulo\"", "\"authMethods\":[\"password\"]");
        assertThat(me.body().toLowerCase()).doesNotContain("hash", "argon2");

        String session = client.cookie(ApiClient.SESSION_COOKIE).orElseThrow();
        assertThat(client.post("/api/auth/logout", "").statusCode()).isEqualTo(204);
        assertThat(client.get("/api/me").statusCode()).isEqualTo(401);

        // The session is gone on the server too, not only from the browser.
        client.setSessionCookie(session);
        assertThat(client.get("/api/me").statusCode()).isEqualTo(401);
    }

    @Test
    void emailIsCaseInsensitive() throws Exception {
        assertThat(client.login(email.toUpperCase(), PASSWORD).statusCode()).isEqualTo(200);
        assertThatThrownBy(() -> users.createWithPassword(email.toUpperCase(), "Outra", "UTC", "hash"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void wrongPasswordAndUnknownEmailGetTheSameAnswer() throws Exception {
        HttpResponse<String> wrongPassword = client.login(email, WRONG_PASSWORD);
        HttpResponse<String> unknownEmail = client.login("ninguem@example.com", PASSWORD);

        assertThat(wrongPassword.statusCode()).isEqualTo(401);
        assertThat(wrongPassword.body()).isEqualTo("{\"error\":\"invalid_credentials\"}");
        assertThat(unknownEmail.statusCode()).isEqualTo(wrongPassword.statusCode());
        assertThat(unknownEmail.body()).isEqualTo(wrongPassword.body());
        assertThat(client.get("/api/me").statusCode()).isEqualTo(401);
    }

    @Test
    void postWithoutCsrfTokenIsRejected() throws Exception {
        HttpResponse<String> response = client.postWithoutCsrf("/api/auth/login",
                "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}");

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(client.get("/api/me").statusCode()).isEqualTo(401);
    }

    @Test
    void sessionCookieIsHttpOnlyAndLaxAndIsRenewedOnLogin() throws Exception {
        HttpResponse<String> first = client.login(email, PASSWORD);
        String firstSession = client.cookie(ApiClient.SESSION_COOKIE).orElseThrow();
        client.login(email, PASSWORD);

        assertThat(first.headers().allValues("Set-Cookie"))
                .filteredOn(cookie -> cookie.startsWith(ApiClient.SESSION_COOKIE + "="))
                .singleElement().asString().contains("HttpOnly", "SameSite=Lax");
        assertThat(client.cookie(ApiClient.SESSION_COOKIE).orElseThrow()).isNotEqualTo(firstSession);
    }

    @Test
    void accountIsBlockedAfterTooManyAttemptsEvenWithTheRightPassword() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(client.login(email, WRONG_PASSWORD).statusCode()).isEqualTo(401);
        }

        HttpResponse<String> blocked = client.login(email, PASSWORD);
        assertThat(blocked.statusCode()).isEqualTo(429);
        assertThat(blocked.headers().firstValueAsLong("Retry-After").orElseThrow()).isBetween(1L, 900L);

        jdbc.update("update login_attempts set window_start = now() - interval '16 minutes'");
        assertThat(client.login(email, PASSWORD).statusCode()).isEqualTo(200);
    }

    @Test
    void ipIsBlockedAcrossAccountsButSuccessDoesNotCount() throws Exception {
        assertThat(client.login(email, PASSWORD).statusCode()).isEqualTo(200);
        for (int i = 0; i < 20; i++) {
            assertThat(client.login("conta" + i + "@example.com", WRONG_PASSWORD).statusCode()).isEqualTo(401);
        }
        assertThat(client.login(email, PASSWORD).statusCode()).isEqualTo(429);
    }

    @Test
    void resetPasswordRevokesSessions() throws Exception {
        client.login(email, PASSWORD);

        admin.resetPassword(email, "brand-new-password");

        assertThat(client.get("/api/me").statusCode()).isEqualTo(401);
        assertThat(client.login(email, PASSWORD).statusCode()).isEqualTo(401);
        assertThat(client.login(email, "brand-new-password").statusCode()).isEqualTo(200);
    }

    @Test
    void sessionExpiresAfterAbsoluteTimeoutEvenIfInUse() throws Exception {
        client.login(email, PASSWORD);
        String userId = users.findByEmail(email).orElseThrow().id().toString();

        jdbc.update("update spring_session set creation_time = creation_time - ? where principal_name = ?",
                31L * 24 * 60 * 60 * 1000, userId);

        assertThat(client.get("/api/me").statusCode()).isEqualTo(401);
    }

    @Test
    void passwordIsStoredAsArgon2id() {
        String hash = users.findPasswordHash(users.findByEmail(email).orElseThrow().id()).orElseThrow();
        assertThat(hash).startsWith("$argon2id$").doesNotContain(PASSWORD);
    }

    @Test
    void invalidBodiesAre400() throws Exception {
        assertThat(client.post("/api/auth/login", "{}").statusCode()).isEqualTo(400);
        assertThat(client.post("/api/auth/login", "{\"email\":").statusCode()).isEqualTo(400);
    }

    @Test
    void googleLoginIsOffWithoutCredentials() throws Exception {
        assertThat(client.get("/api/auth/methods").body()).contains("\"google\":false");
        assertThat(client.get("/api/oauth2/authorization/google").statusCode()).isEqualTo(401);
    }

    @Test
    void credentialsNeverAppearInLogs(CapturedOutput output) throws Exception {
        client.login(email, WRONG_PASSWORD);
        client.login(email, PASSWORD);
        client.post("/api/auth/google/link", "{\"password\":\"" + PASSWORD + "\"}");
        client.post("/api/auth/login", "{\"email\":\"" + email + "\",\"password\":" + PASSWORD + "}");
        String session = client.cookie(ApiClient.SESSION_COOKIE).orElseThrow();
        client.post("/api/auth/logout", "");

        // Proves that the requests were in fact being logged at DEBUG.
        assertThat(output).contains("POST \"/api/auth/login\"");
        assertThat(output).doesNotContain(PASSWORD).doesNotContain(WRONG_PASSWORD)
                .doesNotContain("correct").doesNotContain("argon2id").doesNotContain(session);
    }
}
