package com.smartbilling.billingservice.config;

import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Runs Flyway migrations at startup.
 *
 * Spring Boot 4 + R2DBC has no DataSource bean, so FlywayAutoConfiguration
 * never fires. This bean runs Flyway explicitly using the JDBC URL.
 *
 * Setting {@code spring.flyway.enabled=false} skips this bean (used in tests
 * that invoke Flyway manually via a Testcontainers JDBC URL).
 */
@Configuration
@ConditionalOnProperty(name = "spring.flyway.enabled", havingValue = "true", matchIfMissing = true)
public class FlywayConfig {

    @Bean(initMethod = "migrate")
    public Flyway flyway(
            @Value("${spring.flyway.url}") String url,
            @Value("${spring.flyway.user}") String user,
            @Value("${spring.flyway.password}") String password,
            @Value("${spring.flyway.schemas}") String schemas,
            @Value("${spring.flyway.locations}") String locations) {
        return Flyway.configure()
                .dataSource(url, user, password)
                .schemas(schemas)
                .locations(locations)
                .load();
    }
}
