package com.smartbilling.billingservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Per-category amount comparison between current and previous billing cycle")
public record CategoryDeltaDTO(
        @Schema(description = "Charge category (PLAN_FEE, DATA, VOICE, SMS, TAX, ONE_TIME)") String category,
        @Schema(description = "Total amount for this category in the current cycle") BigDecimal currentAmount,
        @Schema(description = "Total amount for this category in the previous cycle (null if no prior invoice)") BigDecimal previousAmount,
        @Schema(description = "Difference: currentAmount minus previousAmount (positive = increase)") BigDecimal delta) {}
