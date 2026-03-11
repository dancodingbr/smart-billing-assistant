package com.smartbilling.billingservice.service;

import com.smartbilling.billingservice.dto.InvoiceDTO;
import com.smartbilling.billingservice.exception.AccountSuspendedException;
import com.smartbilling.billingservice.exception.CustomerNotFoundException;
import com.smartbilling.billingservice.exception.NoCurrentInvoiceException;
import com.smartbilling.billingservice.repository.CustomerRepository;
import com.smartbilling.billingservice.repository.InvoiceLineItemRepository;
import com.smartbilling.billingservice.repository.InvoiceRepository;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class InvoiceService {

    private final CustomerRepository customerRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceLineItemRepository lineItemRepository;

    public InvoiceService(CustomerRepository customerRepository,
                          InvoiceRepository invoiceRepository,
                          InvoiceLineItemRepository lineItemRepository) {
        this.customerRepository = customerRepository;
        this.invoiceRepository = invoiceRepository;
        this.lineItemRepository = lineItemRepository;
    }

    /**
     * Returns the most recent invoice with line items for the customer.
     *
     * @throws CustomerNotFoundException  if the customer does not exist
     * @throws AccountSuspendedException  if the account is suspended (US-01:S3)
     * @throws NoCurrentInvoiceException  if no invoice exists yet (US-01:S2)
     */
    public Mono<InvoiceDTO> getCurrentInvoice(UUID customerId) {
        return customerRepository.findById(customerId)
                .switchIfEmpty(Mono.error(new CustomerNotFoundException(customerId)))
                .flatMap(customer -> {
                    if ("SUSPENDED".equals(customer.getAccountStatus())) {
                        return invoiceRepository.findLatestByCustomerId(customerId)
                                .map(inv -> inv.getTotalAmount())
                                .defaultIfEmpty(BigDecimal.ZERO)
                                .flatMap(balance ->
                                        Mono.error(new AccountSuspendedException(customerId, balance)));
                    }
                    return invoiceRepository.findLatestByCustomerId(customerId)
                            .switchIfEmpty(Mono.error(new NoCurrentInvoiceException(customerId)))
                            .flatMap(invoice ->
                                    lineItemRepository.findByInvoiceId(invoice.getId())
                                            .collectList()
                                            .map(items -> InvoiceDTO.from(invoice, items)));
                });
    }
}
