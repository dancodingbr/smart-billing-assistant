package com.smartbilling.provisioningservice.exception;

import java.util.UUID;

public class DelinquencyBlockException extends RuntimeException {
    public DelinquencyBlockException(UUID customerId) {
        super("Plan change blocked: account " + customerId +
              " has an outstanding balance. Please clear the balance before changing plans.");
    }
}
