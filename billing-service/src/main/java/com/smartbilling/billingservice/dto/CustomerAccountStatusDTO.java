package com.smartbilling.billingservice.dto;

import java.util.UUID;

public record CustomerAccountStatusDTO(
        UUID customerId,
        String accountStatus,
        Boolean delinquent
) {}
