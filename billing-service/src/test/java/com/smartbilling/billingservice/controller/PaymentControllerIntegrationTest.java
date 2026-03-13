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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.flyway.enabled=false"
)
@Testcontainers
class PaymentControllerIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:15-alpine")
                    .withDatabaseName("billing_db")
                    .withUsername("billing_user")
                    .withPassword("billing_pass");

    @LocalServerPort
    int port;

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

    // ── Helpers ───────────────────────────────────────────────────────────────

    private UUID insertCustomer() {
        UUID id = UUID.randomUUID();
        databaseClient.sql("INSERT INTO billing.customers (customer_id, account_status, delinquent) " +
                           "VALUES (:id, 'ACTIVE', false)")
                .bind("id", id)
                .fetch().rowsUpdated().block();
        return id;
    }

    private void insertPayment(UUID customerId, String status, BigDecimal amount, LocalDate dueDate) {
        databaseClient.sql("INSERT INTO billing.payments " +
                           "(customer_id, status, amount, due_date) " +
                           "VALUES (:cid, :status, :amount, :due)")
                .bind("cid", customerId)
                .bind("status", status)
                .bind("amount", amount)
                .bind("due", dueDate)
                .fetch().rowsUpdated().block();
    }

    // ── S1: PAID status ───────────────────────────────────────────────────────

    @Test
    void getPaymentStatus_S1_paid_returns200WithPaidStatusAndOverdueFalse() {
        UUID customerId = insertCustomer();
        insertPayment(customerId, "PAID", BigDecimal.valueOf(89.99), LocalDate.now().minusDays(5));

        webTestClient.get()
                .uri("/api/v1/billing/payments/status?customerId=" + customerId)
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("PAID")
                .jsonPath("$.customerId").isEqualTo(customerId.toString())
                .jsonPath("$.overdue").isEqualTo(false);
    }

    // ── S2: PENDING status ────────────────────────────────────────────────────

    @Test
    void getPaymentStatus_S2_pending_returns200WithPendingStatus() {
        UUID customerId = insertCustomer();
        insertPayment(customerId, "PENDING", BigDecimal.valueOf(89.99), LocalDate.now().plusDays(5));

        webTestClient.get()
                .uri("/api/v1/billing/payments/status?customerId=" + customerId)
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("PENDING")
                .jsonPath("$.overdue").isEqualTo(false);
    }

    // ── S3: OUTSTANDING past due → overdue=true ───────────────────────────────

    @Test
    void getPaymentStatus_S3_outstandingPastDue_returns200WithOverdueTrue() {
        UUID customerId = insertCustomer();
        insertPayment(customerId, "OUTSTANDING", BigDecimal.valueOf(120.00), LocalDate.now().minusDays(10));

        webTestClient.get()
                .uri("/api/v1/billing/payments/status?customerId=" + customerId)
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("OUTSTANDING")
                .jsonPath("$.overdue").isEqualTo(true)
                .jsonPath("$.amount").isEqualTo(120.00);
    }

    // ── No payment found → 404 ────────────────────────────────────────────────

    @Test
    void getPaymentStatus_noPayment_returns404() {
        UUID customerId = insertCustomer();

        webTestClient.get()
                .uri("/api/v1/billing/payments/status?customerId=" + customerId)
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .exchange()
                .expectStatus().isNotFound();
    }

    // ── Unknown customer → 404 ────────────────────────────────────────────────

    @Test
    void getPaymentStatus_unknownCustomer_returns404() {
        webTestClient.get()
                .uri("/api/v1/billing/payments/status?customerId=" + UUID.randomUUID())
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .exchange()
                .expectStatus().isNotFound();
    }

    // ── Missing internal token → 403 ─────────────────────────────────────────

    @Test
    void getPaymentStatus_missingInternalToken_returns403() {
        UUID customerId = insertCustomer();
        insertPayment(customerId, "PAID", BigDecimal.valueOf(89.99), LocalDate.now().minusDays(5));

        webTestClient.get()
                .uri("/api/v1/billing/payments/status?customerId=" + customerId)
                .exchange()
                .expectStatus().isForbidden();
    }
}
