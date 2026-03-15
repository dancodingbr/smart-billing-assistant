package com.smartbilling.billingservice.filter;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * Verifies that the InternalTokenFilter exempts Swagger UI and OpenAPI doc paths
 * so that the API documentation is accessible without credentials, while still
 * blocking unprotected API endpoints.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.flyway.enabled=false"
)
class InternalTokenFilterIntegrationTest {

    @LocalServerPort
    int port;

    WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .build();
    }

    @Test
    void swaggerUiIsAccessibleWithoutToken() {
        client.get().uri("/swagger-ui/index.html")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void openApiDocsAreAccessibleWithoutToken() {
        client.get().uri("/v3/api-docs")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void webjarsAreAccessibleWithoutToken() {
        // SpringDoc serves its UI via /swagger-ui/** which internally resolves webjars
        client.get().uri("/swagger-ui.html")
                .exchange()
                .expectStatus().is3xxRedirection();
    }

    @Test
    void actuatorIsAccessibleWithoutToken() {
        // Filter must pass the request through; DB may be unreachable in this context
        // so we only assert the filter did NOT return 403.
        client.get().uri("/actuator/health")
                .exchange()
                .expectStatus().value(status -> Assertions.assertThat(status).isNotEqualTo(403));
    }

    @Test
    void apiEndpointIsBlockedWithoutToken() {
        client.get().uri("/api/v1/billing/invoices/current?customerId=00000000-0000-0000-0000-000000000001")
                .exchange()
                .expectStatus().isForbidden();
    }
}
