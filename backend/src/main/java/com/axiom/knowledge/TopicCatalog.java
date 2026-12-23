package com.axiom.knowledge;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.axiom.userdata.SharedData;

/** Reads the curriculum tables with its own SQL, not the other module (ADR-0001). */
@Repository
@SharedData("the curriculum is the same for every user")
class TopicCatalog {

    private final JdbcClient jdbc;

    TopicCatalog(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Long> findIdBySlug(String slug) {
        return jdbc.sql("select id from topics where slug = :slug").param("slug", slug).query(Long.class).optional();
    }
}
