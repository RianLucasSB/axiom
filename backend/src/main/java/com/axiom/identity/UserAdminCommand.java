package com.axiom.identity;

import java.time.ZoneId;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Administrative command (ADR-0004): creates a user with a password, or resets a password and revokes the user's
 * sessions. Runs with {@code --axiom.command=create-user|reset-password}, without a web server. The password comes from
 * the environment variable {@code AXIOM_USER_PASSWORD}, never from the command line, where other processes can see it.
 */
@Component
@ConditionalOnProperty("axiom.command")
class UserAdminCommand implements ApplicationRunner {

    private static final int MIN_PASSWORD_LENGTH = 12;

    private static final Logger log = LoggerFactory.getLogger(UserAdminCommand.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final LoginThrottle throttle;

    UserAdminCommand(UserRepository users, PasswordEncoder passwordEncoder, LoginThrottle throttle) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.throttle = throttle;
    }

    @Override
    public void run(ApplicationArguments args) {
        String command = required(args, "axiom.command");
        String email = required(args, "email");
        String password = System.getenv("AXIOM_USER_PASSWORD");
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException(
                    "AXIOM_USER_PASSWORD must have at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        switch (command) {
            case "create-user" -> createUser(email, required(args, "name"),
                    ZoneId.of(required(args, "timezone")).getId(), password);
            case "reset-password" -> resetPassword(email, password);
            default -> throw new IllegalArgumentException("Unknown command: " + command);
        }
    }

    void createUser(String email, String name, String timezone, String password) {
        if (users.findByEmail(email).isPresent()) {
            throw new IllegalArgumentException("A user with this e-mail already exists");
        }
        User user = users.createWithPassword(email, name, timezone, passwordEncoder.encode(password));
        log.info("User {} created", user.id());
    }

    void resetPassword(String email, String password) {
        User user = users.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("No user with this e-mail"));
        if (!users.replacePassword(user.id(), passwordEncoder.encode(password))) {
            throw new IllegalArgumentException("This user has no password login");
        }
        throttle.clearAccount(email);
        log.info("Password of user {} replaced and sessions revoked", user.id());
    }

    private static String required(ApplicationArguments args, String option) {
        List<String> values = args.getOptionValues(option);
        if (values == null || values.size() != 1 || values.getFirst().isBlank()) {
            throw new IllegalArgumentException("Missing option --" + option);
        }
        return values.getFirst().strip();
    }
}
