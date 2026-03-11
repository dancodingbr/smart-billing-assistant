package com.smartbilling.billingservice.repository;

import com.smartbilling.billingservice.domain.Invoice;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface InvoiceRepository extends ReactiveCrudRepository<Invoice, UUID> {

    @Query("SELECT * FROM billing.invoices WHERE customer_id = :customerId ORDER BY billing_period_start DESC LIMIT 1")
    Mono<Invoice> findLatestByCustomerId(@Param("customerId") UUID customerId);

    @Query("SELECT * FROM billing.invoices WHERE customer_id = :customerId ORDER BY billing_period_start DESC LIMIT 2")
    Flux<Invoice> findTwoMostRecentByCustomerId(@Param("customerId") UUID customerId);
}
