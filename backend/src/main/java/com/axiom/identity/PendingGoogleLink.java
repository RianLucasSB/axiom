package com.axiom.identity;

import java.io.Serializable;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * A Google login whose verified e-mail already belongs to an account with a password. Kept in the (still anonymous)
 * session until the user confirms that password; the accounts are never linked by e-mail alone (ADR-0004).
 */
record PendingGoogleLink(String email, String subject, Instant createdAt) implements Serializable {

    private static final String ATTRIBUTE = PendingGoogleLink.class.getName();
    private static final Duration VALIDITY = Duration.ofMinutes(10);

    void save(HttpServletRequest request) {
        request.getSession().setAttribute(ATTRIBUTE, this);
    }

    static Optional<PendingGoogleLink> find(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null || !(session.getAttribute(ATTRIBUTE) instanceof PendingGoogleLink link)) {
            return Optional.empty();
        }
        if (link.createdAt().plus(VALIDITY).isBefore(Instant.now())) {
            clear(request);
            return Optional.empty();
        }
        return Optional.of(link);
    }

    static void clear(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(ATTRIBUTE);
        }
    }
}
