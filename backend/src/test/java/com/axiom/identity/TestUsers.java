package com.axiom.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Gives other modules' integration tests an authenticated user, through the real login. */
public final class TestUsers {

    private static final String PASSWORD = "correct-horse-battery";

    private TestUsers() {
    }

    /** Creates a new user and returns a client already logged in as them. */
    public static ApiClient signIn(ApplicationContext context, int port) throws Exception {
        return signIn(context, port, "UTC");
    }

    /** Same, for a user in the given timezone. */
    public static ApiClient signIn(ApplicationContext context, int port, String timezone) throws Exception {
        // Other tests may have used up the login attempts of this IP.
        context.getBean(JdbcTemplate.class).update("delete from login_attempts");
        String email = "user-" + UUID.randomUUID() + "@example.com";
        context.getBean(UserRepository.class).createWithPassword(email, "Test", timezone,
                context.getBean(PasswordEncoder.class).encode(PASSWORD));
        ApiClient client = new ApiClient(port);
        assertThat(client.login(email, PASSWORD).statusCode()).isEqualTo(200);
        return client;
    }
}
