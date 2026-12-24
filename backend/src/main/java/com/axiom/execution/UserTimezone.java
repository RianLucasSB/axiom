package com.axiom.execution;

import java.time.ZoneId;

import org.springframework.stereotype.Repository;

import com.axiom.userdata.UserScopedJdbc;

/**
 * The current user's timezone, read with its own SQL, not the identity module (ADR-0001). Convert dates in Java, which
 * validated the timezone: Postgres reads offsets such as "UTC+3" inverted.
 */
@Repository
class UserTimezone {

    private final UserScopedJdbc jdbc;

    UserTimezone(UserScopedJdbc jdbc) {
        this.jdbc = jdbc;
    }

    ZoneId find() {
        return ZoneId.of(jdbc.sql("""
                        select timezone from (select id as user_id, timezone from users) u
                        where user_id = :currentUserId""")
                .query(String.class).single());
    }
}
