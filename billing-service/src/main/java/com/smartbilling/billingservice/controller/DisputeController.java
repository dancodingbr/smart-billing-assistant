package com.smartbilling.billingservice.controller;

import com.smartbilling.billingservice.dto.DisputeDTO;
import com.smartbilling.billingservice.dto.FileDisputeRequest;
import com.smartbilling.billingservice.service.DisputeService;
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

    public DisputeController(DisputeService disputeService) {
        this.disputeService = disputeService;
    }

    @PostMapping("/disputes")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "File a new dispute for a line item charge")
    public Mono<DisputeDTO> fileDispute(@RequestBody FileDisputeRequest request) {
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
        return disputeService.getDisputeStatus(disputeId);
    }
}
