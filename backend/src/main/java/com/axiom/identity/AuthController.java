package com.axiom.identity;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Login by both methods and the current user. Logout is handled by {@link SecurityConfig}. */
@RestController
@RequestMapping("/api")
class AuthController {

    private static final int MAX_EMAIL_LENGTH = 254;
    private static final int MAX_PASSWORD_LENGTH = 1024;

    private final UserRepository users;
    private final PasswordLogin passwordLogin;
    private final SessionLogin sessionLogin;
    private final Onboarding onboarding;
    private final AuthProperties properties;
    private final JsonMapper json;

    AuthController(UserRepository users, PasswordLogin passwordLogin, SessionLogin sessionLogin,
            Onboarding onboarding, AuthProperties properties, JsonMapper json) {
        this.users = users;
        this.passwordLogin = passwordLogin;
        this.sessionLogin = sessionLogin;
        this.onboarding = onboarding;
        this.properties = properties;
        this.json = json;
    }

    @GetMapping("/me")
    ResponseEntity<Object> me(@AuthenticationPrincipal AuthenticatedUser principal) {
        return users.findById(principal.id())
                .map(user -> ResponseEntity.ok((Object) toResponse(user)))
                // The user was deleted while the session was still alive.
                .orElseGet(() -> error(HttpStatus.UNAUTHORIZED, "unauthenticated"));
    }

    @GetMapping("/auth/methods")
    Map<String, Boolean> methods() {
        return Map.of("password", true, "google", properties.google().enabled());
    }

    @PostMapping(path = "/auth/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Object> login(HttpServletRequest request, HttpServletResponse response) throws IOException {
        LoginRequest body = readCredentials(request, LoginRequest.class);
        if (isInvalid(body.email(), MAX_EMAIL_LENGTH) || isInvalid(body.password(), MAX_PASSWORD_LENGTH)) {
            return error(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        Optional<User> user = passwordLogin.authenticate(body.email().strip(), body.password(),
                request.getRemoteAddr());
        if (user.isEmpty()) {
            return error(HttpStatus.UNAUTHORIZED, "invalid_credentials");
        }
        PendingGoogleLink.clear(request);
        sessionLogin.login(user.get(), request, response);
        return ResponseEntity.ok(toResponse(user.get()));
    }

    /** Confirms, with the account's password, the link started by a Google login with the same e-mail. */
    @PostMapping(path = "/auth/google/link", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Object> linkGoogle(HttpServletRequest request, HttpServletResponse response) throws IOException {
        LinkRequest body = readCredentials(request, LinkRequest.class);
        if (isInvalid(body.password(), MAX_PASSWORD_LENGTH)) {
            return error(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        Optional<PendingGoogleLink> pending = PendingGoogleLink.find(request);
        if (pending.isEmpty()) {
            return error(HttpStatus.CONFLICT, "no_pending_link");
        }
        Optional<User> user = passwordLogin.authenticate(pending.get().email(), body.password(),
                request.getRemoteAddr());
        if (user.isEmpty()) {
            return error(HttpStatus.UNAUTHORIZED, "invalid_credentials");
        }
        PendingGoogleLink.clear(request);
        try {
            users.addGoogleIdentity(user.get().id(), pending.get().subject());
        } catch (DuplicateKeyException e) {
            // This user already has another Google account linked.
            return error(HttpStatus.CONFLICT, "google_conflict");
        }
        sessionLogin.login(user.get(), request, response);
        return ResponseEntity.ok(toResponse(user.get()));
    }

    @ExceptionHandler
    ResponseEntity<Object> tooManyAttempts(LoginThrottle.TooManyAttemptsException e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(e.retryAfterSeconds()))
                .body(Map.of("error", "too_many_attempts"));
    }

    @ExceptionHandler(UnreadableCredentialsException.class)
    ResponseEntity<Object> unreadableBody() {
        return error(HttpStatus.BAD_REQUEST, "invalid_request");
    }

    /**
     * Used instead of {@code @RequestBody}, which logs the parser message at DEBUG when the JSON is malformed, and that
     * message may quote part of the password.
     */
    private <T> T readCredentials(HttpServletRequest request, Class<T> type) throws IOException {
        try {
            T body = json.readValue(request.getInputStream(), type);
            if (body != null) {
                return body;
            }
        } catch (JacksonException e) {
            // The cause is dropped on purpose: see above.
        }
        throw new UnreadableCredentialsException();
    }

    /** The user must already be the one of the session: {@link Onboarding} reads the current user. */
    private MeResponse toResponse(User user) {
        return new MeResponse(user.id(), user.email(), user.name(), users.findAuthMethods(user.id()),
                user.timezone(), user.createdAt(), users.findPreference(user.id()),
                onboarding.isRequired());
    }

    private static boolean isInvalid(String value, int maxLength) {
        return value == null || value.isBlank() || value.length() > maxLength;
    }

    private static ResponseEntity<Object> error(HttpStatus status, String code) {
        return ResponseEntity.status(status).body(Map.of("error", code));
    }

    record MeResponse(UUID id, String email, String name, List<String> authMethods, String timezone,
            Instant createdAt, UserPreference preferences, boolean onboardingRequired) {
    }

    private static class UnreadableCredentialsException extends RuntimeException {
    }

    // The password stays out of toString(), so logging one of these by accident does not leak it.

    record LoginRequest(String email, String password) {

        @Override
        public String toString() {
            return "LoginRequest[email=" + email + ", password=***]";
        }
    }

    record LinkRequest(String password) {

        @Override
        public String toString() {
            return "LinkRequest[password=***]";
        }
    }
}
