package com.smartbilling.provisioningservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Smoke test: verifies the full application context loads against a real database.
 * Flyway is disabled and Hibernate schema validation is skipped because no
 * {@code @Entity} classes exist yet (those are added in Task 09).
 * DB-layer correctness is covered by
 * {@link com.smartbilling.provisioningservice.migration.FlywayMigrationIntegrationTest}.
 */
@SpringBootTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=none"
})
@Testcontainers
class ProvisioningServiceApplicationTests {

    @Container
    @ServiceConnection
    @SuppressWarnings("resource") // lifecycle managed by Testcontainers JUnit 5 extension
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:15-alpine");

    @Test
    void contextLoads() {
    }

}
