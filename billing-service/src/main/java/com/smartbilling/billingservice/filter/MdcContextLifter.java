package com.smartbilling.billingservice.filter;

import org.reactivestreams.Subscription;
import org.slf4j.MDC;
import reactor.core.CoreSubscriber;
import reactor.util.context.Context;

import java.util.Map;

/**
 * Reactor {@link CoreSubscriber} wrapper that propagates an MDC context map stored in the
 * Reactor {@link Context} (under {@link #MDC_CONTEXT_MAP_KEY}) to SLF4J {@link MDC} on every
 * reactive signal. This enables structured {@code customerId} MDC fields on log lines emitted
 * anywhere inside a reactive chain, regardless of which thread executes the operator.
 *
 * <p>Registered via {@link ReactorMdcConfig} using {@code Hooks.onEachOperator}.
 */
public class MdcContextLifter<T> implements CoreSubscriber<T> {

    public static final String MDC_CONTEXT_MAP_KEY = "mdcContextMap";

    private final CoreSubscriber<T> coreSubscriber;

    public MdcContextLifter(CoreSubscriber<T> coreSubscriber) {
        this.coreSubscriber = coreSubscriber;
    }

    @Override
    public void onSubscribe(Subscription s) {
        copyToMdc(currentContext());
        coreSubscriber.onSubscribe(s);
    }

    @Override
    public void onNext(T t) {
        copyToMdc(currentContext());
        coreSubscriber.onNext(t);
    }

    @Override
    public void onError(Throwable t) {
        copyToMdc(currentContext());
        coreSubscriber.onError(t);
    }

    @Override
    public void onComplete() {
        copyToMdc(currentContext());
        coreSubscriber.onComplete();
    }

    @Override
    public reactor.util.context.Context currentContext() {
        return coreSubscriber.currentContext();
    }

    private void copyToMdc(Context context) {
        if (context.hasKey(MDC_CONTEXT_MAP_KEY)) {
            Map<String, String> mdcMap = context.get(MDC_CONTEXT_MAP_KEY);
            MDC.setContextMap(mdcMap);
        } else {
            MDC.clear();
        }
    }
}
