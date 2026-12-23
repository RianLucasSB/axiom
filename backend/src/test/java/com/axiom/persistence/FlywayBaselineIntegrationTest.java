package com.axiom.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.axiom.TestcontainersConfiguration;

/** Integration test against a real Postgres (Testcontainers): Flyway must apply the baseline migration. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class FlywayBaselineIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void runsAgainstRealPostgres() {
        String version = jdbc.queryForObject("select version()", String.class);
        assertThat(version).startsWith("PostgreSQL 17");
    }

    @Test
    void baselineMigrationIsApplied() {
        List<Map<String, Object>> history = jdbc.queryForList(
                "select version, description, success from flyway_schema_history order by installed_rank");

        assertThat(history).allSatisfy(migration -> assertThat(migration).containsEntry("success", true));
        assertThat(history.getFirst())
                .containsEntry("version", "1")
                .containsEntry("description", "baseline")
                .containsEntry("success", true);
    }
}
