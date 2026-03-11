package com.smartbilling.billingservice.service;

import com.smartbilling.billingservice.domain.Dispute;
import com.smartbilling.billingservice.domain.Invoice;
import com.smartbilling.billingservice.domain.InvoiceLineItem;
import com.smartbilling.billingservice.dto.DisputeDTO;
import com.smartbilling.billingservice.exception.DisputeNotFoundException;
import com.smartbilling.billingservice.exception.DisputeWindowExpiredException;
import com.smartbilling.billingservice.exception.DuplicateDisputeException;
import com.smartbilling.billingservice.repository.DisputeRepository;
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
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DisputeServiceTest {

    @Mock DisputeRepository disputeRepository;
    @Mock InvoiceLineItemRepository lineItemRepository;
    @Mock InvoiceRepository invoiceRepository;
    @InjectMocks DisputeService disputeService;

    private UUID customerId;
    private UUID invoiceId;
    private UUID lineItemId;

    @BeforeEach
    void setUp() {
        customerId = UUID.randomUUID();
        invoiceId  = UUID.randomUUID();
        lineItemId = UUID.randomUUID();
    }

    // ── fileDispute S1: Valid dispute filed ──────────────────────────────────

    @Test
    void fileDispute_S1_validDispute_returnsDisputeDTO() {
        Invoice invoice = new Invoice(invoiceId, customerId,
                LocalDate.now().withDayOfMonth(1), LocalDate.now(),
                LocalDate.now().plusDays(15), BigDecimal.valueOf(89.99), "OPEN");
        InvoiceLineItem lineItem = lineItemWithCreatedAt(invoiceId, OffsetDateTime.now().minusDays(10));
        Dispute saved = savedDispute(customerId, invoiceId, lineItemId, "OPEN");

        when(lineItemRepository.findById(lineItemId)).thenReturn(Mono.just(lineItem));
        when(invoiceRepository.findById(invoiceId)).thenReturn(Mono.just(invoice));
        when(disputeRepository.findByLineItemIdAndStatus(lineItemId, "OPEN")).thenReturn(Flux.empty());
        when(disputeRepository.save(any())).thenReturn(Mono.just(saved));

        StepVerifier.create(disputeService.fileDispute(customerId, invoiceId, lineItemId, "Charge is incorrect"))
                .assertNext(dto -> {
                    assertThat(dto.disputeId()).isEqualTo(saved.getId());
                    assertThat(dto.customerId()).isEqualTo(customerId);
                    assertThat(dto.status()).isEqualTo("OPEN");
                })
                .verifyComplete();
    }

    // ── fileDispute S2: Duplicate dispute blocked ────────────────────────────

    @Test
    void fileDispute_S2_duplicateDispute_throwsDuplicateDisputeException() {
        Invoice invoice = new Invoice(invoiceId, customerId,
                LocalDate.now().withDayOfMonth(1), LocalDate.now(),
                LocalDate.now().plusDays(15), BigDecimal.valueOf(89.99), "OPEN");
        InvoiceLineItem lineItem = lineItemWithCreatedAt(invoiceId, OffsetDateTime.now().minusDays(10));
        Dispute existing = savedDispute(customerId, invoiceId, lineItemId, "OPEN");

        when(lineItemRepository.findById(lineItemId)).thenReturn(Mono.just(lineItem));
        when(invoiceRepository.findById(invoiceId)).thenReturn(Mono.just(invoice));
        when(disputeRepository.findByLineItemIdAndStatus(lineItemId, "OPEN"))
                .thenReturn(Flux.just(existing));

        StepVerifier.create(disputeService.fileDispute(customerId, invoiceId, lineItemId, "Charge is incorrect"))
                .expectError(DuplicateDisputeException.class)
                .verify();
    }

    // ── fileDispute S3: 90-day window expired ────────────────────────────────

    @Test
    void fileDispute_S3_windowExpired_throwsDisputeWindowExpiredException() {
        Invoice invoice = new Invoice(invoiceId, customerId,
                LocalDate.now().minusMonths(4).withDayOfMonth(1),
                LocalDate.now().minusMonths(4),
                LocalDate.now().minusMonths(4).plusDays(15),
                BigDecimal.valueOf(89.99), "PAID");
        // Line item created 91 days ago — outside the 90-day window
        InvoiceLineItem lineItem = lineItemWithCreatedAt(invoiceId, OffsetDateTime.now().minusDays(91));

        when(lineItemRepository.findById(lineItemId)).thenReturn(Mono.just(lineItem));
        when(invoiceRepository.findById(invoiceId)).thenReturn(Mono.just(invoice));

        StepVerifier.create(disputeService.fileDispute(customerId, invoiceId, lineItemId, "Charge is incorrect"))
                .expectError(DisputeWindowExpiredException.class)
                .verify();
    }

    // ── getDisputeStatus: found ──────────────────────────────────────────────

    @Test
    void getDisputeStatus_found_returnsDisputeDTO() {
        UUID disputeId = UUID.randomUUID();
        Dispute dispute = savedDispute(customerId, invoiceId, lineItemId, "OPEN");

        when(disputeRepository.findById(disputeId)).thenReturn(Mono.just(dispute));

        StepVerifier.create(disputeService.getDisputeStatus(disputeId))
                .assertNext(dto -> {
                    assertThat(dto.status()).isEqualTo("OPEN");
                    assertThat(dto.customerId()).isEqualTo(customerId);
                })
                .verifyComplete();
    }

    // ── getDisputeStatus: not found ──────────────────────────────────────────

    @Test
    void getDisputeStatus_notFound_throwsDisputeNotFoundException() {
        UUID disputeId = UUID.randomUUID();

        when(disputeRepository.findById(disputeId)).thenReturn(Mono.empty());

        StepVerifier.create(disputeService.getDisputeStatus(disputeId))
                .expectError(DisputeNotFoundException.class)
                .verify();
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private InvoiceLineItem lineItemWithCreatedAt(UUID invId, OffsetDateTime createdAt) {
        InvoiceLineItem item = new InvoiceLineItem(lineItemId, invId,
                "DATA", "Data charge", BigDecimal.valueOf(20.00), null, null, null);
        // Reflectively set createdAt via the field (or use a test-specific constructor)
        try {
            var field = InvoiceLineItem.class.getDeclaredField("createdAt");
            field.setAccessible(true);
            field.set(item, createdAt);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return item;
    }

    private Dispute savedDispute(UUID cId, UUID invId, UUID liId, String status) {
        Dispute d = new Dispute(UUID.randomUUID(), cId, invId, liId, "Charge is incorrect", status);
        try {
            var filedAtField = Dispute.class.getDeclaredField("filedAt");
            filedAtField.setAccessible(true);
            filedAtField.set(d, OffsetDateTime.now());
            var createdAtField = Dispute.class.getDeclaredField("createdAt");
            createdAtField.setAccessible(true);
            createdAtField.set(d, OffsetDateTime.now());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return d;
    }
}
