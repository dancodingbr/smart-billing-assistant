package com.smartbilling.billingservice.exception;

import java.util.UUID;

public class DisputeNotFoundException extends RuntimeException {

    public DisputeNotFoundException(UUID disputeId) {
        super("Dispute not found: " + disputeId);
    }
}
