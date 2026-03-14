package com.smartbilling.billingservice.observability;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.smartbilling.billingservice.domain.Customer;
import com.smartbilling.billingservice.filter.MdcContextLifter;
import com.smartbilling.billingservice.repository.CustomerRepository;
import com.smartbilling.billingservice.repository.InvoiceLineItemRepository;
import com.smartbilling.billingservice.repository.InvoiceRepository;
import com.smartbilling.billingservice.service.InvoiceService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Hooks;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Operators;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ObservabilityTest {

    private static final String HOOK_KEY = "test-mdc-hook";

    private CustomerRepository customerRepository;
    private InvoiceRepository invoiceRepository;
    private InvoiceLineItemRepository lineItemRepository;
    private InvoiceService invoiceService;

    @BeforeEach
    void setUp() {
        customerRepository = mock(CustomerRepository.class);
        invoiceRepository = mock(InvoiceRepository.class);
        lineItemRepository = mock(InvoiceLineItemRepository.class);
        invoiceService = new InvoiceService(customerRepository, invoiceRepository, lineItemRepository);

        Hooks.onEachOperator(HOOK_KEY,
                Operators.lift((scannable, subscriber) -> new MdcContextLifter<>(subscriber)));
    }

    @AfterEach
    void tearDown() {
        Hooks.resetOnEachOperator(HOOK_KEY);
    }

    @Test
    void customerIdAppearsInMdcDuringInvoiceServiceExecution() {
        UUID customerId = UUID.randomUUID();
        // Return a real customer so flatMap fires — MDC is set during onNext processing
        Customer customer = new Customer(customerId, "ACTIVE", false);
        when(customerRepository.findById(customerId)).thenReturn(Mono.just(customer));
        when(invoiceRepository.findLatestByCustomerId(customerId)).thenReturn(Mono.empty());

        Logger logger = (Logger) LoggerFactory.getLogger(InvoiceService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            invoiceService.getCurrentInvoice(customerId)
                    .contextWrite(ctx -> ctx.put(MdcContextLifter.MDC_CONTEXT_MAP_KEY,
                            Map.of("customerId", customerId.toString())))
                    .onErrorResume(e -> Mono.empty())
                    .block();

            assertTrue(
                    appender.list.stream()
                            .anyMatch(e -> customerId.toString().equals(
                                    e.getMDCPropertyMap().get("customerId"))),
                    "At least one log event must have customerId in MDC");
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test
    void noFinancialAmountsInServiceLogs() {
        UUID customerId = UUID.randomUUID();
        when(customerRepository.findById(customerId)).thenReturn(Mono.empty());

        Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        root.addAppender(appender);

        try {
            invoiceService.getCurrentInvoice(customerId)
                    .contextWrite(ctx -> ctx.put(MdcContextLifter.MDC_CONTEXT_MAP_KEY,
                            Map.of("customerId", customerId.toString())))
                    .onErrorResume(e -> Mono.empty())
                    .block();

            appender.list.stream()
                    .filter(e -> e.getLoggerName().startsWith("com.smartbilling"))
                    .forEach(event -> {
                        String msg = event.getFormattedMessage();
                        assertFalse(msg.matches(".*\\b\\d{1,8}\\.\\d{2}\\b.*"),
                                "Service logs must not contain financial amounts: " + msg);
                    });
        } finally {
            root.detachAppender(appender);
        }
    }
}
