package com.smartbilling.billingservice.dto;

import com.smartbilling.billingservice.domain.InvoiceLineItem;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "A single line item on an invoice")
public record LineItemDTO(
        @Schema(description = "Line item ID") UUID id,
        @Schema(description = "Category of charge") String category,
        @Schema(description = "Human-readable description") String description,
        @Schema(description = "Charge amount") BigDecimal amount,
        @Schema(description = "Actual usage quantity (null if not usage-based)") BigDecimal usageQuantity,
        @Schema(description = "Unit of usage (e.g. GB, MIN)") String usageUnit,
        @Schema(description = "Included allowance (null if unlimited)") BigDecimal allowanceQuantity
) {
    public static LineItemDTO from(InvoiceLineItem item) {
        return new LineItemDTO(
                item.getId(),
                item.getCategory(),
                item.getDescription(),
                item.getAmount(),
                item.getUsageQuantity(),
                item.getUsageUnit(),
                item.getAllowanceQuantity()
        );
    }
}
