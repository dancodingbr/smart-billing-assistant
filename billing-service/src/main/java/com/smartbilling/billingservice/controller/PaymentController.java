package com.smartbilling.billingservice.controller;

import com.smartbilling.billingservice.dto.PaymentDTO;
import com.smartbilling.billingservice.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/billing")
@Tag(name = "Payments", description = "Payment status endpoints")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping("/payments/status")
    @Operation(summary = "Get payment status",
               description = "Returns the most recent payment status for a customer. " +
                             "Includes last_updated timestamp reflecting overnight batch lag. " +
                             "overdue=true when status is OUTSTANDING and due_date is in the past.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment status found"),
            @ApiResponse(responseCode = "404", description = "No payment record found for customer")
    })
    public Mono<ResponseEntity<PaymentDTO>> getPaymentStatus(
            @Parameter(description = "Customer UUID", required = true)
            @RequestParam UUID customerId) {
        return paymentService.getPaymentStatus(customerId)
                .map(ResponseEntity::ok);
    }
}
