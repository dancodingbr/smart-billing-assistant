package com.smartbilling.billingservice.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Table(schema = "billing", name = "customers")
public class Customer {

    @Id
    @Column("customer_id")
    private UUID customerId;

    @Column("account_status")
    private String accountStatus;

    @Column("delinquent")
    private Boolean delinquent;

    @Column("created_at")
    private OffsetDateTime createdAt;

    @Column("updated_at")
    private OffsetDateTime updatedAt;

    public Customer() {}

    public Customer(UUID customerId, String accountStatus, Boolean delinquent) {
        this.customerId = customerId;
        this.accountStatus = accountStatus;
        this.delinquent = delinquent;
    }

    public UUID getCustomerId() { return customerId; }
    public String getAccountStatus() { return accountStatus; }
    public Boolean getDelinquent() { return delinquent; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
