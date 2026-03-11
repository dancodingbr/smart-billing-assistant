package com.smartbilling.billingservice.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.smartbilling.billingservice.domain.Dispute;

import java.time.OffsetDateTime;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record DisputeDTO(
        UUID disputeId,
        UUID customerId,
        UUID invoiceId,
        UUID lineItemId,
        String reason,
        String status,
        OffsetDateTime filedAt,
        OffsetDateTime resolvedAt
) {
    public static DisputeDTO from(Dispute dispute) {
        return new DisputeDTO(
                dispute.getId(),
                dispute.getCustomerId(),
                dispute.getInvoiceId(),
                dispute.getLineItemId(),
                dispute.getReason(),
                dispute.getStatus(),
                dispute.getFiledAt(),
                dispute.getResolvedAt()
        );
    }
}
