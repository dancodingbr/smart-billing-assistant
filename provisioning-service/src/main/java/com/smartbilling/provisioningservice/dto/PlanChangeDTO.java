package com.smartbilling.provisioningservice.dto;

import com.smartbilling.provisioningservice.domain.PlanChange;

import java.time.LocalDate;
import java.util.UUID;

public record PlanChangeDTO(
        UUID id,
        UUID fromPlanId,
        UUID toPlanId,
        String changeType,
        String status,
        LocalDate effectiveDate
) {
    public static PlanChangeDTO from(PlanChange pc) {
        return new PlanChangeDTO(
                pc.getId(),
                pc.getFromPlanId(),
                pc.getToPlanId(),
                pc.getChangeType(),
                pc.getStatus(),
                pc.getEffectiveDate());
    }
}
