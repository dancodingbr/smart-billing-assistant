package com.smartbilling.provisioningservice.controller;

import com.smartbilling.provisioningservice.dto.ChangePlanRequest;
import com.smartbilling.provisioningservice.dto.ChangePlanResponse;
import com.smartbilling.provisioningservice.dto.EligiblePlansDTO;
import com.smartbilling.provisioningservice.service.PlanService;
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

    public PlanController(PlanService planService) {
        this.planService = planService;
    }

    @GetMapping("/eligible")
    @Operation(summary = "Get eligible plans for a customer")
    public ResponseEntity<EligiblePlansDTO> getEligiblePlans(@RequestParam UUID customerId) {
        return ResponseEntity.ok(planService.getEligiblePlans(customerId));
    }

    @PostMapping("/change")
    @Operation(summary = "Request a plan change (upgrade or downgrade)")
    public ResponseEntity<ChangePlanResponse> changePlan(@RequestBody ChangePlanRequest request) {
        return ResponseEntity.ok(planService.changePlan(request));
    }
}
