package com.smartbilling.billingservice.repository;

import com.smartbilling.billingservice.domain.Dispute;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;

import java.util.UUID;

public interface DisputeRepository extends ReactiveCrudRepository<Dispute, UUID> {

    @Query("SELECT * FROM billing.disputes WHERE line_item_id = :lineItemId AND status = :status")
    Flux<Dispute> findByLineItemIdAndStatus(UUID lineItemId, String status);
}
