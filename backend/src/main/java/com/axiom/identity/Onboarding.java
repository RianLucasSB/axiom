package com.axiom.identity;

import org.springframework.stereotype.Repository;

import com.axiom.userdata.UserScopedJdbc;

/**
 * First-access gate (ADR-0002). Whether it applies is always computed from Evidence, which is immutable, and never
 * stored: there is no flag that a user, or a forgotten update, could leave wrong.
 */
@Repository
class Onboarding {

    private final UserScopedJdbc jdbc;

    Onboarding(UserScopedJdbc jdbc) {
        this.jdbc = jdbc;
    }

    /** True while the current user has no Evidence of any type. */
    boolean isRequired() {
        return jdbc.sql("select not exists (select 1 from evidence where user_id = :currentUserId)")
                .query(Boolean.class).single();
    }
}
