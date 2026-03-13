package com.smartbilling.billingservice.exception;

import java.util.UUID;

public class PaymentNotFoundException extends RuntimeException {

    private final UUID customerId;

    public PaymentNotFoundException(UUID customerId) {
        super("No payment record found for customer: " + customerId);
        this.customerId = customerId;
    }

    public UUID getCustomerId() { return customerId; }
}
