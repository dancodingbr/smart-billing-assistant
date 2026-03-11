package com.smartbilling.billingservice.exception;

import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;

public class NoCurrentInvoiceException extends RuntimeException {

    private final LocalDate expectedInvoiceDate;

    public NoCurrentInvoiceException(UUID customerId) {
        super("No invoice found for customer " + customerId + " in the current billing cycle.");
        // Expected invoice date: first day of next month
        this.expectedInvoiceDate = LocalDate.now().with(TemporalAdjusters.firstDayOfNextMonth());
    }

    public LocalDate getExpectedInvoiceDate() {
        return expectedInvoiceDate;
    }
}
