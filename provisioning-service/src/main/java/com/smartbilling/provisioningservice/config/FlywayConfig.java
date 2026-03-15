package com.smartbilling.provisioningservice.config;

import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Runs Flyway migrations at startup.
 *
 * Spring Boot 4 does not guarantee that Flyway auto-configuration runs before
 * the JPA EntityManagerFactory, so migrations are triggered explicitly here.
 *
 * Setting {@code spring.flyway.enabled=false} skips this bean (used in tests
 * that invoke Flyway manually before the Spring context starts).
 */
@Configuration
@ConditionalOnProperty(name = "spring.flyway.enabled", havingValue = "true", matchIfMissing = true)
public class FlywayConfig {

    @Bean(initMethod = "migrate")
    public Flyway flyway(
            @Value("${spring.datasource.url}") String url,
            @Value("${spring.datasource.username}") String username,
            @Value("${spring.datasource.password}") String password) {
        return Flyway.configure()
                .dataSource(url, username, password)
                .schemas("provisioning")
                .locations("classpath:db/migration")
                .load();
    }
}
