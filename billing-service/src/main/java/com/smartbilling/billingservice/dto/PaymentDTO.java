package com.smartbilling.billingservice.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.smartbilling.billingservice.domain.Payment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record PaymentDTO(
        UUID paymentId,
        UUID customerId,
        UUID invoiceId,
        String status,
        BigDecimal amount,
        LocalDate dueDate,
        OffsetDateTime paidAt,
        OffsetDateTime lastUpdatedAt,
        boolean overdue
) {
    public static PaymentDTO from(Payment payment) {
        boolean overdue = "OUTSTANDING".equals(payment.getStatus())
                && payment.getDueDate() != null
                && payment.getDueDate().isBefore(java.time.LocalDate.now());
        return new PaymentDTO(
                payment.getId(),
                payment.getCustomerId(),
                payment.getInvoiceId(),
                payment.getStatus(),
                payment.getAmount(),
                payment.getDueDate(),
                payment.getPaidAt(),
                payment.getLastUpdatedAt(),
                overdue
        );
    }
}
