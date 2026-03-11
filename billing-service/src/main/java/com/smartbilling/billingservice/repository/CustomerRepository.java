package com.smartbilling.billingservice.repository;

import com.smartbilling.billingservice.domain.Customer;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;

import java.util.UUID;

public interface CustomerRepository extends ReactiveCrudRepository<Customer, UUID> {
}
