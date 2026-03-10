package com.smartbilling.billingservice.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies that Flyway migrations run cleanly against a real PostgreSQL instance
 * and that all expected tables exist in the {@code billing} schema (ST-06).
 *
 * Spring Boot's Flyway auto-configuration is disabled; Flyway is invoked directly
 * in {@link #runFlyway()} so the test controls the JDBC URL explicitly.
 */
@SpringBootTest(properties = "spring.flyway.enabled=false")
@Testcontainers
class FlywayMigrationIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:15-alpine")
                    .withDatabaseName("billing_db")
                    .withUsername("billing_user")
                    .withPassword("billing_pass");

    @DynamicPropertySource
    static void configureR2dbc(DynamicPropertyRegistry registry) {
        registry.add("spring.r2dbc.url", () ->
                "r2dbc:postgresql://" + postgres.getHost() + ":" + postgres.getMappedPort(5432) + "/billing_db");
        registry.add("spring.r2dbc.username", postgres::getUsername);
        registry.add("spring.r2dbc.password", postgres::getPassword);
    }

    @BeforeAll
    static void runFlyway() {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas("billing")
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    @Autowired
    DatabaseClient databaseClient;

    @Test
    void allBillingTablesExistAfterMigration() {
        List<String> tables = databaseClient
                .sql("SELECT table_name FROM information_schema.tables " +
                     "WHERE table_schema = 'billing' AND table_name != 'flyway_schema_history' " +
                     "ORDER BY table_name")
                .map(row -> row.get("table_name", String.class))
                .all()
                .collectList()
                .block();

        assertThat(tables).containsExactlyInAnyOrder(
                "customers",
                "disputes",
                "invoice_line_items",
                "invoices",
                "payments"
        );
    }

    @Test
    void lineItemCategoryEnumHasAllValues() {
        List<String> enumValues = databaseClient
                .sql("SELECT unnest(enum_range(NULL::billing.line_item_category))::text AS val")
                .map(row -> row.get("val", String.class))
                .all()
                .collectList()
                .block();

        assertThat(enumValues).containsExactlyInAnyOrder(
                "PLAN_FEE", "DATA", "VOICE", "SMS", "TAX", "ONE_TIME"
        );
    }
}
