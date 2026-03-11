package com.smartbilling.billingservice.repository;

import com.smartbilling.billingservice.domain.InvoiceLineItem;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;

import java.util.UUID;

public interface InvoiceLineItemRepository extends ReactiveCrudRepository<InvoiceLineItem, UUID> {

    @Query("SELECT id, invoice_id, category::text AS category, description, amount, " +
           "usage_quantity, usage_unit, allowance_quantity, created_at " +
           "FROM billing.invoice_line_items WHERE invoice_id = :invoiceId")
    Flux<InvoiceLineItem> findByInvoiceId(@Param("invoiceId") UUID invoiceId);
}
