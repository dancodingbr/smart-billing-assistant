package com.smartbilling.provisioningservice.exception;

import java.util.UUID;

public class PlanIneligibleException extends RuntimeException {
    public PlanIneligibleException(UUID planId, String reason) {
        super("Plan " + planId + " is not eligible for this customer: " + reason);
    }
}
