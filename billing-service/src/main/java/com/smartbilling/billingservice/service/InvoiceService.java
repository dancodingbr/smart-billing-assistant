package com.smartbilling.billingservice.service;

import com.smartbilling.billingservice.dto.CategoryDeltaDTO;
import com.smartbilling.billingservice.dto.InvoiceComparisonDTO;
import com.smartbilling.billingservice.dto.InvoiceDTO;
import com.smartbilling.billingservice.dto.LineItemDTO;
import com.smartbilling.billingservice.exception.AccountSuspendedException;
import com.smartbilling.billingservice.exception.CustomerNotFoundException;
import com.smartbilling.billingservice.exception.NoCurrentInvoiceException;
import com.smartbilling.billingservice.repository.CustomerRepository;
import com.smartbilling.billingservice.repository.InvoiceLineItemRepository;
import com.smartbilling.billingservice.repository.InvoiceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class InvoiceService {

    private static final Logger log = LoggerFactory.getLogger(InvoiceService.class);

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
                    log.info("Fetching current invoice");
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

    /**
     * Compares the current invoice to the prior cycle.
     * Flags overages (usage exceeds allowance) and one-time charges (US-02:S1, S2, S3).
     *
     * @throws CustomerNotFoundException  if the customer does not exist
     * @throws NoCurrentInvoiceException  if no invoice exists yet
     */
    public Mono<InvoiceComparisonDTO> getInvoiceComparison(UUID customerId) {
        return customerRepository.findById(customerId)
                .switchIfEmpty(Mono.error(new CustomerNotFoundException(customerId)))
                .flatMap(ignored -> {
                    log.info("Fetching invoice comparison");
                    return invoiceRepository.findTwoMostRecentByCustomerId(customerId)
                                .collectList()
                                .flatMap(invoices -> {
                                    if (invoices.isEmpty()) {
                                        return Mono.error(new NoCurrentInvoiceException(customerId));
                                    }
                                    var current = invoices.get(0);
                                    var previous = invoices.size() > 1 ? invoices.get(1) : null;

                                    Mono<InvoiceDTO> currentMono = lineItemRepository
                                            .findByInvoiceId(current.getId())
                                            .collectList()
                                            .map(items -> InvoiceDTO.from(current, items));

                                    Mono<Optional<InvoiceDTO>> prevMono = previous == null
                                            ? Mono.just(Optional.empty())
                                            : lineItemRepository.findByInvoiceId(previous.getId())
                                                    .collectList()
                                                    .map(items -> Optional.of(InvoiceDTO.from(previous, items)));

                                    return Mono.zip(currentMono, prevMono)
                                            .map(t -> buildComparison(customerId, t.getT1(), t.getT2().orElse(null)));
                                });
                });
    }

    private InvoiceComparisonDTO buildComparison(UUID customerId, InvoiceDTO current, InvoiceDTO previous) {
        boolean hasOverage = current.lineItems().stream()
                .anyMatch(li -> li.usageQuantity() != null && li.allowanceQuantity() != null
                        && li.usageQuantity().compareTo(li.allowanceQuantity()) > 0);

        boolean hasOneTimeCharge = current.lineItems().stream()
                .anyMatch(li -> "ONE_TIME".equals(li.category()));

        Map<String, BigDecimal> currByCategory = current.lineItems().stream()
                .collect(Collectors.groupingBy(
                        LineItemDTO::category,
                        Collectors.reducing(BigDecimal.ZERO, LineItemDTO::amount, BigDecimal::add)));

        Map<String, BigDecimal> prevByCategory = previous == null
                ? Map.of()
                : previous.lineItems().stream()
                        .collect(Collectors.groupingBy(
                                LineItemDTO::category,
                                Collectors.reducing(BigDecimal.ZERO, LineItemDTO::amount, BigDecimal::add)));

        Set<String> allCategories = new LinkedHashSet<>(currByCategory.keySet());
        allCategories.addAll(prevByCategory.keySet());

        List<CategoryDeltaDTO> deltas = allCategories.stream()
                .map(cat -> {
                    BigDecimal curr = currByCategory.getOrDefault(cat, BigDecimal.ZERO);
                    BigDecimal prev = prevByCategory.getOrDefault(cat, BigDecimal.ZERO);
                    return new CategoryDeltaDTO(cat, curr, previous == null ? null : prev, curr.subtract(prev));
                })
                .toList();

        return new InvoiceComparisonDTO(customerId, current, previous, deltas, hasOverage, hasOneTimeCharge);
    }
}
