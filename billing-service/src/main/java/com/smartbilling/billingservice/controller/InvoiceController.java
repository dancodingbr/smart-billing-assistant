package com.smartbilling.billingservice.controller;

import com.smartbilling.billingservice.dto.InvoiceComparisonDTO;
import com.smartbilling.billingservice.dto.InvoiceDTO;
import com.smartbilling.billingservice.service.InvoiceService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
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
    private final MeterRegistry meterRegistry;
    private final Counter currentInvoiceCounter;
    private final Counter comparisonCounter;

    public InvoiceController(InvoiceService invoiceService, MeterRegistry meterRegistry) {
        this.invoiceService = invoiceService;
        this.meterRegistry = meterRegistry;
        this.currentInvoiceCounter = Counter.builder("billing.invoice.current.requests")
                .description("Number of current-invoice requests").register(meterRegistry);
        this.comparisonCounter = Counter.builder("billing.invoice.comparison.requests")
                .description("Number of invoice-comparison requests").register(meterRegistry);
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
        Timer.Sample sample = Timer.start(meterRegistry);
        return invoiceService.getCurrentInvoice(customerId)
                .map(ResponseEntity::ok)
                .doFinally(sig -> {
                    currentInvoiceCounter.increment();
                    sample.stop(Timer.builder("billing.invoice.current.latency")
                            .description("Current invoice retrieval latency")
                            .register(meterRegistry));
                });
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
        Timer.Sample sample = Timer.start(meterRegistry);
        return invoiceService.getInvoiceComparison(customerId)
                .map(ResponseEntity::ok)
                .doFinally(sig -> {
                    comparisonCounter.increment();
                    sample.stop(Timer.builder("billing.invoice.comparison.latency")
                            .description("Invoice comparison latency")
                            .register(meterRegistry));
                });
    }
}
