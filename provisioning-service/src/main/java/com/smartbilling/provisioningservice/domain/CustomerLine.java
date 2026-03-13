package com.smartbilling.provisioningservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(schema = "provisioning", name = "customer_lines")
public class CustomerLine {

    @Id
    @Column(name = "customer_id", updatable = false, nullable = false)
    private UUID customerId;

    @Column(name = "current_plan_id")
    private UUID currentPlanId;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "network_flags", columnDefinition = "TEXT[]")
    private String[] networkFlags;

    @Column(name = "region")
    private String region;

    @Column(name = "active")
    private Boolean active;

    @Column(name = "created_at")
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    protected CustomerLine() {}

    public UUID getCustomerId() { return customerId; }
    public UUID getCurrentPlanId() { return currentPlanId; }
    public void setCurrentPlanId(UUID currentPlanId) { this.currentPlanId = currentPlanId; }
    public String[] getNetworkFlags() { return networkFlags; }
    public String getRegion() { return region; }
    public Boolean getActive() { return active; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
}
