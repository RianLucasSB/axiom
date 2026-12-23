package com.axiom.userdata;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Target;

/**
 * Lets a repository use Spring Data or {@code JdbcClient} directly because its tables belong to no user (e.g. the
 * curriculum definitions). It must not touch any table with a {@code user_id} column: those go through {@link UserScopedJdbc}.
 */
@Documented
@Target(ElementType.TYPE)
public @interface SharedData {

    /** Why this data belongs to no user. */
    String value();
}
