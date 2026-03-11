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
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.flyway.enabled=false"
)
@Testcontainers
class InvoiceControllerIntegrationTest {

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

    private UUID insertCustomer(String accountStatus) {
        UUID id = UUID.randomUUID();
        databaseClient.sql("INSERT INTO billing.customers (customer_id, account_status, delinquent) " +
                           "VALUES (:id, :status, false)")
                .bind("id", id)
                .bind("status", accountStatus)
                .fetch().rowsUpdated().block();
        return id;
    }

    private UUID insertInvoice(UUID customerId, BigDecimal totalAmount, String status) {
        UUID id = UUID.randomUUID();
        LocalDate start = LocalDate.now().withDayOfMonth(1);
        LocalDate end   = LocalDate.now().with(TemporalAdjusters.lastDayOfMonth());
        LocalDate due   = end.plusDays(15);
        databaseClient.sql("INSERT INTO billing.invoices " +
                           "(id, customer_id, billing_period_start, billing_period_end, due_date, total_amount, status) " +
                           "VALUES (:id, :cid, :start, :end, :due, :total, :status)")
                .bind("id", id)
                .bind("cid", customerId)
                .bind("start", start)
                .bind("end", end)
                .bind("due", due)
                .bind("total", totalAmount)
                .bind("status", status)
                .fetch().rowsUpdated().block();
        return id;
    }

    private void insertLineItem(UUID invoiceId, String category, BigDecimal amount) {
        databaseClient.sql("INSERT INTO billing.invoice_line_items " +
                           "(id, invoice_id, category, description, amount) " +
                           "VALUES (:id, :iid, :cat::billing.line_item_category, :desc, :amt)")
                .bind("id", UUID.randomUUID())
                .bind("iid", invoiceId)
                .bind("cat", category)
                .bind("desc", category + " charge")
                .bind("amt", amount)
                .fetch().rowsUpdated().block();
    }

    private UUID insertInvoiceForPeriod(UUID customerId, LocalDate start, LocalDate end,
                                        BigDecimal totalAmount, String status) {
        UUID id = UUID.randomUUID();
        databaseClient.sql("INSERT INTO billing.invoices " +
                           "(id, customer_id, billing_period_start, billing_period_end, due_date, total_amount, status) " +
                           "VALUES (:id, :cid, :start, :end, :due, :total, :status)")
                .bind("id", id)
                .bind("cid", customerId)
                .bind("start", start)
                .bind("end", end)
                .bind("due", end.plusDays(15))
                .bind("total", totalAmount)
                .bind("status", status)
                .fetch().rowsUpdated().block();
        return id;
    }

    private void insertLineItemWithUsage(UUID invoiceId, String category, BigDecimal amount,
                                         BigDecimal usageQuantity, String usageUnit,
                                         BigDecimal allowanceQuantity) {
        var spec = databaseClient.sql(
                        "INSERT INTO billing.invoice_line_items " +
                        "(id, invoice_id, category, description, amount, usage_quantity, usage_unit, allowance_quantity) " +
                        "VALUES (:id, :iid, :cat::billing.line_item_category, :desc, :amt, :uq, :uu, :aq)")
                .bind("id", UUID.randomUUID())
                .bind("iid", invoiceId)
                .bind("cat", category)
                .bind("desc", category + " charge")
                .bind("amt", amount);
        spec = usageQuantity != null ? spec.bind("uq", usageQuantity) : spec.bindNull("uq", BigDecimal.class);
        spec = usageUnit != null ? spec.bind("uu", usageUnit) : spec.bindNull("uu", String.class);
        spec = allowanceQuantity != null ? spec.bind("aq", allowanceQuantity) : spec.bindNull("aq", BigDecimal.class);
        spec.fetch().rowsUpdated().block();
    }

    // ── S1: Invoice found ────────────────────────────────────────────────────

    @Test
    void getCurrentInvoice_S1_returnsInvoiceWithLineItems() {
        UUID customerId = insertCustomer("ACTIVE");
        UUID invoiceId  = insertInvoice(customerId, BigDecimal.valueOf(89.99), "OPEN");
        insertLineItem(invoiceId, "PLAN_FEE", BigDecimal.valueOf(40.00));
        insertLineItem(invoiceId, "TAX",      BigDecimal.valueOf(5.99));

        webTestClient.get()
                .uri("/api/v1/billing/invoices/current?customerId=" + customerId)
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.invoiceId").isNotEmpty()
                .jsonPath("$.totalAmount").isEqualTo(89.99)
                .jsonPath("$.status").isEqualTo("OPEN")
                .jsonPath("$.lineItems.length()").isEqualTo(2);
    }

    // ── S2: No invoice ───────────────────────────────────────────────────────

    @Test
    void getCurrentInvoice_S2_activeCustomerNoInvoice_returns404() {
        UUID customerId = insertCustomer("ACTIVE");

        webTestClient.get()
                .uri("/api/v1/billing/invoices/current?customerId=" + customerId)
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.code").isEqualTo("NO_CURRENT_INVOICE")
                .jsonPath("$.expectedInvoiceDate").isNotEmpty();
    }

    // ── S3: Account suspended ────────────────────────────────────────────────

    @Test
    void getCurrentInvoice_S3_suspendedAccount_returns422() {
        UUID customerId = insertCustomer("SUSPENDED");
        insertInvoice(customerId, BigDecimal.valueOf(120.00), "OVERDUE");

        webTestClient.get()
                .uri("/api/v1/billing/invoices/current?customerId=" + customerId)
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .exchange()
                .expectStatus().isEqualTo(422)
                .expectBody()
                .jsonPath("$.code").isEqualTo("ACCOUNT_SUSPENDED")
                .jsonPath("$.outstandingBalance").isEqualTo(120.00);
    }

