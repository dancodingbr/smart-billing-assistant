package com.smartbilling.billingservice.bdd;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.Before;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

public class BillingStepDefinitions {

    @LocalServerPort
    int port;

    @Autowired
    DatabaseClient databaseClient;

    WebTestClient webTestClient;

    private static final String INTERNAL_TOKEN = "dev-internal-token";

    // ── Scenario state ──────────────────────────────────────────────────────

    UUID customerId;
    UUID invoiceId;
    UUID lineItemId;
    int lastStatus;
    String lastBody;

    @PostConstruct
    void initWebClient() {
        webTestClient = WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .build();
    }

    @Before
    public void cleanDatabase() {
        customerId = null;
        invoiceId = null;
        lineItemId = null;
        lastStatus = 0;
        lastBody = null;

        databaseClient.sql("DELETE FROM billing.disputes").fetch().rowsUpdated().block();
        databaseClient.sql("DELETE FROM billing.invoice_line_items").fetch().rowsUpdated().block();
        databaseClient.sql("DELETE FROM billing.payments").fetch().rowsUpdated().block();
        databaseClient.sql("DELETE FROM billing.invoices").fetch().rowsUpdated().block();
        databaseClient.sql("DELETE FROM billing.customers").fetch().rowsUpdated().block();
    }

    // ── HTTP helpers ────────────────────────────────────────────────────────

    private void executeGet(String uri) {
        var result = webTestClient.get()
                .uri(uri)
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .exchange()
                .expectBody(String.class)
                .returnResult();
        lastStatus = result.getStatus().value();
        lastBody = result.getResponseBody();
    }

    private void executePost(String uri, String jsonBody) {
        var result = webTestClient.post()
                .uri(uri)
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(jsonBody)
                .exchange()
                .expectBody(String.class)
                .returnResult();
        lastStatus = result.getStatus().value();
        lastBody = result.getResponseBody();
    }

    // ── DB helpers ──────────────────────────────────────────────────────────

    private void insertActiveCustomer() {
        customerId = UUID.randomUUID();
        databaseClient.sql(
                "INSERT INTO billing.customers (customer_id, account_status, delinquent) VALUES (:id, 'ACTIVE', false)")
                .bind("id", customerId).fetch().rowsUpdated().block();
    }

    private UUID insertCurrentInvoice(BigDecimal total, String status) {
        invoiceId = UUID.randomUUID();
        LocalDate start = LocalDate.now().withDayOfMonth(1);
        LocalDate end = LocalDate.now().with(TemporalAdjusters.lastDayOfMonth());
        databaseClient.sql(
                "INSERT INTO billing.invoices " +
                "(id, customer_id, billing_period_start, billing_period_end, due_date, total_amount, status) " +
                "VALUES (:id, :cid, :start, :end, :due, :total, :status)")
                .bind("id", invoiceId).bind("cid", customerId).bind("start", start)
                .bind("end", end).bind("due", end.plusDays(15)).bind("total", total).bind("status", status)
                .fetch().rowsUpdated().block();
        return invoiceId;
    }

    private UUID insertInvoiceForPeriod(LocalDate start, LocalDate end, BigDecimal total, String status) {
        UUID id = UUID.randomUUID();
        databaseClient.sql(
                "INSERT INTO billing.invoices " +
                "(id, customer_id, billing_period_start, billing_period_end, due_date, total_amount, status) " +
                "VALUES (:id, :cid, :start, :end, :due, :total, :status)")
                .bind("id", id).bind("cid", customerId).bind("start", start)
                .bind("end", end).bind("due", end.plusDays(15)).bind("total", total).bind("status", status)
                .fetch().rowsUpdated().block();
        return id;
    }

    private UUID insertLineItem(UUID invId, String category, BigDecimal amount) {
        UUID id = UUID.randomUUID();
        databaseClient.sql(
                "INSERT INTO billing.invoice_line_items " +
                "(id, invoice_id, category, description, amount) " +
                "VALUES (:id, :iid, :cat::billing.line_item_category, :desc, :amt)")
                .bind("id", id).bind("iid", invId).bind("cat", category)
                .bind("desc", category + " charge").bind("amt", amount)
                .fetch().rowsUpdated().block();
        return id;
    }

