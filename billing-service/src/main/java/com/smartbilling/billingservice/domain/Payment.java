package com.smartbilling.billingservice.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Table(schema = "billing", name = "payments")
public class Payment {

    @Id
    @Column("id")
    private UUID id;

    @Column("customer_id")
    private UUID customerId;

    @Column("invoice_id")
    private UUID invoiceId;

    @Column("status")
    private String status;

    @Column("amount")
    private BigDecimal amount;

    @Column("due_date")
    private LocalDate dueDate;

    @Column("paid_at")
    private OffsetDateTime paidAt;

    @Column("last_updated_at")
    private OffsetDateTime lastUpdatedAt;

    @Column("created_at")
    private OffsetDateTime createdAt;

    public Payment() {}

    public Payment(UUID id, UUID customerId, UUID invoiceId, String status,
                   BigDecimal amount, LocalDate dueDate) {
        this.id = id;
        this.customerId = customerId;
        this.invoiceId = invoiceId;
        this.status = status;
        this.amount = amount;
        this.dueDate = dueDate;
    }

    public UUID getId() { return id; }
    public UUID getCustomerId() { return customerId; }
    public UUID getInvoiceId() { return invoiceId; }
    public String getStatus() { return status; }
    public BigDecimal getAmount() { return amount; }
    public LocalDate getDueDate() { return dueDate; }
    public OffsetDateTime getPaidAt() { return paidAt; }
    public OffsetDateTime getLastUpdatedAt() { return lastUpdatedAt; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
