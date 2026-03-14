package com.smartbilling.billingservice.service;

import com.smartbilling.billingservice.dto.CustomerAccountStatusDTO;
import com.smartbilling.billingservice.exception.CustomerNotFoundException;
import com.smartbilling.billingservice.repository.CustomerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Service
public class CustomerService {

    private static final Logger log = LoggerFactory.getLogger(CustomerService.class);

    private final CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    /**
     * Return the account status and delinquency flag for a customer.
     *
     * @throws CustomerNotFoundException if no customer record exists for the given ID
     */
    public Mono<CustomerAccountStatusDTO> getCustomerStatus(UUID customerId) {
        return customerRepository.findById(customerId)
                .doOnSubscribe(ignored -> log.info("Fetching customer status"))
                .switchIfEmpty(Mono.error(new CustomerNotFoundException(customerId)))
                .map(c -> new CustomerAccountStatusDTO(
                        c.getCustomerId(),
                        c.getAccountStatus(),
                        c.getDelinquent()));
    }
}
