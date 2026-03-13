package com.smartbilling.provisioningservice.dto;

import com.smartbilling.provisioningservice.domain.Plan;

import java.math.BigDecimal;
import java.util.UUID;

public record PlanDTO(
        UUID id,
        String name,
        Integer tier,
        BigDecimal monthlyFee,
        BigDecimal dataAllowanceGb,
        Integer voiceMinutes,
        Integer smsCount,
        String[] requiredNetworkFlags,
        String[] availableRegions
) {
    public static PlanDTO from(Plan plan) {
        return new PlanDTO(
                plan.getId(),
                plan.getName(),
                plan.getTier(),
                plan.getMonthlyFee(),
                plan.getDataAllowanceGb(),
                plan.getVoiceMinutes(),
                plan.getSmsCount(),
                plan.getRequiredNetworkFlags(),
                plan.getAvailableRegions());
    }
}
