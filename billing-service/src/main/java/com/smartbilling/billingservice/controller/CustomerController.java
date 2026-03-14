package com.smartbilling.billingservice.controller;

import com.smartbilling.billingservice.dto.CustomerAccountStatusDTO;
import com.smartbilling.billingservice.service.CustomerService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/billing/customers")
@Tag(name = "Customers", description = "Customer account status")
public class CustomerController {

    private final CustomerService customerService;
    private final Counter customerStatusCounter;

    public CustomerController(CustomerService customerService, MeterRegistry meterRegistry) {
        this.customerService = customerService;
        this.customerStatusCounter = Counter.builder("billing.customer.status.requests")
                .description("Number of customer-status requests").register(meterRegistry);
    }

    @GetMapping("/{customerId}/status")
    @Operation(summary = "Get customer account status including delinquency flag")
    public Mono<ResponseEntity<CustomerAccountStatusDTO>> getCustomerStatus(@PathVariable UUID customerId) {
        customerStatusCounter.increment();
        return customerService.getCustomerStatus(customerId).map(ResponseEntity::ok);
    }
}
