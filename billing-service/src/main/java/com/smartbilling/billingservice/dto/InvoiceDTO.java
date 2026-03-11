package com.smartbilling.billingservice.dto;

import com.smartbilling.billingservice.domain.Invoice;
import com.smartbilling.billingservice.domain.InvoiceLineItem;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Schema(description = "Current invoice with line-item breakdown")
public record InvoiceDTO(
        @Schema(description = "Invoice ID") UUID invoiceId,
        @Schema(description = "Customer ID") UUID customerId,
        @Schema(description = "Start of billing period") LocalDate billingPeriodStart,
        @Schema(description = "End of billing period") LocalDate billingPeriodEnd,
        @Schema(description = "Payment due date") LocalDate dueDate,
        @Schema(description = "Total amount due") BigDecimal totalAmount,
        @Schema(description = "Invoice status: OPEN, PAID, OVERDUE") String status,
        @Schema(description = "Line items grouped by category") List<LineItemDTO> lineItems
) {
    public static InvoiceDTO from(Invoice invoice, List<InvoiceLineItem> items) {
        return new InvoiceDTO(
                invoice.getId(),
                invoice.getCustomerId(),
                invoice.getBillingPeriodStart(),
                invoice.getBillingPeriodEnd(),
                invoice.getDueDate(),
                invoice.getTotalAmount(),
                invoice.getStatus(),
                items.stream().map(LineItemDTO::from).toList()
        );
    }
}
