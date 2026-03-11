package com.smartbilling.billingservice.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Table(schema = "billing", name = "disputes")
public class Dispute {

    @Id
    @Column("id")
    private UUID id;

    @Column("customer_id")
    private UUID customerId;

    @Column("invoice_id")
    private UUID invoiceId;

    @Column("line_item_id")
    private UUID lineItemId;

    @Column("reason")
    private String reason;

    @Column("status")
    private String status;

    @Column("filed_at")
    private OffsetDateTime filedAt;

    @Column("resolved_at")
    private OffsetDateTime resolvedAt;

    @Column("created_at")
    private OffsetDateTime createdAt;

    @Column("updated_at")
    private OffsetDateTime updatedAt;

    public Dispute() {}

    public Dispute(UUID id, UUID customerId, UUID invoiceId, UUID lineItemId, String reason, String status) {
        this.id = id;
        this.customerId = customerId;
        this.invoiceId = invoiceId;
        this.lineItemId = lineItemId;
        this.reason = reason;
        this.status = status;
    }

    public UUID getId() { return id; }
    public UUID getCustomerId() { return customerId; }
    public UUID getInvoiceId() { return invoiceId; }
    public UUID getLineItemId() { return lineItemId; }
    public String getReason() { return reason; }
    public String getStatus() { return status; }
    public OffsetDateTime getFiledAt() { return filedAt; }
    public OffsetDateTime getResolvedAt() { return resolvedAt; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
