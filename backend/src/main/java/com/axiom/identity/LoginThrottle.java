package com.axiom.identity;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Locale;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Limits login attempts per account and per IP in a fixed window. The attempt is counted before the password is
 * checked, so parallel requests cannot get past the limit. Accounts are keyed by the submitted e-mail, whether or not
 * it exists, so being blocked reveals nothing.
 */
@Component
class LoginThrottle {

    private final JdbcClient jdbc;
    private final AuthProperties.Throttle limits;

    LoginThrottle(JdbcClient jdbc, AuthProperties properties) {
        this.jdbc = jdbc;
        this.limits = properties.throttle();
    }

    void registerAttempt(String email, String ip) {
        jdbc.sql("delete from login_attempts where window_start <= now() - make_interval(secs => :secs)")
                .param("secs", limits.window().toSeconds()).update();
        count(ipKey(ip), limits.maxAttemptsPerIp());
        count(accountKey(email), limits.maxAttemptsPerAccount());
    }

    /** A correct password clears the account counter and gives the attempt back to the IP. */
    void registerSuccess(String email, String ip) {
        clearAccount(email);
        jdbc.sql("update login_attempts set attempts = greatest(attempts - 1, 0) where throttle_key = :key")
                .param("key", ipKey(ip)).update();
    }

    void clearAccount(String email) {
        jdbc.sql("delete from login_attempts where throttle_key = :key").param("key", accountKey(email)).update();
    }

    private void count(String key, int max) {
        Attempts current = jdbc.sql("""
                        insert into login_attempts as a (throttle_key, attempts, window_start) values (:key, 1, now())
                        on conflict (throttle_key) do update set attempts = least(a.attempts + 1, :max + 1)
                        returning attempts, window_start""")
                .param("key", key).param("max", max)
                .query((rs, row) -> new Attempts(rs.getInt("attempts"),
                        rs.getObject("window_start", OffsetDateTime.class).toInstant()))
                .single();
        if (current.count() > max) {
            Duration remaining = Duration.between(Instant.now(), current.windowStart().plus(limits.window()));
            throw new TooManyAttemptsException(Math.max(1, remaining.toSeconds()));
        }
    }

    private static String accountKey(String email) {
        return "account:" + email.toLowerCase(Locale.ROOT);
    }

    private static String ipKey(String ip) {
        return "ip:" + ip;
    }

    private record Attempts(int count, Instant windowStart) {
    }

    static class TooManyAttemptsException extends RuntimeException {

        private final long retryAfterSeconds;

        TooManyAttemptsException(long retryAfterSeconds) {
            super("Too many login attempts");
            this.retryAfterSeconds = retryAfterSeconds;
        }

        long retryAfterSeconds() {
            return retryAfterSeconds;
        }
    }
}