    private UUID insertLineItemWithUsage(UUID invId, String category, BigDecimal amount,
                                         BigDecimal usageQty, BigDecimal allowanceQty) {
        UUID id = UUID.randomUUID();
        databaseClient.sql(
                "INSERT INTO billing.invoice_line_items " +
                "(id, invoice_id, category, description, amount, usage_quantity, usage_unit, allowance_quantity) " +
                "VALUES (:id, :iid, :cat::billing.line_item_category, :desc, :amt, :uq, 'GB', :aq)")
                .bind("id", id).bind("iid", invId).bind("cat", category)
                .bind("desc", category + " charge").bind("amt", amount)
                .bind("uq", usageQty).bind("aq", allowanceQty)
                .fetch().rowsUpdated().block();
        return id;
    }

    private UUID insertLineItemAgedDays(UUID invId, int ageDays) {
        UUID id = UUID.randomUUID();
        OffsetDateTime createdAt = OffsetDateTime.now().minusDays(ageDays);
        databaseClient.sql(
                "INSERT INTO billing.invoice_line_items " +
                "(id, invoice_id, category, description, amount, created_at) " +
                "VALUES (:id, :iid, 'DATA'::billing.line_item_category, 'Data charge', 20.00, :createdAt)")
                .bind("id", id).bind("iid", invId).bind("createdAt", createdAt)
                .fetch().rowsUpdated().block();
        return id;
    }

    private void insertDispute(UUID dispInvoiceId, UUID dispLineItemId) {
        databaseClient.sql(
                "INSERT INTO billing.disputes " +
                "(id, customer_id, invoice_id, line_item_id, reason, status) " +
                "VALUES (:id, :cid, :iid, :lid, 'Existing dispute', 'OPEN')")
                .bind("id", UUID.randomUUID()).bind("cid", customerId)
                .bind("iid", dispInvoiceId).bind("lid", dispLineItemId)
                .fetch().rowsUpdated().block();
    }

    private void insertPayment(String status, BigDecimal amount, LocalDate dueDate) {
        databaseClient.sql(
                "INSERT INTO billing.payments (customer_id, status, amount, due_date) " +
                "VALUES (:cid, :status, :amount, :due)")
                .bind("cid", customerId).bind("status", status)
                .bind("amount", amount).bind("due", dueDate)
                .fetch().rowsUpdated().block();
    }

    // ── US-01: View Current Invoice ─────────────────────────────────────────

    @Given("an active customer has an invoice for the current billing cycle totalling {double}")
    public void activeCustomerWithInvoice(double total) {
        insertActiveCustomer();
        insertCurrentInvoice(BigDecimal.valueOf(total), "OPEN");
        insertLineItem(invoiceId, "PLAN_FEE", BigDecimal.valueOf(40.00));
    }

    @Given("an active customer has no invoice for the current billing cycle")
    public void activeCustomerNoInvoice() {
        insertActiveCustomer();
    }

    @Given("the customer account is suspended with an outstanding balance of {double}")
    public void suspendedCustomerWithBalance(double balance) {
        customerId = UUID.randomUUID();
        databaseClient.sql(
                "INSERT INTO billing.customers (customer_id, account_status, delinquent) " +
                "VALUES (:id, 'SUSPENDED', true)")
                .bind("id", customerId).fetch().rowsUpdated().block();
        insertCurrentInvoice(BigDecimal.valueOf(balance), "OVERDUE");
    }

    @When("the customer queries the current invoice endpoint")
    public void queryCurrentInvoice() {
        executeGet("/api/v1/billing/invoices/current?customerId=" + customerId);
    }

    @Then("the response status is {int}")
    public void responseStatusIs(int status) {
        assertThat(lastStatus).isEqualTo(status);
    }

    @And("the invoice total amount is {double}")
    public void invoiceTotalIs(double total) {
        Number actual = JsonPath.read(lastBody, "$.totalAmount");
        assertThat(actual.doubleValue()).isEqualTo(total);
    }

    @And("the invoice status is {string}")
    public void invoiceStatusIs(String status) {
        assertThat((String) JsonPath.read(lastBody, "$.status")).isEqualTo(status);
    }

    @And("the error code is {string}")
    public void errorCodeIs(String code) {
        assertThat((String) JsonPath.read(lastBody, "$.code")).isEqualTo(code);
    }

