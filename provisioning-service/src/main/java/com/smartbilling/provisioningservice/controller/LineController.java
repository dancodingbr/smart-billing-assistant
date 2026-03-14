package com.smartbilling.provisioningservice.controller;

import com.smartbilling.provisioningservice.dto.CustomerLineDTO;
import com.smartbilling.provisioningservice.service.PlanService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/provisioning/lines")
@Tag(name = "Lines", description = "Customer line information")
public class LineController {

    private final PlanService planService;
    private final MeterRegistry meterRegistry;
    private final Counter customerLineCounter;

    public LineController(PlanService planService, MeterRegistry meterRegistry) {
        this.planService = planService;
        this.meterRegistry = meterRegistry;
        this.customerLineCounter = Counter.builder("provisioning.lines.requests")
                .description("Number of customer-line requests").register(meterRegistry);
    }

    @GetMapping("/{customerId}")
    @Operation(summary = "Get current line and plan for a customer")
    public ResponseEntity<CustomerLineDTO> getCustomerLine(@PathVariable UUID customerId) {
        Timer.Sample sample = Timer.start(meterRegistry);
        try {
            return ResponseEntity.ok(planService.getCustomerLine(customerId));
        } finally {
            customerLineCounter.increment();
            sample.stop(Timer.builder("provisioning.lines.latency")
                    .description("Customer line retrieval latency")
                    .register(meterRegistry));
        }
    }
}
