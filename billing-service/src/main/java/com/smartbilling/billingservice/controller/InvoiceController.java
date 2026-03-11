package com.smartbilling.billingservice.controller;

import com.smartbilling.billingservice.dto.InvoiceComparisonDTO;
import com.smartbilling.billingservice.dto.InvoiceDTO;
import com.smartbilling.billingservice.service.InvoiceService;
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
@Tag(name = "Invoices", description = "Invoice retrieval endpoints")
public class InvoiceController {

    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @GetMapping("/invoices/current")
    @Operation(summary = "Get current invoice",
               description = "Returns the most recent invoice with line items. " +
                             "404 if no invoice yet; 422 if account is suspended.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Invoice found"),
            @ApiResponse(responseCode = "404", description = "No invoice for current billing cycle"),
            @ApiResponse(responseCode = "422", description = "Account is suspended")
    })
    public Mono<ResponseEntity<InvoiceDTO>> getCurrentInvoice(
            @Parameter(description = "Customer UUID", required = true)
            @RequestParam UUID customerId) {
        return invoiceService.getCurrentInvoice(customerId)
                .map(ResponseEntity::ok);
    }

    @GetMapping("/invoices/comparison")
    @Operation(summary = "Get invoice cycle comparison",
               description = "Compares the current billing cycle to the prior cycle. " +
                             "Returns per-category deltas and flags for overages and one-time charges.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Comparison result"),
            @ApiResponse(responseCode = "404", description = "No invoice found for customer")
    })
    public Mono<ResponseEntity<InvoiceComparisonDTO>> getInvoiceComparison(
            @Parameter(description = "Customer UUID", required = true)
            @RequestParam UUID customerId) {
        return invoiceService.getInvoiceComparison(customerId)
                .map(ResponseEntity::ok);
    }
}
