package com.smartbilling.billingservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Verifies the Spring application context loads correctly.
 * Flyway is disabled so no database is needed; R2DBC connects lazily.
 */
@SpringBootTest(properties = "spring.flyway.enabled=false")
class BillingServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
