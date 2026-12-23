package com.axiom.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.axiom.TestcontainersConfiguration;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class GoogleLoginIntegrationTest {

    static final String APP = "http://localhost:3000";
    static final String PASSWORD = "correct-horse-battery";
    static final FakeGoogle GOOGLE = new FakeGoogle();

    @DynamicPropertySource
    static void google(DynamicPropertyRegistry registry) {
        registry.add("axiom.auth.google.client-id", () -> FakeGoogle.CLIENT_ID);
        registry.add("axiom.auth.google.client-secret", () -> "test-secret");
        registry.add("axiom.auth.google.issuer-uri", GOOGLE::url);
        registry.add("axiom.auth.google.authorization-uri", () -> GOOGLE.url() + "/authorize");
        registry.add("axiom.auth.google.token-uri", () -> GOOGLE.url() + "/token");
        registry.add("axiom.auth.google.jwk-set-uri", () -> GOOGLE.url() + "/jwks");
    }

    @LocalServerPort
    int port;

    @Autowired
    UserRepository users;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JdbcTemplate jdbc;

    ApiClient client;
    String email;
    String subject;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from login_attempts");
        client = new ApiClient(port);
        email = "ana-" + UUID.randomUUID() + "@example.com";
        subject = UUID.randomUUID().toString();
    }

    @Test
    void authorizationRequestUsesPkceStateNonceAndMinimalScopes() throws Exception {
        Map<String, String> params = startLogin();

        assertThat(params).containsKeys("state", "nonce", "code_challenge")
                .containsEntry("response_type", "code")
                .containsEntry("code_challenge_method", "S256")
                .containsEntry("scope", "openid email profile")
                .containsEntry("redirect_uri", APP + "/api/login/oauth2/code/google");
    }

    @Test
    void firstLoginCreatesUserAndNextLoginReusesIt() throws Exception {
        assertThat(loginWithGoogle(true)).isEqualTo(APP + "/");
        assertThat(client.get("/api/me").body())
                .contains("\"email\":\"" + email + "\"", "\"name\":\"Ana Google\"", "\"authMethods\":[\"google\"]");
        UUID id = users.findByEmail(email).orElseThrow().id();

        // The account is identified by the Google subject, not by the e-mail.
        client = new ApiClient(port);
        email = "novo-" + email;
        assertThat(loginWithGoogle(true)).isEqualTo(APP + "/");
        assertThat(client.get("/api/me").body()).contains(id.toString());
    }

    @Test
    void googleTokensAreNotStored() throws Exception {
        loginWithGoogle(true);

        String userId = users.findByEmail(email).orElseThrow().id().toString();
        var attributes = jdbc.queryForList("""
                select a.attribute_bytes from spring_session_attributes a
                join spring_session s on s.primary_id = a.session_primary_id where s.principal_name = ?""",
                byte[].class, userId);
        assertThat(attributes).isNotEmpty().allSatisfy(bytes ->
                assertThat(new String(bytes, StandardCharsets.ISO_8859_1))
                        .doesNotContain(FakeGoogle.ACCESS_TOKEN, "OidcIdToken", "eyJ"));
    }

    @Test
    void unverifiedEmailIsRejected() throws Exception {
        assertThat(loginWithGoogle(false)).isEqualTo(APP + "/login?error=google_email_unverified");

        assertThat(client.get("/api/me").statusCode()).isEqualTo(401);
        assertThat(users.findByEmail(email)).isEmpty();
    }

    @Test
    void existingPasswordAccountIsLinkedOnlyAfterConfirmingThePassword() throws Exception {
        User user = users.createWithPassword(email, "Ana", "UTC", passwordEncoder.encode(PASSWORD));

        assertThat(loginWithGoogle(true)).isEqualTo(APP + "/login?link=google");
        assertThat(client.get("/api/me").statusCode()).isEqualTo(401);

        assertThat(link("wrong-horse-battery").statusCode()).isEqualTo(401);
        assertThat(users.findAuthMethods(user.id())).containsExactly("password");

        assertThat(link(PASSWORD).statusCode()).isEqualTo(200);
        assertThat(client.get("/api/me").body())
                .contains(user.id().toString(), "\"authMethods\":[\"google\",\"password\"]");

        client = new ApiClient(port);
        assertThat(loginWithGoogle(true)).isEqualTo(APP + "/");
    }

    @Test
    void linkWithoutPendingGoogleLoginIsRejected() throws Exception {
        users.createWithPassword(email, "Ana", "UTC", passwordEncoder.encode(PASSWORD));
        assertThat(link(PASSWORD).statusCode()).isEqualTo(409);
    }

    @Test
    void anotherGoogleSubjectCannotTakeAGoogleOnlyAccount() throws Exception {
        loginWithGoogle(true);
        client = new ApiClient(port);
        subject = UUID.randomUUID().toString();

        assertThat(loginWithGoogle(true)).isEqualTo(APP + "/login?error=google_conflict");
        assertThat(client.get("/api/me").statusCode()).isEqualTo(401);
    }

    @Test
    void wrongStateOrNonceIsRejected() throws Exception {
        Map<String, String> params = startLogin();
        GOOGLE.willLogIn(new FakeGoogle.Login(subject, email, true, params.get("nonce"),
                params.get("code_challenge")));
        assertThat(callback("forged-state")).isEqualTo(APP + "/login?error=google");

        params = startLogin();
        GOOGLE.willLogIn(new FakeGoogle.Login(subject, email, true, "forged-nonce", params.get("code_challenge")));
        assertThat(callback(params.get("state"))).isEqualTo(APP + "/login?error=google");
        assertThat(users.findByEmail(email)).isEmpty();
    }

    private String loginWithGoogle(boolean emailVerified) throws Exception {
        Map<String, String> params = startLogin();
        GOOGLE.willLogIn(new FakeGoogle.Login(subject, email, emailVerified, params.get("nonce"),
                params.get("code_challenge")));
        return callback(params.get("state"));
    }

    private Map<String, String> startLogin() throws Exception {
        HttpResponse<String> response = client.get("/api/oauth2/authorization/google");
        assertThat(response.statusCode()).isEqualTo(302);
        return FakeGoogle.parse(
                URI.create(response.headers().firstValue("Location").orElseThrow()).getRawQuery());
    }

    private String callback(String state) throws Exception {
        HttpResponse<String> response = client.get("/api/login/oauth2/code/google?code=abc&state="
                + java.net.URLEncoder.encode(state, StandardCharsets.UTF_8));
        assertThat(response.statusCode()).isEqualTo(302);
        return response.headers().firstValue("Location").orElseThrow();
    }

    private HttpResponse<String> link(String password) throws Exception {
        return client.post("/api/auth/google/link", "{\"password\":\"" + password + "\"}");
    }
}
