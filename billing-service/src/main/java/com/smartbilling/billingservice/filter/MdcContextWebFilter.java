package com.smartbilling.billingservice.filter;

import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.Map;

/**
 * WebFilter that extracts {@code customerId} from the request query parameters and stores it
 * in the Reactor {@link reactor.util.context.Context} as an MDC map. The
 * {@link MdcContextLifter} hook then propagates this map to SLF4J {@link org.slf4j.MDC} on
 * every reactive signal, making {@code customerId} available in all downstream log lines.
 */
@Component
public class MdcContextWebFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String customerId = exchange.getRequest().getQueryParams().getFirst("customerId");
        if (customerId == null) {
            return chain.filter(exchange);
        }
        return chain.filter(exchange)
                .contextWrite(ctx -> ctx.put(MdcContextLifter.MDC_CONTEXT_MAP_KEY,
                        Map.of("customerId", customerId)));
    }
}
