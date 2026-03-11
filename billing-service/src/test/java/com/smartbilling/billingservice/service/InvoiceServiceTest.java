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

import java.math.BigDecimal;
import java.time.LocalDate;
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
}
