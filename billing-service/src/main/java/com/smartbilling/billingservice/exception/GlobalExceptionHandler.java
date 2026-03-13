package com.smartbilling.billingservice.exception;

import com.smartbilling.billingservice.dto.ErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(AccountSuspendedException.class)
    public ResponseEntity<ErrorResponse> handleAccountSuspended(AccountSuspendedException ex) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(ErrorResponse.suspended(ex.getMessage(), ex.getOutstandingBalance()));
    }

    @ExceptionHandler(NoCurrentInvoiceException.class)
    public ResponseEntity<ErrorResponse> handleNoCurrentInvoice(NoCurrentInvoiceException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorResponse.noCurrentInvoice(ex.getMessage(), ex.getExpectedInvoiceDate()));
    }

    @ExceptionHandler(CustomerNotFoundException.class)
    public ResponseEntity<Void> handleCustomerNotFound(CustomerNotFoundException ex) {
        return ResponseEntity.notFound().build();
    }

    @ExceptionHandler(DisputeNotFoundException.class)
    public ResponseEntity<Void> handleDisputeNotFound(DisputeNotFoundException ex) {
        return ResponseEntity.notFound().build();
    }

    @ExceptionHandler(DuplicateDisputeException.class)
    public ResponseEntity<ErrorResponse> handleDuplicateDispute(DuplicateDisputeException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorResponse.duplicateDispute(ex.getMessage()));
    }

    @ExceptionHandler(DisputeWindowExpiredException.class)
    public ResponseEntity<ErrorResponse> handleDisputeWindowExpired(DisputeWindowExpiredException ex) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(ErrorResponse.disputeWindowExpired(ex.getMessage()));
    }

    @ExceptionHandler(PaymentNotFoundException.class)
    public ResponseEntity<Void> handlePaymentNotFound(PaymentNotFoundException ex) {
        return ResponseEntity.notFound().build();
    }
}
