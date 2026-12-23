package com.axiom.identity;

import java.io.IOException;
import java.time.Instant;
import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

/**
 * Turns a validated Google ID token into an Axiom session. The Google authentication itself is never stored: this
 * handler either logs in our own {@link User} or leaves the request anonymous.
 */
@Component
class GoogleLoginSuccessHandler implements AuthenticationSuccessHandler {

    /** Google does not inform a timezone. */
    private static final String DEFAULT_TIMEZONE = "UTC";

    private static final Logger log = LoggerFactory.getLogger(GoogleLoginSuccessHandler.class);

    private final UserRepository users;
    private final SessionLogin sessionLogin;
    private final String publicUrl;

    GoogleLoginSuccessHandler(UserRepository users, SessionLogin sessionLogin, AuthProperties properties) {
        this.users = users;
        this.sessionLogin = sessionLogin;
        this.publicUrl = properties.publicUrl();
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) throws IOException {
        SecurityContextHolder.clearContext();
        PendingGoogleLink.clear(request);
        response.sendRedirect(publicUrl + resolve((OidcUser) authentication.getPrincipal(), request, response));
    }

    private String resolve(OidcUser google, HttpServletRequest request, HttpServletResponse response) {
        String email = google.getEmail();
        if (email == null || !Boolean.TRUE.equals(google.getEmailVerified())) {
            return "/login?error=google_email_unverified";
        }

        Optional<User> known = users.findByGoogleSubject(google.getSubject());
        if (known.isEmpty()) {
            Optional<User> sameEmail = users.findByEmail(email);
            if (sameEmail.isPresent()) {
                if (users.findPasswordHash(sameEmail.get().id()).isEmpty()) {
                    // The account belongs to another Google subject: there is no password to confirm.
                    return "/login?error=google_conflict";
                }
                new PendingGoogleLink(email, google.getSubject(), Instant.now()).save(request);
                return "/login?link=google";
            }
            try {
                String name = google.getFullName() == null ? email : google.getFullName();
                known = Optional.of(
                        users.createWithGoogle(email, name, DEFAULT_TIMEZONE, google.getSubject()));
            } catch (DuplicateKeyException e) {
                log.info("Concurrent first Google login; asking the user to try again");
                return "/login?error=google";
            }
        }
        sessionLogin.login(known.get(), request, response);
        return "/";
    }
}