    // ── Missing token ────────────────────────────────────────────────────────

    @Test
    void getCurrentInvoice_missingInternalToken_returns403() {
        UUID customerId = insertCustomer("ACTIVE");

        webTestClient.get()
                .uri("/api/v1/billing/invoices/current?customerId=" + customerId)
                .exchange()
                .expectStatus().isForbidden();
    }

    // ── getInvoiceComparison S1: Overage detected ────────────────────────────

    @Test
    void getInvoiceComparison_S1_overageDetected_returnsHasOverageTrue() {
        UUID customerId = insertCustomer("ACTIVE");
        LocalDate currStart = LocalDate.now().withDayOfMonth(1);
        LocalDate currEnd   = LocalDate.now().with(TemporalAdjusters.lastDayOfMonth());
        LocalDate prevStart = currStart.minusMonths(1);
        LocalDate prevEnd   = currEnd.minusMonths(1).with(TemporalAdjusters.lastDayOfMonth());

        UUID currInvId = insertInvoiceForPeriod(customerId, currStart, currEnd, BigDecimal.valueOf(60.00), "OPEN");
        UUID prevInvId = insertInvoiceForPeriod(customerId, prevStart, prevEnd, BigDecimal.valueOf(45.00), "PAID");

        // Current: DATA overage (12 GB used, 10 GB allowance)
        insertLineItemWithUsage(currInvId, "DATA", BigDecimal.valueOf(20.00),
                BigDecimal.valueOf(12.0), "GB", BigDecimal.valueOf(10.0));
        // Previous: DATA within allowance
        insertLineItemWithUsage(prevInvId, "DATA", BigDecimal.valueOf(5.00),
                BigDecimal.valueOf(8.0), "GB", BigDecimal.valueOf(10.0));

        webTestClient.get()
                .uri("/api/v1/billing/invoices/comparison?customerId=" + customerId)
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.hasOverage").isEqualTo(true)
                .jsonPath("$.hasOneTimeCharge").isEqualTo(false)
                .jsonPath("$.categoryDeltas.length()").isEqualTo(1)
                .jsonPath("$.categoryDeltas[0].category").isEqualTo("DATA")
                .jsonPath("$.categoryDeltas[0].delta").isEqualTo(15.00);
    }

    // ── getInvoiceComparison S2: One-time charge detected ────────────────────

    @Test
    void getInvoiceComparison_S2_oneTimeCharge_returnsHasOneTimeChargeTrue() {
        UUID customerId = insertCustomer("ACTIVE");
        LocalDate currStart = LocalDate.now().withDayOfMonth(1);
        LocalDate currEnd   = LocalDate.now().with(TemporalAdjusters.lastDayOfMonth());
        LocalDate prevStart = currStart.minusMonths(1);
        LocalDate prevEnd   = currEnd.minusMonths(1).with(TemporalAdjusters.lastDayOfMonth());

        UUID currInvId = insertInvoiceForPeriod(customerId, currStart, currEnd, BigDecimal.valueOf(70.00), "OPEN");
        UUID prevInvId = insertInvoiceForPeriod(customerId, prevStart, prevEnd, BigDecimal.valueOf(40.00), "PAID");

        insertLineItem(currInvId, "PLAN_FEE", BigDecimal.valueOf(40.00));
        insertLineItem(currInvId, "ONE_TIME", BigDecimal.valueOf(30.00));
        insertLineItem(prevInvId, "PLAN_FEE", BigDecimal.valueOf(40.00));

        webTestClient.get()
                .uri("/api/v1/billing/invoices/comparison?customerId=" + customerId)
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.hasOverage").isEqualTo(false)
                .jsonPath("$.hasOneTimeCharge").isEqualTo(true)
                .jsonPath("$.categoryDeltas.length()").isEqualTo(2);
    }

    // ── getInvoiceComparison S3: No anomaly ──────────────────────────────────

    @Test
    void getInvoiceComparison_S3_noAnomaly_returnsBothFlagsFalse() {
        UUID customerId = insertCustomer("ACTIVE");
        LocalDate currStart = LocalDate.now().withDayOfMonth(1);
        LocalDate currEnd   = LocalDate.now().with(TemporalAdjusters.lastDayOfMonth());
        LocalDate prevStart = currStart.minusMonths(1);
        LocalDate prevEnd   = currEnd.minusMonths(1).with(TemporalAdjusters.lastDayOfMonth());

        UUID currInvId = insertInvoiceForPeriod(customerId, currStart, currEnd, BigDecimal.valueOf(40.00), "OPEN");
        UUID prevInvId = insertInvoiceForPeriod(customerId, prevStart, prevEnd, BigDecimal.valueOf(40.00), "PAID");

        insertLineItem(currInvId, "PLAN_FEE", BigDecimal.valueOf(40.00));
        insertLineItem(prevInvId, "PLAN_FEE", BigDecimal.valueOf(40.00));

        webTestClient.get()
                .uri("/api/v1/billing/invoices/comparison?customerId=" + customerId)
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.hasOverage").isEqualTo(false)
                .jsonPath("$.hasOneTimeCharge").isEqualTo(false)
                .jsonPath("$.categoryDeltas[0].delta").isEqualTo(0.00);
    }
}
