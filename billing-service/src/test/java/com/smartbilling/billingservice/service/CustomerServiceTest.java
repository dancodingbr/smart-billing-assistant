package com.smartbilling.billingservice.service;

import com.smartbilling.billingservice.domain.Customer;
import com.smartbilling.billingservice.exception.CustomerNotFoundException;
import com.smartbilling.billingservice.repository.CustomerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock CustomerRepository customerRepository;
    @InjectMocks CustomerService customerService;

    @Test
    void getCustomerStatus_activeNonDelinquent_returnsDTO() {
        UUID customerId = UUID.randomUUID();
        Customer customer = new Customer(customerId, "ACTIVE", false);

        when(customerRepository.findById(customerId)).thenReturn(Mono.just(customer));

        StepVerifier.create(customerService.getCustomerStatus(customerId))
                .assertNext(dto -> {
                    assertThat(dto.customerId()).isEqualTo(customerId);
                    assertThat(dto.accountStatus()).isEqualTo("ACTIVE");
                    assertThat(dto.delinquent()).isFalse();
                })
                .verifyComplete();
    }

    @Test
    void getCustomerStatus_delinquentAccount_returnsDelinquentTrue() {
        UUID customerId = UUID.randomUUID();
        Customer customer = new Customer(customerId, "ACTIVE", true);

        when(customerRepository.findById(customerId)).thenReturn(Mono.just(customer));

        StepVerifier.create(customerService.getCustomerStatus(customerId))
                .assertNext(dto -> {
                    assertThat(dto.delinquent()).isTrue();
                })
                .verifyComplete();
    }

    @Test
    void getCustomerStatus_customerNotFound_throwsCustomerNotFoundException() {
        UUID customerId = UUID.randomUUID();

        when(customerRepository.findById(customerId)).thenReturn(Mono.empty());

        StepVerifier.create(customerService.getCustomerStatus(customerId))
                .expectError(CustomerNotFoundException.class)
                .verify();
    }
}
