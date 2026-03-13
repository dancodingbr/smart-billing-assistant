package com.smartbilling.billingservice.repository;

import com.smartbilling.billingservice.domain.Payment;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface PaymentRepository extends ReactiveCrudRepository<Payment, UUID> {

    @Query("SELECT * FROM billing.payments WHERE customer_id = :customerId ORDER BY last_updated_at DESC LIMIT 1")
    Mono<Payment> findLatestByCustomerId(@Param("customerId") UUID customerId);
}
