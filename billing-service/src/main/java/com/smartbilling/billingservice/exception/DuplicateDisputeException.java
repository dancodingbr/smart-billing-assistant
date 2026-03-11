package com.smartbilling.billingservice.exception;

import java.util.UUID;

public class DuplicateDisputeException extends RuntimeException {

    private final UUID lineItemId;

    public DuplicateDisputeException(UUID lineItemId) {
        super("An open dispute already exists for line item: " + lineItemId);
        this.lineItemId = lineItemId;
    }

    public UUID getLineItemId() { return lineItemId; }
}
