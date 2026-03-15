package com.smartbilling.provisioningservice.filter;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies that the InternalTokenFilter exempts Swagger UI and OpenAPI doc paths
 * so that the API documentation is accessible without credentials, while still
 * blocking unprotected API endpoints.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.flyway.enabled=false",
                "billing.service.url=http://localhost:9999"
        }
)
@Testcontainers
class InternalTokenFilterIntegrationTest {

    @Container
    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:15-alpine")
                    .withDatabaseName("provisioning_db")
                    .withUsername("provisioning_user")
                    .withPassword("provisioning_pass");

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @BeforeAll
    static void runFlyway() {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas("provisioning")
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    @LocalServerPort
    int port;

    RestTemplate restTemplate;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
    }

    String baseUrl() {
        return "http://localhost:" + port;
    }

    @Test
    void swaggerUiIsAccessibleWithoutToken() {
        var response = restTemplate.getForEntity(baseUrl() + "/swagger-ui/index.html", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void openApiDocsAreAccessibleWithoutToken() {
        var response = restTemplate.getForEntity(baseUrl() + "/v3/api-docs", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void swaggerUiHtmlRedirectsWithoutToken() {
        // RestTemplate follows redirects by default; result is ultimately 200
        var response = restTemplate.getForEntity(baseUrl() + "/swagger-ui.html", String.class);
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
    }

    @Test
    void actuatorIsAccessibleWithoutToken() {
        var response = restTemplate.getForEntity(baseUrl() + "/actuator/health", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void apiEndpointIsBlockedWithoutToken() {
        assertThatThrownBy(() ->
                restTemplate.getForEntity(
                        baseUrl() + "/api/v1/provisioning/plans/eligible?customerId=00000000-0000-0000-0000-000000000001",
                        String.class))
                .isInstanceOf(HttpClientErrorException.Forbidden.class);
    }
}
