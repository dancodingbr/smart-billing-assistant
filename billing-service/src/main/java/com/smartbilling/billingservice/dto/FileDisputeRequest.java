package com.smartbilling.billingservice.dto;

import java.util.UUID;

public record FileDisputeRequest(
        UUID customerId,
        UUID invoiceId,
        UUID lineItemId,
        String reason
) {}
