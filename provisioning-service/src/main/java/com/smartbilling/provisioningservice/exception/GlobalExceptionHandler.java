package com.smartbilling.provisioningservice.exception;

import com.smartbilling.provisioningservice.dto.ErrorResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(CustomerLineNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleCustomerLineNotFound(CustomerLineNotFoundException ex) {
        return ResponseEntity.status(404)
                .body(ErrorResponse.customerLineNotFound(ex.getMessage()));
    }

    @ExceptionHandler(PlanNotFoundException.class)
    public ResponseEntity<ErrorResponse> handlePlanNotFound(PlanNotFoundException ex) {
        return ResponseEntity.status(404)
                .body(ErrorResponse.planNotFound(ex.getMessage()));
    }

    @ExceptionHandler(DelinquencyBlockException.class)
    public ResponseEntity<ErrorResponse> handleDelinquencyBlock(DelinquencyBlockException ex) {
        return ResponseEntity.status(422)
                .body(ErrorResponse.delinquencyBlock(ex.getMessage()));
    }

    @ExceptionHandler(PlanIneligibleException.class)
    public ResponseEntity<ErrorResponse> handlePlanIneligible(PlanIneligibleException ex) {
        return ResponseEntity.status(422)
                .body(ErrorResponse.planIneligible(ex.getMessage()));
    }
}
