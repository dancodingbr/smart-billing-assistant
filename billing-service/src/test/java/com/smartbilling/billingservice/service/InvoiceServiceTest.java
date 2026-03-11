package com.smartbilling.billingservice.service;

import com.smartbilling.billingservice.domain.Customer;
import com.smartbilling.billingservice.domain.Invoice;
import com.smartbilling.billingservice.domain.InvoiceLineItem;
import com.smartbilling.billingservice.dto.InvoiceDTO;
import com.smartbilling.billingservice.exception.AccountSuspendedException;
import com.smartbilling.billingservice.exception.CustomerNotFoundException;
import com.smartbilling.billingservice.exception.NoCurrentInvoiceException;
import com.smartbilling.billingservice.repository.CustomerRepository;
import com.smartbilling.billingservice.repository.InvoiceLineItemRepository;
import com.smartbilling.billingservice.repository.InvoiceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import com.smartbilling.billingservice.dto.InvoiceComparisonDTO;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvoiceServiceTest {

    @Mock CustomerRepository customerRepository;
    @Mock InvoiceRepository invoiceRepository;
    @Mock InvoiceLineItemRepository lineItemRepository;
    @InjectMocks InvoiceService invoiceService;

    private UUID customerId;
    private UUID invoiceId;

    @BeforeEach
    void setUp() {
        customerId = UUID.randomUUID();
        invoiceId = UUID.randomUUID();
    }

    // ── S1: Invoice found ────────────────────────────────────────────────────

    @Test
    void getCurrentInvoice_S1_activeCustomerWithInvoice_returnsInvoiceDTO() {
        Customer customer = new Customer(customerId, "ACTIVE", false);
        Invoice invoice = new Invoice(invoiceId, customerId,
                LocalDate.now().withDayOfMonth(1), LocalDate.now(),
                LocalDate.now().plusDays(15), BigDecimal.valueOf(89.99), "OPEN");
        InvoiceLineItem lineItem = new InvoiceLineItem(UUID.randomUUID(), invoiceId,
                "PLAN_FEE", "Standard Plan", BigDecimal.valueOf(40.00), null, null, null);

        when(customerRepository.findById(customerId)).thenReturn(Mono.just(customer));
        when(invoiceRepository.findLatestByCustomerId(customerId)).thenReturn(Mono.just(invoice));
        when(lineItemRepository.findByInvoiceId(invoiceId)).thenReturn(Flux.just(lineItem));

        StepVerifier.create(invoiceService.getCurrentInvoice(customerId))
                .assertNext(dto -> {
                    assertThat(dto.invoiceId()).isEqualTo(invoiceId);
                    assertThat(dto.totalAmount()).isEqualByComparingTo(BigDecimal.valueOf(89.99));
                    assertThat(dto.status()).isEqualTo("OPEN");
                    assertThat(dto.lineItems()).hasSize(1);
                    assertThat(dto.lineItems().get(0).category()).isEqualTo("PLAN_FEE");
                })
                .verifyComplete();
    }

    // ── S2: No invoice for current cycle ─────────────────────────────────────

    @Test
    void getCurrentInvoice_S2_activeCustomerNoInvoice_throwsNoCurrentInvoiceException() {
        Customer customer = new Customer(customerId, "ACTIVE", false);

        when(customerRepository.findById(customerId)).thenReturn(Mono.just(customer));
        when(invoiceRepository.findLatestByCustomerId(customerId)).thenReturn(Mono.empty());

        StepVerifier.create(invoiceService.getCurrentInvoice(customerId))
                .expectError(NoCurrentInvoiceException.class)
                .verify();
    }

    // ── S3: Account suspended ────────────────────────────────────────────────

    @Test
    void getCurrentInvoice_S3_suspendedAccount_throwsAccountSuspendedException() {
        Customer customer = new Customer(customerId, "SUSPENDED", false);
        Invoice invoice = new Invoice(invoiceId, customerId,
                LocalDate.now().withDayOfMonth(1), LocalDate.now(),
                LocalDate.now().plusDays(15), BigDecimal.valueOf(120.00), "OVERDUE");

        when(customerRepository.findById(customerId)).thenReturn(Mono.just(customer));
        when(invoiceRepository.findLatestByCustomerId(customerId)).thenReturn(Mono.just(invoice));

        StepVerifier.create(invoiceService.getCurrentInvoice(customerId))
                .expectErrorSatisfies(err -> {
                    assertThat(err).isInstanceOf(AccountSuspendedException.class);
                    AccountSuspendedException ex = (AccountSuspendedException) err;
                    assertThat(ex.getOutstandingBalance()).isEqualByComparingTo(BigDecimal.valueOf(120.00));
                })
                .verify();
    }

    @Test
    void getCurrentInvoice_S3_suspendedAccountNoInvoice_throwsAccountSuspendedWithZeroBalance() {
        Customer customer = new Customer(customerId, "SUSPENDED", false);

        when(customerRepository.findById(customerId)).thenReturn(Mono.just(customer));
        when(invoiceRepository.findLatestByCustomerId(customerId)).thenReturn(Mono.empty());

        StepVerifier.create(invoiceService.getCurrentInvoice(customerId))
                .expectErrorSatisfies(err -> {
                    assertThat(err).isInstanceOf(AccountSuspendedException.class);
                    AccountSuspendedException ex = (AccountSuspendedException) err;
                    assertThat(ex.getOutstandingBalance()).isEqualByComparingTo(BigDecimal.ZERO);
                })
                .verify();
    }

    @Test
    void getCurrentInvoice_unknownCustomer_throwsCustomerNotFoundException() {
        when(customerRepository.findById(customerId)).thenReturn(Mono.empty());

        StepVerifier.create(invoiceService.getCurrentInvoice(customerId))
                .expectError(CustomerNotFoundException.class)
                .verify();
    }

    // ── getInvoiceComparison S1: Overage detected ─────────────────────────────

    @Test
    void getInvoiceComparison_S1_overageDetected_flagsOverage() {
        UUID prevInvoiceId = UUID.randomUUID();
        Customer customer = new Customer(customerId, "ACTIVE", false);
        Invoice currentInv = new Invoice(invoiceId, customerId,
                LocalDate.now().withDayOfMonth(1),
                LocalDate.now().with(TemporalAdjusters.lastDayOfMonth()),
                LocalDate.now().with(TemporalAdjusters.lastDayOfMonth()).plusDays(15),
                BigDecimal.valueOf(60.00), "OPEN");
        Invoice prevInv = new Invoice(prevInvoiceId, customerId,
                LocalDate.now().minusMonths(1).withDayOfMonth(1),
                LocalDate.now().minusMonths(1).with(TemporalAdjusters.lastDayOfMonth()),
                LocalDate.now().minusMonths(1).with(TemporalAdjusters.lastDayOfMonth()).plusDays(15),
                BigDecimal.valueOf(45.00), "PAID");

        // Current: DATA with overage (12 GB used, 10 GB allowance)
        InvoiceLineItem currentData = new InvoiceLineItem(UUID.randomUUID(), invoiceId,
                "DATA", "Data overage", BigDecimal.valueOf(20.00),
                BigDecimal.valueOf(12.0), "GB", BigDecimal.valueOf(10.0));
        // Previous: DATA within allowance
        InvoiceLineItem prevData = new InvoiceLineItem(UUID.randomUUID(), prevInvoiceId,
                "DATA", "Data usage", BigDecimal.valueOf(5.00),
                BigDecimal.valueOf(8.0), "GB", BigDecimal.valueOf(10.0));

        when(customerRepository.findById(customerId)).thenReturn(Mono.just(customer));
        when(invoiceRepository.findTwoMostRecentByCustomerId(customerId))
                .thenReturn(Flux.just(currentInv, prevInv));
        when(lineItemRepository.findByInvoiceId(invoiceId)).thenReturn(Flux.just(currentData));
        when(lineItemRepository.findByInvoiceId(prevInvoiceId)).thenReturn(Flux.just(prevData));

        StepVerifier.create(invoiceService.getInvoiceComparison(customerId))
                .assertNext(dto -> {
                    assertThat(dto.hasOverage()).isTrue();
                    assertThat(dto.hasOneTimeCharge()).isFalse();
                    assertThat(dto.currentInvoice().invoiceId()).isEqualTo(invoiceId);
                    assertThat(dto.previousInvoice()).isNotNull();
                    assertThat(dto.categoryDeltas()).hasSize(1);
                    assertThat(dto.categoryDeltas().get(0).category()).isEqualTo("DATA");
                    assertThat(dto.categoryDeltas().get(0).delta())
                            .isEqualByComparingTo(BigDecimal.valueOf(15.00));
                })
                .verifyComplete();
    }

    // ── getInvoiceComparison S2: One-time charge detected ─────────────────────

    @Test
    void getInvoiceComparison_S2_oneTimeChargeDetected_flagsOneTimeCharge() {
        UUID prevInvoiceId = UUID.randomUUID();
        Customer customer = new Customer(customerId, "ACTIVE", false);
        Invoice currentInv = new Invoice(invoiceId, customerId,
                LocalDate.now().withDayOfMonth(1),
                LocalDate.now().with(TemporalAdjusters.lastDayOfMonth()),
                LocalDate.now().with(TemporalAdjusters.lastDayOfMonth()).plusDays(15),
                BigDecimal.valueOf(70.00), "OPEN");
        Invoice prevInv = new Invoice(prevInvoiceId, customerId,
                LocalDate.now().minusMonths(1).withDayOfMonth(1),
                LocalDate.now().minusMonths(1).with(TemporalAdjusters.lastDayOfMonth()),
                LocalDate.now().minusMonths(1).with(TemporalAdjusters.lastDayOfMonth()).plusDays(15),
                BigDecimal.valueOf(40.00), "PAID");

        InvoiceLineItem planFee = new InvoiceLineItem(UUID.randomUUID(), invoiceId,
                "PLAN_FEE", "Standard Plan", BigDecimal.valueOf(40.00), null, null, null);
        InvoiceLineItem oneTime = new InvoiceLineItem(UUID.randomUUID(), invoiceId,
                "ONE_TIME", "Device activation fee", BigDecimal.valueOf(30.00), null, null, null);
        InvoiceLineItem prevPlanFee = new InvoiceLineItem(UUID.randomUUID(), prevInvoiceId,
                "PLAN_FEE", "Standard Plan", BigDecimal.valueOf(40.00), null, null, null);

        when(customerRepository.findById(customerId)).thenReturn(Mono.just(customer));
        when(invoiceRepository.findTwoMostRecentByCustomerId(customerId))
                .thenReturn(Flux.just(currentInv, prevInv));
        when(lineItemRepository.findByInvoiceId(invoiceId)).thenReturn(Flux.just(planFee, oneTime));
        when(lineItemRepository.findByInvoiceId(prevInvoiceId)).thenReturn(Flux.just(prevPlanFee));

        StepVerifier.create(invoiceService.getInvoiceComparison(customerId))
                .assertNext(dto -> {
                    assertThat(dto.hasOverage()).isFalse();
                    assertThat(dto.hasOneTimeCharge()).isTrue();
                    assertThat(dto.categoryDeltas()).hasSize(2);
                })
                .verifyComplete();
    }

    // ── getInvoiceComparison S3: No anomaly ───────────────────────────────────

    @Test
    void getInvoiceComparison_S3_noAnomaly_noFlags() {
        UUID prevInvoiceId = UUID.randomUUID();
        Customer customer = new Customer(customerId, "ACTIVE", false);
        Invoice currentInv = new Invoice(invoiceId, customerId,
                LocalDate.now().withDayOfMonth(1),
                LocalDate.now().with(TemporalAdjusters.lastDayOfMonth()),
                LocalDate.now().with(TemporalAdjusters.lastDayOfMonth()).plusDays(15),
                BigDecimal.valueOf(40.00), "OPEN");
        Invoice prevInv = new Invoice(prevInvoiceId, customerId,
                LocalDate.now().minusMonths(1).withDayOfMonth(1),
                LocalDate.now().minusMonths(1).with(TemporalAdjusters.lastDayOfMonth()),
                LocalDate.now().minusMonths(1).with(TemporalAdjusters.lastDayOfMonth()).plusDays(15),
                BigDecimal.valueOf(40.00), "PAID");

        InvoiceLineItem planFee = new InvoiceLineItem(UUID.randomUUID(), invoiceId,
                "PLAN_FEE", "Standard Plan", BigDecimal.valueOf(40.00), null, null, null);
        InvoiceLineItem prevPlanFee = new InvoiceLineItem(UUID.randomUUID(), prevInvoiceId,
                "PLAN_FEE", "Standard Plan", BigDecimal.valueOf(40.00), null, null, null);

        when(customerRepository.findById(customerId)).thenReturn(Mono.just(customer));
        when(invoiceRepository.findTwoMostRecentByCustomerId(customerId))
                .thenReturn(Flux.just(currentInv, prevInv));
        when(lineItemRepository.findByInvoiceId(invoiceId)).thenReturn(Flux.just(planFee));
        when(lineItemRepository.findByInvoiceId(prevInvoiceId)).thenReturn(Flux.just(prevPlanFee));

        StepVerifier.create(invoiceService.getInvoiceComparison(customerId))
                .assertNext(dto -> {
                    assertThat(dto.hasOverage()).isFalse();
                    assertThat(dto.hasOneTimeCharge()).isFalse();
                    assertThat(dto.categoryDeltas()).hasSize(1);
                    assertThat(dto.categoryDeltas().get(0).delta())
                            .isEqualByComparingTo(BigDecimal.ZERO);
                })
                .verifyComplete();
    }
}
