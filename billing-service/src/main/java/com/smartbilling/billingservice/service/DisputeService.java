package com.smartbilling.billingservice.service;

import com.smartbilling.billingservice.domain.Dispute;
import com.smartbilling.billingservice.dto.DisputeDTO;
import com.smartbilling.billingservice.exception.DisputeNotFoundException;
import com.smartbilling.billingservice.exception.DisputeWindowExpiredException;
import com.smartbilling.billingservice.exception.DuplicateDisputeException;
import com.smartbilling.billingservice.repository.DisputeRepository;
import com.smartbilling.billingservice.repository.InvoiceLineItemRepository;
import com.smartbilling.billingservice.repository.InvoiceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class DisputeService {

    private static final Logger log = LoggerFactory.getLogger(DisputeService.class);
    private static final int DISPUTE_WINDOW_DAYS = 90;

    private final DisputeRepository disputeRepository;
    private final InvoiceLineItemRepository lineItemRepository;
    private final InvoiceRepository invoiceRepository;

    public DisputeService(DisputeRepository disputeRepository,
                          InvoiceLineItemRepository lineItemRepository,
                          InvoiceRepository invoiceRepository) {
        this.disputeRepository = disputeRepository;
        this.lineItemRepository = lineItemRepository;
        this.invoiceRepository = invoiceRepository;
    }

    /**
     * File a new dispute for a line item.
     *
     * @throws DisputeWindowExpiredException if the line item is older than 90 days (US-03:S3)
     * @throws DuplicateDisputeException     if an open dispute already exists for this line item (US-03:S2)
     */
    public Mono<DisputeDTO> fileDispute(UUID customerId, UUID invoiceId,
                                        UUID lineItemId, String reason) {
        return lineItemRepository.findById(lineItemId)
                .doOnSubscribe(ignored -> log.info("Filing dispute"))
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Line item not found: " + lineItemId)))
                .flatMap(lineItem -> invoiceRepository.findById(invoiceId)
                        .switchIfEmpty(Mono.error(new IllegalArgumentException("Invoice not found: " + invoiceId)))
                        .flatMap(invoice -> {
                            // S3: 90-day window check based on line item creation date
                            OffsetDateTime cutoff = OffsetDateTime.now().minusDays(DISPUTE_WINDOW_DAYS);
                            if (lineItem.getCreatedAt() != null && lineItem.getCreatedAt().isBefore(cutoff)) {
                                return Mono.error(new DisputeWindowExpiredException(lineItemId));
                            }
                            // S2: duplicate detection — block if an OPEN dispute already exists
                            return disputeRepository.findByLineItemIdAndStatus(lineItemId, "OPEN")
                                    .hasElements()
                                    .flatMap(hasDuplicate -> {
                                        if (hasDuplicate) {
                                            return Mono.error(new DuplicateDisputeException(lineItemId));
                                        }
                                        // id=null → Spring Data R2DBC treats as new → INSERT
                                        // The DB generates the UUID via DEFAULT gen_random_uuid()
                                        Dispute dispute = new Dispute(
                                                null,
                                                customerId,
                                                invoiceId,
                                                lineItemId,
                                                reason,
                                                "OPEN"
                                        );
                                        return disputeRepository.save(dispute)
                                                .map(DisputeDTO::from);
                                    });
                        }));
    }

    /**
     * Return the current status of a dispute by ID.
     *
     * @throws DisputeNotFoundException if the dispute does not exist
     */
    public Mono<DisputeDTO> getDisputeStatus(UUID disputeId) {
        return disputeRepository.findById(disputeId)
                .doOnSubscribe(ignored -> log.info("Fetching dispute status"))
                .switchIfEmpty(Mono.error(new DisputeNotFoundException(disputeId)))
                .map(DisputeDTO::from);
    }
}
