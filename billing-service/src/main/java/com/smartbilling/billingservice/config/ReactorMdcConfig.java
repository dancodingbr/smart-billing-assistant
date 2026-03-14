package com.smartbilling.billingservice.config;

import com.smartbilling.billingservice.filter.MdcContextLifter;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Hooks;
import reactor.core.publisher.Operators;

/**
 * Registers a global Reactor operator hook that propagates MDC context from the Reactor
 * {@link reactor.util.context.Context} to SLF4J {@link org.slf4j.MDC} on every signal.
 * This makes {@code customerId} available in MDC for all log lines emitted within
 * reactive chains, regardless of which Netty/scheduler thread executes the operator.
 */
@Configuration
public class ReactorMdcConfig {

    private static final String MDC_HOOK_KEY = "mdc-context-lifter";

    @PostConstruct
    public void init() {
        Hooks.onEachOperator(MDC_HOOK_KEY,
                Operators.lift((scannable, subscriber) -> new MdcContextLifter<>(subscriber)));
    }

    @PreDestroy
    public void cleanUp() {
        Hooks.resetOnEachOperator(MDC_HOOK_KEY);
    }
}
