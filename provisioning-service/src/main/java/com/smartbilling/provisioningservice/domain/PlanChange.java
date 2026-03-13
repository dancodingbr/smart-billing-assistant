package com.smartbilling.provisioningservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Read-only JPA entity for plan_changes.
 * All inserts are performed via JdbcTemplate to avoid PostgreSQL enum type binding issues.
 */
@Entity
@Table(schema = "provisioning", name = "plan_changes")
public class PlanChange {

    @Id
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "customer_id")
    private UUID customerId;

    @Column(name = "from_plan_id")
    private UUID fromPlanId;

    @Column(name = "to_plan_id")
    private UUID toPlanId;

    // PostgreSQL enum — read as String; inserts use native SQL via JdbcTemplate
    @Column(name = "change_type")
    private String changeType;

    @Column(name = "status")
    private String status;

    @Column(name = "effective_date")
    private LocalDate effectiveDate;

    @Column(name = "requested_at")
    private OffsetDateTime requestedAt;

    @Column(name = "applied_at")
    private OffsetDateTime appliedAt;

    protected PlanChange() {}

    public UUID getId() { return id; }
    public UUID getCustomerId() { return customerId; }
    public UUID getFromPlanId() { return fromPlanId; }
    public UUID getToPlanId() { return toPlanId; }
    public String getChangeType() { return changeType; }
    public String getStatus() { return status; }
    public LocalDate getEffectiveDate() { return effectiveDate; }
    public OffsetDateTime getRequestedAt() { return requestedAt; }
    public OffsetDateTime getAppliedAt() { return appliedAt; }
}
