package com.smartbilling.billingservice.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Table(schema = "billing", name = "invoice_line_items")
public class InvoiceLineItem {

    @Id
    @Column("id")
    private UUID id;

    @Column("invoice_id")
    private UUID invoiceId;

    @Column("category")
    private String category;

    @Column("description")
    private String description;

    @Column("amount")
    private BigDecimal amount;

    @Column("usage_quantity")
    private BigDecimal usageQuantity;

    @Column("usage_unit")
    private String usageUnit;

    @Column("allowance_quantity")
    private BigDecimal allowanceQuantity;

    @Column("created_at")
    private OffsetDateTime createdAt;

    public InvoiceLineItem() {}

    public InvoiceLineItem(UUID id, UUID invoiceId, String category, String description,
                           BigDecimal amount, BigDecimal usageQuantity, String usageUnit,
                           BigDecimal allowanceQuantity) {
        this.id = id;
        this.invoiceId = invoiceId;
        this.category = category;
        this.description = description;
        this.amount = amount;
        this.usageQuantity = usageQuantity;
        this.usageUnit = usageUnit;
        this.allowanceQuantity = allowanceQuantity;
    }

    public UUID getId() { return id; }
    public UUID getInvoiceId() { return invoiceId; }
    public String getCategory() { return category; }
    public String getDescription() { return description; }
    public BigDecimal getAmount() { return amount; }
    public BigDecimal getUsageQuantity() { return usageQuantity; }
    public String getUsageUnit() { return usageUnit; }
    public BigDecimal getAllowanceQuantity() { return allowanceQuantity; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
