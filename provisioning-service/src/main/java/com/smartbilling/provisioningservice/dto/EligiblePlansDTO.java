package com.smartbilling.provisioningservice.dto;

import java.util.List;
import java.util.UUID;

public record EligiblePlansDTO(
        UUID customerId,
        UUID currentPlanId,
        List<PlanDTO> eligiblePlans
) {}
