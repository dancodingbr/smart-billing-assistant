package com.smartbilling.provisioningservice.config;

import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Runs Flyway migrations at startup explicitly.
 *
 * Ensures the provisioning schema and tables are created before
 * JPA validation runs, regardless of Spring Boot auto-configuration behaviour.
 */
@Configuration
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
