package com.axiom;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Test profile for integration tests: starts a throwaway Postgres (same major version as docker-compose.yml)
 * in a container and points the Spring datasource at it via {@link ServiceConnection}. Flyway migrations run
 * against it when the context starts. Import it with {@code @Import(TestcontainersConfiguration.class)}.
 *
 * <p>The container is a single static instance, so test classes that need different Spring contexts (e.g. a web
 * server on a random port) still share one Postgres per test run.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    private static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine"));

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return POSTGRES;
    }
}
