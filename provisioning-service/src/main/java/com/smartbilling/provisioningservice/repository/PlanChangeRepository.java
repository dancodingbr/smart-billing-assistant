package com.smartbilling.provisioningservice.repository;

import com.smartbilling.provisioningservice.domain.PlanChange;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PlanChangeRepository extends JpaRepository<PlanChange, UUID> {

    /**
     * Returns the most recent SCHEDULED change for a customer.
     * Uses native SQL with cast to text to avoid PostgreSQL enum type binding issues.
     */
    @Query(nativeQuery = true, value = """
            SELECT * FROM provisioning.plan_changes
            WHERE customer_id = :customerId
              AND status::text = 'SCHEDULED'
            ORDER BY requested_at DESC
            LIMIT 1
            """)
    Optional<PlanChange> findLatestScheduledForCustomer(@Param("customerId") UUID customerId);
}
