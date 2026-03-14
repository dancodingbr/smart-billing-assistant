package com.smartbilling.provisioningservice.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Servlet filter that extracts {@code customerId} from the request query parameters and
 * populates SLF4J {@link MDC} for the duration of the request. The MDC field is
 * cleared in {@code finally} to prevent leakage across pooled threads.
 *
 * <p>Works for GET requests where {@code customerId} is a query parameter. For POST
 * requests (e.g. plan changes), the service layer sets MDC directly if needed.
 */
@Component
public class MdcFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {
        String customerId = request.getParameter("customerId");
        try {
            if (customerId != null) {
                MDC.put("customerId", customerId);
            }
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove("customerId");
        }
    }
}
