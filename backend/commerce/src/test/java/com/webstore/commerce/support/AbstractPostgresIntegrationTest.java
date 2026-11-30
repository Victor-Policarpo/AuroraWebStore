package com.webstore.commerce.support;

import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Base class for integration tests that need a real PostgreSQL database.
 *
 * <p>The suite is expected to stay green on machines without Docker, so the
 * tests are disabled automatically when no Docker daemon is available. When
 * Docker is present, the container replaces the datasource configured by
 * {@code .env}, guaranteeing hermetic schema migration and persistence tests.</p>
 */
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("test")
public abstract class AbstractPostgresIntegrationTest {

    protected static final String POSTGRES_IMAGE = "postgres:16-alpine";

    @Container
    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(POSTGRES_IMAGE)
            .withDatabaseName("aurora_test")
            .withUsername("aurora")
            .withPassword("aurora");

    @DynamicPropertySource
    static void integrationProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        // Keep the context hermetic: no .env file or real AWS credentials are required.
        registry.add("springdotenv.enabled", () -> "false");
        registry.add("cloud.aws.credentials.access-key", () -> "test-access-key");
        registry.add("cloud.aws.credentials.secret-key", () -> "test-secret-key");
        registry.add("cloud.aws.s3.bucket", () -> "test-bucket");
    }
}
