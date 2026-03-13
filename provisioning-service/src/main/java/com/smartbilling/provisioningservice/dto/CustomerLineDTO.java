package com.smartbilling.provisioningservice.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record CustomerLineDTO(
        UUID customerId,
        UUID currentPlanId,
        String currentPlanName,
        String[] networkFlags,
        String region,
        PlanChangeDTO scheduledChange
) {}
