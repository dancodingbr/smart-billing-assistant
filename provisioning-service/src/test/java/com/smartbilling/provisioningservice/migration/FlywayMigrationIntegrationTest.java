package com.smartbilling.provisioningservice.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies that Flyway migrations run cleanly against a real PostgreSQL instance,
 * all expected tables exist in the {@code provisioning} schema, and seed data
 * is present (ST-06).
 *
 * Spring Boot's Flyway auto-configuration is disabled; Flyway is invoked directly
 * in {@link #runFlyway()} so the test controls the JDBC URL explicitly.
 * Hibernate schema validation is also disabled ({@code ddl-auto=none}) because
 * there are no {@code @Entity} classes yet — those are added in Task 09.
 */
@SpringBootTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=none"
})
@Testcontainers
class FlywayMigrationIntegrationTest {

    @Container
    @SuppressWarnings("resource") // lifecycle managed by Testcontainers JUnit 5 extension
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:15-alpine")
                    .withDatabaseName("provisioning_db")
                    .withUsername("provisioning_user")
                    .withPassword("provisioning_pass");

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @BeforeAll
    static void runFlyway() {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas("provisioning")
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void allProvisioningTablesExistAfterMigration() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables " +
                "WHERE table_schema = 'provisioning' AND table_name != 'flyway_schema_history' " +
                "ORDER BY table_name",
                String.class
        );

        assertThat(tables).containsExactlyInAnyOrder(
                "customer_lines",
                "plan_changes",
                "plans"
        );
    }

    @Test
    void seedDataContainsThreePlans() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM provisioning.plans",
                Integer.class
        );

        assertThat(count).isEqualTo(3);
    }

    @Test
    void planChangeTypeEnumHasAllValues() {
        List<String> enumValues = jdbcTemplate.queryForList(
                "SELECT unnest(enum_range(NULL::provisioning.plan_change_type))::text AS val",
                String.class
        );

        assertThat(enumValues).containsExactlyInAnyOrder("UPGRADE", "DOWNGRADE");
    }

    @Test
    void planChangeStatusEnumHasAllValues() {
        List<String> enumValues = jdbcTemplate.queryForList(
                "SELECT unnest(enum_range(NULL::provisioning.plan_change_status))::text AS val",
                String.class
        );

        assertThat(enumValues).containsExactlyInAnyOrder("SCHEDULED", "APPLIED", "CANCELLED");
    }
}
