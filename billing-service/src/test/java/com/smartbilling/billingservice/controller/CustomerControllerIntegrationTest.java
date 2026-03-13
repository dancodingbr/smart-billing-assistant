package com.smartbilling.billingservice.controller;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.flyway.enabled=false"
)
@Testcontainers
class CustomerControllerIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:15-alpine")
                    .withDatabaseName("billing_db")
                    .withUsername("billing_user")
                    .withPassword("billing_pass");

    @LocalServerPort int port;

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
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

    WebTestClient webTestClient;
    @Autowired DatabaseClient databaseClient;

    private static final String INTERNAL_TOKEN = "dev-internal-token";

    @BeforeEach
    void setUp() {
        webTestClient = WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .build();
    }

    @BeforeEach
    void cleanUp() {
        databaseClient.sql("DELETE FROM billing.disputes").fetch().rowsUpdated().block();
        databaseClient.sql("DELETE FROM billing.invoice_line_items").fetch().rowsUpdated().block();
        databaseClient.sql("DELETE FROM billing.payments").fetch().rowsUpdated().block();
        databaseClient.sql("DELETE FROM billing.invoices").fetch().rowsUpdated().block();
        databaseClient.sql("DELETE FROM billing.customers").fetch().rowsUpdated().block();
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private UUID insertCustomer(String status, boolean delinquent) {
        UUID id = UUID.randomUUID();
        databaseClient.sql("INSERT INTO billing.customers (customer_id, account_status, delinquent) " +
                           "VALUES (:id, :status, :delinquent)")
                .bind("id", id)
                .bind("status", status)
                .bind("delinquent", delinquent)
                .fetch().rowsUpdated().block();
        return id;
    }

    // ── Active, non-delinquent ────────────────────────────────────────────────

    @Test
    void getCustomerStatus_activeNonDelinquent_returns200() {
        UUID customerId = insertCustomer("ACTIVE", false);

        webTestClient.get()
                .uri("/api/v1/billing/customers/" + customerId + "/status")
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.customerId").isEqualTo(customerId.toString())
                .jsonPath("$.accountStatus").isEqualTo("ACTIVE")
                .jsonPath("$.delinquent").isEqualTo(false);
    }

    // ── Active, delinquent ────────────────────────────────────────────────────

    @Test
    void getCustomerStatus_delinquent_returnsDelinquentTrue() {
        UUID customerId = insertCustomer("ACTIVE", true);

        webTestClient.get()
                .uri("/api/v1/billing/customers/" + customerId + "/status")
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.delinquent").isEqualTo(true);
    }

    // ── Customer not found ────────────────────────────────────────────────────

    @Test
    void getCustomerStatus_notFound_returns404() {
        webTestClient.get()
                .uri("/api/v1/billing/customers/" + UUID.randomUUID() + "/status")
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .exchange()
                .expectStatus().isNotFound();
    }

    // ── Missing token ─────────────────────────────────────────────────────────

    @Test
    void getCustomerStatus_missingToken_returns403() {
        webTestClient.get()
                .uri("/api/v1/billing/customers/" + UUID.randomUUID() + "/status")
                .exchange()
                .expectStatus().isForbidden();
    }
}
