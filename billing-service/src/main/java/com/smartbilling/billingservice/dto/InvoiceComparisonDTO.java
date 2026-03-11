package com.smartbilling.billingservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "Invoice cycle comparison with per-category deltas and anomaly flags")
public record InvoiceComparisonDTO(
        @Schema(description = "Customer ID") UUID customerId,
        @Schema(description = "Current cycle invoice with line items") InvoiceDTO currentInvoice,
        @Schema(description = "Previous cycle invoice (null if no prior cycle exists)") InvoiceDTO previousInvoice,
        @Schema(description = "Per-category amount deltas between current and previous cycle") List<CategoryDeltaDTO> categoryDeltas,
        @Schema(description = "True if any usage category exceeded its included plan allowance") boolean hasOverage,
        @Schema(description = "True if any ONE_TIME charge appears on the current invoice") boolean hasOneTimeCharge) {}