    @And("the outstanding balance is {double}")
    public void outstandingBalanceIs(double balance) {
        Number actual = JsonPath.read(lastBody, "$.outstandingBalance");
        assertThat(actual.doubleValue()).isEqualTo(balance);
    }

    // ── US-02: Understand Bill Breakdown ────────────────────────────────────

    @Given("an active customer has a data overage in the current billing cycle")
    public void activeCustomerWithDataOverage() {
        insertActiveCustomer();
        LocalDate currStart = LocalDate.now().withDayOfMonth(1);
        LocalDate currEnd = LocalDate.now().with(TemporalAdjusters.lastDayOfMonth());
        LocalDate prevStart = currStart.minusMonths(1);
        LocalDate prevEnd = prevStart.with(TemporalAdjusters.lastDayOfMonth());

        UUID currInvId = insertInvoiceForPeriod(currStart, currEnd, BigDecimal.valueOf(60.00), "OPEN");
        UUID prevInvId = insertInvoiceForPeriod(prevStart, prevEnd, BigDecimal.valueOf(45.00), "PAID");
        insertLineItemWithUsage(currInvId, "DATA", BigDecimal.valueOf(20.00),
                BigDecimal.valueOf(12.0), BigDecimal.valueOf(10.0));
        insertLineItemWithUsage(prevInvId, "DATA", BigDecimal.valueOf(5.00),
                BigDecimal.valueOf(8.0), BigDecimal.valueOf(10.0));
    }

    @Given("an active customer has a one-time charge in the current billing cycle")
    public void activeCustomerWithOneTimeCharge() {
        insertActiveCustomer();
        LocalDate currStart = LocalDate.now().withDayOfMonth(1);
        LocalDate currEnd = LocalDate.now().with(TemporalAdjusters.lastDayOfMonth());
        LocalDate prevStart = currStart.minusMonths(1);
        LocalDate prevEnd = prevStart.with(TemporalAdjusters.lastDayOfMonth());

        UUID currInvId = insertInvoiceForPeriod(currStart, currEnd, BigDecimal.valueOf(70.00), "OPEN");
        UUID prevInvId = insertInvoiceForPeriod(prevStart, prevEnd, BigDecimal.valueOf(40.00), "PAID");
        insertLineItem(currInvId, "PLAN_FEE", BigDecimal.valueOf(40.00));
        insertLineItem(currInvId, "ONE_TIME", BigDecimal.valueOf(30.00));
        insertLineItem(prevInvId, "PLAN_FEE", BigDecimal.valueOf(40.00));
    }

    @Given("an active customer has consistent plan fee charges across two billing cycles")
    public void activeCustomerWithConsistentCharges() {
        insertActiveCustomer();
        LocalDate currStart = LocalDate.now().withDayOfMonth(1);
        LocalDate currEnd = LocalDate.now().with(TemporalAdjusters.lastDayOfMonth());
        LocalDate prevStart = currStart.minusMonths(1);
        LocalDate prevEnd = prevStart.with(TemporalAdjusters.lastDayOfMonth());

        UUID currInvId = insertInvoiceForPeriod(currStart, currEnd, BigDecimal.valueOf(40.00), "OPEN");
        UUID prevInvId = insertInvoiceForPeriod(prevStart, prevEnd, BigDecimal.valueOf(40.00), "PAID");
        insertLineItem(currInvId, "PLAN_FEE", BigDecimal.valueOf(40.00));
        insertLineItem(prevInvId, "PLAN_FEE", BigDecimal.valueOf(40.00));
    }

    @When("the customer queries the invoice comparison endpoint")
    public void queryInvoiceComparison() {
        executeGet("/api/v1/billing/invoices/comparison?customerId=" + customerId);
    }

    @And("the comparison flags an overage")
    public void comparisonFlagsOverage() {
        assertThat((Boolean) JsonPath.read(lastBody, "$.hasOverage")).isTrue();
    }

    @And("the comparison flags a one-time charge")
    public void comparisonFlagsOneTimeCharge() {
        assertThat((Boolean) JsonPath.read(lastBody, "$.hasOneTimeCharge")).isTrue();
    }

