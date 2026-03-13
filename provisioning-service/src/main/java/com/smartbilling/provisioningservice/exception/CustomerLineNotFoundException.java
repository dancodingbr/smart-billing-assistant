package com.smartbilling.provisioningservice.exception;

import java.util.UUID;

public class CustomerLineNotFoundException extends RuntimeException {
    public CustomerLineNotFoundException(UUID customerId) {
        super("No active line found for customer: " + customerId);
    }
}
