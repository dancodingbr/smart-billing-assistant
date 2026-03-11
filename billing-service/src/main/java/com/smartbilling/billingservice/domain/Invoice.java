package com.smartbilling.billingservice.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Table(schema = "billing", name = "invoices")
public class Invoice {

    @Id
    @Column("id")
    private UUID id;

    @Column("customer_id")
    private UUID customerId;

    @Column("billing_period_start")
    private LocalDate billingPeriodStart;

    @Column("billing_period_end")
    private LocalDate billingPeriodEnd;

    @Column("due_date")
    private LocalDate dueDate;

    @Column("total_amount")
    private BigDecimal totalAmount;

    @Column("status")
    private String status;

    @Column("created_at")
    private OffsetDateTime createdAt;

    @Column("updated_at")
    private OffsetDateTime updatedAt;

    public Invoice() {}

    public Invoice(UUID id, UUID customerId, LocalDate billingPeriodStart, LocalDate billingPeriodEnd,
                   LocalDate dueDate, BigDecimal totalAmount, String status) {
        this.id = id;
        this.customerId = customerId;
        this.billingPeriodStart = billingPeriodStart;
        this.billingPeriodEnd = billingPeriodEnd;
        this.dueDate = dueDate;
        this.totalAmount = totalAmount;
        this.status = status;
    }

    public UUID getId() { return id; }
    public UUID getCustomerId() { return customerId; }
    public LocalDate getBillingPeriodStart() { return billingPeriodStart; }
    public LocalDate getBillingPeriodEnd() { return billingPeriodEnd; }
    public LocalDate getDueDate() { return dueDate; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public String getStatus() { return status; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
