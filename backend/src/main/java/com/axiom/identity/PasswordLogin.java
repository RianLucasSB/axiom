package com.axiom.identity;

import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** Checks e-mail and password, subject to {@link LoginThrottle}. */
@Service
class PasswordLogin {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final LoginThrottle throttle;
    private final String dummyHash;

    PasswordLogin(UserRepository users, PasswordEncoder passwordEncoder, LoginThrottle throttle) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.throttle = throttle;
        this.dummyHash = passwordEncoder.encode("no-such-account");
    }

    /** Empty when the credentials are wrong, without telling whether the e-mail exists. */
    Optional<User> authenticate(String email, String password, String ip) {
        throttle.registerAttempt(email, ip);
        Optional<User> user = users.findByEmail(email);
        Optional<String> hash = user.flatMap(found -> users.findPasswordHash(found.id()));
        // Always run the hash, so the response time does not reveal whether the account exists.
        boolean matches = passwordEncoder.matches(password, hash.orElse(dummyHash));
        if (hash.isEmpty() || !matches) {
            return Optional.empty();
        }
        throttle.registerSuccess(email, ip);
        return user;
    }
}
