package com.smartbilling.billingservice.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.LocalDate;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
        String code,
        String message,
        BigDecimal outstandingBalance,
        LocalDate expectedInvoiceDate
) {
    public static ErrorResponse suspended(String message, BigDecimal outstandingBalance) {
        return new ErrorResponse("ACCOUNT_SUSPENDED", message, outstandingBalance, null);
    }

    public static ErrorResponse noCurrentInvoice(String message, LocalDate expectedInvoiceDate) {
        return new ErrorResponse("NO_CURRENT_INVOICE", message, null, expectedInvoiceDate);
    }

    public static ErrorResponse duplicateDispute(String message) {
        return new ErrorResponse("DUPLICATE_DISPUTE", message, null, null);
    }

    public static ErrorResponse disputeWindowExpired(String message) {
        return new ErrorResponse("DISPUTE_WINDOW_EXPIRED", message, null, null);
    }
}
