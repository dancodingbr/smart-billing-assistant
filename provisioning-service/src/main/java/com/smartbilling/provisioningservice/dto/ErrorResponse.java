package com.smartbilling.provisioningservice.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(String code, String message) {

    public static ErrorResponse customerLineNotFound(String message) {
        return new ErrorResponse("CUSTOMER_LINE_NOT_FOUND", message);
    }

    public static ErrorResponse planNotFound(String message) {
        return new ErrorResponse("PLAN_NOT_FOUND", message);
    }

    public static ErrorResponse delinquencyBlock(String message) {
        return new ErrorResponse("DELINQUENCY_BLOCK", message);
    }

    public static ErrorResponse planIneligible(String message) {
        return new ErrorResponse("PLAN_INELIGIBLE", message);
    }
}
