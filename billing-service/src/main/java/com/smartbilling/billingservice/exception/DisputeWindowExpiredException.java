package com.smartbilling.billingservice.exception;

import java.util.UUID;

public class DisputeWindowExpiredException extends RuntimeException {

    private final UUID lineItemId;

    public DisputeWindowExpiredException(UUID lineItemId) {
        super("Dispute window has expired (90 days) for line item: " + lineItemId);
        this.lineItemId = lineItemId;
    }

    public UUID getLineItemId() { return lineItemId; }
}
