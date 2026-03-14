package com.smartbilling.billingservice.controller;

import com.smartbilling.billingservice.dto.DisputeDTO;
import com.smartbilling.billingservice.dto.FileDisputeRequest;
import com.smartbilling.billingservice.service.DisputeService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/billing")
@Tag(name = "Disputes", description = "Dispute management endpoints")
public class DisputeController {

    private final DisputeService disputeService;
    private final Counter fileDisputeCounter;
    private final Counter getDisputeCounter;

    public DisputeController(DisputeService disputeService, MeterRegistry meterRegistry) {
        this.disputeService = disputeService;
        this.fileDisputeCounter = Counter.builder("billing.dispute.file.requests")
                .description("Number of file-dispute requests").register(meterRegistry);
        this.getDisputeCounter = Counter.builder("billing.dispute.status.requests")
                .description("Number of dispute-status requests").register(meterRegistry);
    }

    @PostMapping("/disputes")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "File a new dispute for a line item charge")
    public Mono<DisputeDTO> fileDispute(@RequestBody FileDisputeRequest request) {
        fileDisputeCounter.increment();
        return disputeService.fileDispute(
                request.customerId(),
                request.invoiceId(),
                request.lineItemId(),
                request.reason()
        );
    }

    @GetMapping("/disputes/{disputeId}")
    @Operation(summary = "Get the status of an existing dispute")
    public Mono<DisputeDTO> getDisputeStatus(@PathVariable UUID disputeId) {
        getDisputeCounter.increment();
        return disputeService.getDisputeStatus(disputeId);
    }
}
