package com.smartbilling.billingservice.controller;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.flyway.enabled=false"
)
@Testcontainers
class DisputeControllerIntegrationTest {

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

    // ── Helpers ──────────────────────────────────────────────────────────────

    private UUID insertCustomer() {
        UUID id = UUID.randomUUID();
        databaseClient.sql("INSERT INTO billing.customers (customer_id, account_status, delinquent) " +
                           "VALUES (:id, 'ACTIVE', false)")
                .bind("id", id)
                .fetch().rowsUpdated().block();
        return id;
    }

    private UUID insertInvoice(UUID customerId) {
        UUID id = UUID.randomUUID();
        LocalDate start = LocalDate.now().withDayOfMonth(1);
        LocalDate end   = LocalDate.now().with(TemporalAdjusters.lastDayOfMonth());
        databaseClient.sql("INSERT INTO billing.invoices " +
                           "(id, customer_id, billing_period_start, billing_period_end, due_date, total_amount, status) " +
                           "VALUES (:id, :cid, :start, :end, :due, :total, 'OPEN')")
                .bind("id", id)
                .bind("cid", customerId)
                .bind("start", start)
                .bind("end", end)
                .bind("due", end.plusDays(15))
                .bind("total", BigDecimal.valueOf(89.99))
                .fetch().rowsUpdated().block();
        return id;
    }

    private UUID insertLineItem(UUID invoiceId) {
        UUID id = UUID.randomUUID();
        databaseClient.sql("INSERT INTO billing.invoice_line_items " +
                           "(id, invoice_id, category, description, amount) " +
                           "VALUES (:id, :iid, 'DATA'::billing.line_item_category, 'Data charge', 20.00)")
                .bind("id", id)
                .bind("iid", invoiceId)
                .fetch().rowsUpdated().block();
        return id;
    }

    /** Insert a line item whose created_at is in the past by the given number of days. */
    private UUID insertLineItemAgedDays(UUID invoiceId, int ageDays) {
        UUID id = UUID.randomUUID();
        OffsetDateTime createdAt = OffsetDateTime.now().minusDays(ageDays);
        databaseClient.sql("INSERT INTO billing.invoice_line_items " +
                           "(id, invoice_id, category, description, amount, created_at) " +
                           "VALUES (:id, :iid, 'DATA'::billing.line_item_category, 'Data charge', 20.00, :createdAt)")
                .bind("id", id)
                .bind("iid", invoiceId)
                .bind("createdAt", createdAt)
                .fetch().rowsUpdated().block();
        return id;
    }

    private UUID insertDispute(UUID customerId, UUID invoiceId, UUID lineItemId) {
        UUID id = UUID.randomUUID();
        databaseClient.sql("INSERT INTO billing.disputes " +
                           "(id, customer_id, invoice_id, line_item_id, reason, status) " +
                           "VALUES (:id, :cid, :iid, :lid, 'Test reason', 'OPEN')")
                .bind("id", id)
                .bind("cid", customerId)
                .bind("iid", invoiceId)
                .bind("lid", lineItemId)
                .fetch().rowsUpdated().block();
        return id;
    }

    private String disputeBody(UUID customerId, UUID invoiceId, UUID lineItemId, String reason) {
        return String.format("""
                {"customerId":"%s","invoiceId":"%s","lineItemId":"%s","reason":"%s"}
                """, customerId, invoiceId, lineItemId, reason).strip();
    }

    // ── S1: Valid dispute filed ───────────────────────────────────────────────

    @Test
    void fileDispute_S1_validDispute_returns201WithDisputeId() {
        UUID customerId = insertCustomer();
        UUID invoiceId  = insertInvoice(customerId);
        UUID lineItemId = insertLineItem(invoiceId);

        webTestClient.post()
                .uri("/api/v1/billing/disputes")
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(disputeBody(customerId, invoiceId, lineItemId, "Charge is incorrect"))
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.disputeId").isNotEmpty()
                .jsonPath("$.status").isEqualTo("OPEN")
                .jsonPath("$.customerId").isEqualTo(customerId.toString())
                .jsonPath("$.lineItemId").isEqualTo(lineItemId.toString());
    }

    // ── S2: Duplicate dispute blocked ─────────────────────────────────────────

    @Test
    void fileDispute_S2_duplicateDispute_returns409() {
        UUID customerId = insertCustomer();
        UUID invoiceId  = insertInvoice(customerId);
        UUID lineItemId = insertLineItem(invoiceId);

        // File the first dispute
        webTestClient.post()
                .uri("/api/v1/billing/disputes")
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(disputeBody(customerId, invoiceId, lineItemId, "First dispute"))
                .exchange()
                .expectStatus().isCreated();

        // Attempt a duplicate
        webTestClient.post()
                .uri("/api/v1/billing/disputes")
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(disputeBody(customerId, invoiceId, lineItemId, "Duplicate dispute"))
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody()
                .jsonPath("$.code").isEqualTo("DUPLICATE_DISPUTE");
    }

    // ── S3: Charge outside 90-day window ─────────────────────────────────────

    @Test
    void fileDispute_S3_windowExpired_returns422() {
        UUID customerId = insertCustomer();
        UUID invoiceId  = insertInvoice(customerId);
        UUID lineItemId = insertLineItemAgedDays(invoiceId, 91);

        webTestClient.post()
                .uri("/api/v1/billing/disputes")
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(disputeBody(customerId, invoiceId, lineItemId, "Charge is incorrect"))
                .exchange()
                .expectStatus().isEqualTo(422)
                .expectBody()
                .jsonPath("$.code").isEqualTo("DISPUTE_WINDOW_EXPIRED");
    }

    // ── getDisputeStatus: found ───────────────────────────────────────────────

    @Test
    void getDisputeStatus_found_returns200WithStatus() {
        UUID customerId = insertCustomer();
        UUID invoiceId  = insertInvoice(customerId);
        UUID lineItemId = insertLineItem(invoiceId);
        UUID disputeId  = insertDispute(customerId, invoiceId, lineItemId);

        webTestClient.get()
                .uri("/api/v1/billing/disputes/" + disputeId)
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.disputeId").isEqualTo(disputeId.toString())
                .jsonPath("$.status").isEqualTo("OPEN");
    }

    // ── getDisputeStatus: not found ───────────────────────────────────────────

    @Test
    void getDisputeStatus_notFound_returns404() {
        webTestClient.get()
                .uri("/api/v1/billing/disputes/" + UUID.randomUUID())
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .exchange()
                .expectStatus().isNotFound();
    }

    // ── Missing token ─────────────────────────────────────────────────────────

    @Test
    void fileDispute_missingInternalToken_returns403() {
        UUID customerId = insertCustomer();
        UUID invoiceId  = insertInvoice(customerId);
        UUID lineItemId = insertLineItem(invoiceId);

        webTestClient.post()
                .uri("/api/v1/billing/disputes")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(disputeBody(customerId, invoiceId, lineItemId, "Test"))
                .exchange()
                .expectStatus().isForbidden();
    }
}
