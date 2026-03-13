package com.smartbilling.billingservice.service;

import com.smartbilling.billingservice.domain.Customer;
import com.smartbilling.billingservice.domain.Payment;
import com.smartbilling.billingservice.dto.PaymentDTO;
import com.smartbilling.billingservice.exception.CustomerNotFoundException;
import com.smartbilling.billingservice.exception.PaymentNotFoundException;
import com.smartbilling.billingservice.repository.CustomerRepository;
import com.smartbilling.billingservice.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock CustomerRepository customerRepository;
    @Mock PaymentRepository paymentRepository;
    @InjectMocks PaymentService paymentService;

    private UUID customerId;

    @BeforeEach
    void setUp() {
        customerId = UUID.randomUUID();
    }

    // ── S1: PAID status ────────────────────────────────────────────────────────

    @Test
    void getPaymentStatus_S1_paid_returnsPaidDTO() {
        Customer customer = new Customer(customerId, "ACTIVE", false);
        Payment payment = paymentWithTimestamp(customerId, "PAID",
                BigDecimal.valueOf(89.99), LocalDate.now().minusDays(5));

        when(customerRepository.findById(customerId)).thenReturn(Mono.just(customer));
        when(paymentRepository.findLatestByCustomerId(customerId)).thenReturn(Mono.just(payment));

        StepVerifier.create(paymentService.getPaymentStatus(customerId))
                .assertNext(dto -> {
                    assertThat(dto.status()).isEqualTo("PAID");
                    assertThat(dto.customerId()).isEqualTo(customerId);
                    assertThat(dto.overdue()).isFalse();
                    assertThat(dto.lastUpdatedAt()).isNotNull();
                })
                .verifyComplete();
    }

    // ── S2: PENDING status ─────────────────────────────────────────────────────

    @Test
    void getPaymentStatus_S2_pending_returnsPendingDTO() {
        Customer customer = new Customer(customerId, "ACTIVE", false);
        Payment payment = paymentWithTimestamp(customerId, "PENDING",
                BigDecimal.valueOf(89.99), LocalDate.now().plusDays(5));

        when(customerRepository.findById(customerId)).thenReturn(Mono.just(customer));
        when(paymentRepository.findLatestByCustomerId(customerId)).thenReturn(Mono.just(payment));

        StepVerifier.create(paymentService.getPaymentStatus(customerId))
                .assertNext(dto -> {
                    assertThat(dto.status()).isEqualTo("PENDING");
                    assertThat(dto.overdue()).isFalse();
                })
                .verifyComplete();
    }

    // ── S3: OUTSTANDING overdue warning ───────────────────────────────────────

    @Test
    void getPaymentStatus_S3_outstandingPastDue_returnsOverdueTrue() {
        Customer customer = new Customer(customerId, "ACTIVE", false);
        // due_date is in the past → overdue
        Payment payment = paymentWithTimestamp(customerId, "OUTSTANDING",
                BigDecimal.valueOf(120.00), LocalDate.now().minusDays(10));

        when(customerRepository.findById(customerId)).thenReturn(Mono.just(customer));
        when(paymentRepository.findLatestByCustomerId(customerId)).thenReturn(Mono.just(payment));

        StepVerifier.create(paymentService.getPaymentStatus(customerId))
                .assertNext(dto -> {
                    assertThat(dto.status()).isEqualTo("OUTSTANDING");
                    assertThat(dto.overdue()).isTrue();
                    assertThat(dto.amount()).isEqualByComparingTo(BigDecimal.valueOf(120.00));
                })
                .verifyComplete();
    }

    // ── OUTSTANDING but not yet overdue (due date in the future) ──────────────

    @Test
    void getPaymentStatus_outstandingFutureDue_returnsOverdueFalse() {
        Customer customer = new Customer(customerId, "ACTIVE", false);
        Payment payment = paymentWithTimestamp(customerId, "OUTSTANDING",
                BigDecimal.valueOf(89.99), LocalDate.now().plusDays(3));

        when(customerRepository.findById(customerId)).thenReturn(Mono.just(customer));
        when(paymentRepository.findLatestByCustomerId(customerId)).thenReturn(Mono.just(payment));

        StepVerifier.create(paymentService.getPaymentStatus(customerId))
                .assertNext(dto -> {
                    assertThat(dto.status()).isEqualTo("OUTSTANDING");
                    assertThat(dto.overdue()).isFalse();
                })
                .verifyComplete();
    }

    // ── No payment record found ────────────────────────────────────────────────

    @Test
    void getPaymentStatus_noPayment_throwsPaymentNotFoundException() {
        Customer customer = new Customer(customerId, "ACTIVE", false);

        when(customerRepository.findById(customerId)).thenReturn(Mono.just(customer));
        when(paymentRepository.findLatestByCustomerId(customerId)).thenReturn(Mono.empty());

        StepVerifier.create(paymentService.getPaymentStatus(customerId))
                .expectError(PaymentNotFoundException.class)
                .verify();
    }

    // ── Unknown customer ──────────────────────────────────────────────────────

    @Test
    void getPaymentStatus_unknownCustomer_throwsCustomerNotFoundException() {
        when(customerRepository.findById(customerId)).thenReturn(Mono.empty());

        StepVerifier.create(paymentService.getPaymentStatus(customerId))
                .expectError(CustomerNotFoundException.class)
                .verify();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Payment paymentWithTimestamp(UUID custId, String status,
                                         BigDecimal amount, LocalDate dueDate) {
        Payment p = new Payment(UUID.randomUUID(), custId, null, status, amount, dueDate);
        try {
            var lastUpdatedField = Payment.class.getDeclaredField("lastUpdatedAt");
            lastUpdatedField.setAccessible(true);
            lastUpdatedField.set(p, OffsetDateTime.now());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return p;
    }
}
