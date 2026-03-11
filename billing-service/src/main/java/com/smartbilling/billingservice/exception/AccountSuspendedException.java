package com.smartbilling.billingservice.exception;

import java.math.BigDecimal;
import java.util.UUID;

public class AccountSuspendedException extends RuntimeException {

    private final BigDecimal outstandingBalance;

    public AccountSuspendedException(UUID customerId, BigDecimal outstandingBalance) {
        super("Account " + customerId + " is suspended. Billing queries require human agent assistance.");
        this.outstandingBalance = outstandingBalance;
    }

    public BigDecimal getOutstandingBalance() {
        return outstandingBalance;
    }
}
