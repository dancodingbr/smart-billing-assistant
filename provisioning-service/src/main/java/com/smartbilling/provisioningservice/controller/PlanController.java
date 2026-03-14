package com.smartbilling.provisioningservice.controller;

import com.smartbilling.provisioningservice.dto.ChangePlanRequest;
import com.smartbilling.provisioningservice.dto.ChangePlanResponse;
import com.smartbilling.provisioningservice.dto.EligiblePlansDTO;
import com.smartbilling.provisioningservice.service.PlanService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/provisioning/plans")
@Tag(name = "Plans", description = "Plan eligibility and changes")
public class PlanController {

    private final PlanService planService;
    private final MeterRegistry meterRegistry;
    private final Counter eligiblePlansCounter;
    private final Counter changePlanCounter;

    public PlanController(PlanService planService, MeterRegistry meterRegistry) {
        this.planService = planService;
        this.meterRegistry = meterRegistry;
        this.eligiblePlansCounter = Counter.builder("provisioning.plans.eligible.requests")
                .description("Number of eligible-plans requests").register(meterRegistry);
        this.changePlanCounter = Counter.builder("provisioning.plans.change.requests")
                .description("Number of plan-change requests").register(meterRegistry);
    }

    @GetMapping("/eligible")
    @Operation(summary = "Get eligible plans for a customer")
    public ResponseEntity<EligiblePlansDTO> getEligiblePlans(@RequestParam UUID customerId) {
        Timer.Sample sample = Timer.start(meterRegistry);
        try {
            return ResponseEntity.ok(planService.getEligiblePlans(customerId));
        } finally {
            eligiblePlansCounter.increment();
            sample.stop(Timer.builder("provisioning.plans.eligible.latency")
                    .description("Eligible plans retrieval latency")
                    .register(meterRegistry));
        }
    }

    @PostMapping("/change")
    @Operation(summary = "Request a plan change (upgrade or downgrade)")
    public ResponseEntity<ChangePlanResponse> changePlan(@RequestBody ChangePlanRequest request) {
        Timer.Sample sample = Timer.start(meterRegistry);
        try {
            return ResponseEntity.ok(planService.changePlan(request));
        } finally {
            changePlanCounter.increment();
            sample.stop(Timer.builder("provisioning.plans.change.latency")
                    .description("Plan change latency")
                    .register(meterRegistry));
        }
    }
}
