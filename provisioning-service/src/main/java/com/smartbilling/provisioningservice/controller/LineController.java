package com.smartbilling.provisioningservice.controller;

import com.smartbilling.provisioningservice.dto.CustomerLineDTO;
import com.smartbilling.provisioningservice.service.PlanService;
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

    public LineController(PlanService planService) {
        this.planService = planService;
    }

    @GetMapping("/{customerId}")
    @Operation(summary = "Get current line and plan for a customer")
    public ResponseEntity<CustomerLineDTO> getCustomerLine(@PathVariable UUID customerId) {
        return ResponseEntity.ok(planService.getCustomerLine(customerId));
    }
}
