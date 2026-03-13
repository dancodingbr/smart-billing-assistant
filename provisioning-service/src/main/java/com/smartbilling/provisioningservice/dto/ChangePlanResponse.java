package com.smartbilling.provisioningservice.dto;

import java.time.LocalDate;
import java.util.UUID;

public record ChangePlanResponse(
        UUID customerId,
        UUID planId,
        String changeType,
        String status,
        LocalDate effectiveDate
) {}
