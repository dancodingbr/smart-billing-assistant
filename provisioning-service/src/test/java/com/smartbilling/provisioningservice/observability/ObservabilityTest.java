package com.smartbilling.provisioningservice.observability;

import com.smartbilling.provisioningservice.filter.MdcFilter;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ObservabilityTest {

    private MdcFilter mdcFilter;

    @BeforeEach
    void setUp() {
        mdcFilter = new MdcFilter();
        MDC.clear();
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void setsCustomerIdMdcFromQueryParam() throws Exception {
        String customerId = UUID.randomUUID().toString();
        MockHttpServletRequest request = new MockHttpServletRequest("GET",
                "/api/v1/provisioning/plans/eligible");
        request.addParameter("customerId", customerId);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> capturedMdc = new AtomicReference<>();

        FilterChain chain = (req, res) -> capturedMdc.set(MDC.get("customerId"));
        mdcFilter.doFilter(request, response, chain);

        assertEquals(customerId, capturedMdc.get(),
                "customerId must be in MDC during request processing");
    }

    @Test
    void clearsMdcAfterRequest() throws Exception {
        String customerId = UUID.randomUUID().toString();
        MockHttpServletRequest request = new MockHttpServletRequest("GET",
                "/api/v1/provisioning/plans/eligible");
        request.addParameter("customerId", customerId);
        MockHttpServletResponse response = new MockHttpServletResponse();

        mdcFilter.doFilter(request, response, (req, res) -> {});

        assertNull(MDC.get("customerId"),
                "MDC must be cleared after request completes");
    }

    @Test
    void skipsNonCustomerRequests() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/health");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> capturedMdc = new AtomicReference<>();

        FilterChain chain = (req, res) -> capturedMdc.set(MDC.get("customerId"));
        mdcFilter.doFilter(request, response, chain);

        assertNull(capturedMdc.get(), "No customerId MDC when not present in request");
    }
}