    @And("the comparison shows no overage and no one-time charge")
    public void comparisonShowsNoAnomalies() {
        assertThat((Boolean) JsonPath.read(lastBody, "$.hasOverage")).isFalse();
        assertThat((Boolean) JsonPath.read(lastBody, "$.hasOneTimeCharge")).isFalse();
    }

    // ── US-03: Dispute a Charge ─────────────────────────────────────────────

    @Given("an active customer has an invoice with a recent line item")
    public void activeCustomerWithRecentLineItem() {
        insertActiveCustomer();
        insertCurrentInvoice(BigDecimal.valueOf(89.99), "OPEN");
        lineItemId = insertLineItem(invoiceId, "DATA", BigDecimal.valueOf(20.00));
    }

    @When("the customer files a dispute for that line item with reason {string}")
    public void fileDisputeForLineItem(String reason) {
        executePost("/api/v1/billing/disputes", String.format(
                "{\"customerId\":\"%s\",\"invoiceId\":\"%s\",\"lineItemId\":\"%s\",\"reason\":\"%s\"}",
                customerId, invoiceId, lineItemId, reason));
    }

    @And("the dispute reference number is returned")
    public void disputeReferenceReturned() {
        assertThat((String) JsonPath.read(lastBody, "$.disputeId")).isNotBlank();
    }

    @Given("an active customer has an open dispute for a line item")
    public void activeCustomerWithOpenDispute() {
        insertActiveCustomer();
        insertCurrentInvoice(BigDecimal.valueOf(89.99), "OPEN");
        lineItemId = insertLineItem(invoiceId, "DATA", BigDecimal.valueOf(20.00));
        insertDispute(invoiceId, lineItemId);
    }

    @When("the customer attempts to file another dispute for the same line item")
    public void fileAnotherDisputeForSameLineItem() {
        executePost("/api/v1/billing/disputes", String.format(
                "{\"customerId\":\"%s\",\"invoiceId\":\"%s\",\"lineItemId\":\"%s\",\"reason\":\"Duplicate\"}",
                customerId, invoiceId, lineItemId));
    }

    @Given("an active customer has an invoice with a line item aged {int} days")
    public void activeCustomerWithAgedLineItem(int ageDays) {
        insertActiveCustomer();
        insertCurrentInvoice(BigDecimal.valueOf(89.99), "OPEN");
        lineItemId = insertLineItemAgedDays(invoiceId, ageDays);
    }

    @When("the customer files a dispute for that aged line item with reason {string}")
    public void fileDisputeForAgedLineItem(String reason) {
        executePost("/api/v1/billing/disputes", String.format(
                "{\"customerId\":\"%s\",\"invoiceId\":\"%s\",\"lineItemId\":\"%s\",\"reason\":\"%s\"}",
                customerId, invoiceId, lineItemId, reason));
    }

    // ── US-05: Check Payment Status ─────────────────────────────────────────

    @Given("an active customer has a PAID payment on record")
    public void activeCustomerWithPaidPayment() {
        insertActiveCustomer();
        insertPayment("PAID", BigDecimal.valueOf(89.99), LocalDate.now().minusDays(5));
    }

    @Given("an active customer has a PENDING payment on record")
    public void activeCustomerWithPendingPayment() {
        insertActiveCustomer();
        insertPayment("PENDING", BigDecimal.valueOf(89.99), LocalDate.now().plusDays(5));
    }

    @Given("an active customer has an OUTSTANDING payment past its due date")
    public void activeCustomerWithOverduePayment() {
        insertActiveCustomer();
        insertPayment("OUTSTANDING", BigDecimal.valueOf(120.00), LocalDate.now().minusDays(10));
    }

    @When("the customer queries their payment status")
    public void queryPaymentStatus() {
        executeGet("/api/v1/billing/payments/status?customerId=" + customerId);
    }

    @And("the payment status is {string}")
    public void paymentStatusIs(String status) {
        assertThat((String) JsonPath.read(lastBody, "$.status")).isEqualTo(status);
    }

    @And("the payment is not overdue")
    public void paymentIsNotOverdue() {
        assertThat((Boolean) JsonPath.read(lastBody, "$.overdue")).isFalse();
    }

    @And("the payment is overdue")
    public void paymentIsOverdue() {
        assertThat((Boolean) JsonPath.read(lastBody, "$.overdue")).isTrue();
    }
}
