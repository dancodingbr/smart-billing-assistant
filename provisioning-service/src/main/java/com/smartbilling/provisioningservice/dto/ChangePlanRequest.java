package com.smartbilling.provisioningservice.dto;

import java.util.UUID;

public record ChangePlanRequest(UUID customerId, UUID planId) {}
