package com.axiom.assessment;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.axiom.userdata.SharedData;

/** Reads the curriculum tables with its own SQL, not the other module (ADR-0001). */
@Repository
@SharedData("the curriculum is the same for every user")
class SkillCatalog {

    private final JdbcClient jdbc;

    SkillCatalog(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Long> findIdBySlug(String slug) {
        return jdbc.sql("select id from skills where slug = :slug").param("slug", slug).query(Long.class).optional();
    }

    Map<String, Long> findIdsBySlug() {
        Map<String, Long> ids = new HashMap<>();
        jdbc.sql("select slug, id from skills").query(rs -> {
            ids.put(rs.getString("slug"), rs.getLong("id"));
        });
        return ids;
    }
}
