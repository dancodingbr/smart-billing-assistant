package com.smartbilling.provisioningservice.controller;

import com.smartbilling.provisioningservice.client.BillingServiceClient;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.flyway.enabled=false",
                "billing.service.url=http://localhost:9999"
        }
)
@Testcontainers
class LineControllerIntegrationTest {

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

    @Autowired
    JdbcTemplate jdbcTemplate;

    @MockitoBean
    BillingServiceClient billingServiceClient;

    RestTemplate restTemplate;

    static final String INTERNAL_TOKEN = "dev-internal-token";
    static final UUID BASIC_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    UUID customerId;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
        customerId = UUID.randomUUID();

        jdbcTemplate.update("DELETE FROM provisioning.plan_changes");
        jdbcTemplate.update("DELETE FROM provisioning.customer_lines");

        jdbcTemplate.update("""
                INSERT INTO provisioning.customer_lines
                    (customer_id, current_plan_id, network_flags, region, active)
                VALUES (?, ?, '{}', 'US', true)
                """, customerId, BASIC_ID);
    }

    private HttpHeaders headers() {
        HttpHeaders h = new HttpHeaders();
        h.set("X-Internal-Token", INTERNAL_TOKEN);
        return h;
    }

    private String baseUrl(String path) {
        return "http://localhost:" + port + path;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Class<Map<String, Object>> responseType() {
        return (Class) Map.class;
    }

    @Test
    void getCustomerLine_returnsLineInfo() {
        HttpEntity<Void> entity = new HttpEntity<>(headers());

        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                baseUrl("/api/v1/provisioning/lines/" + customerId),
                HttpMethod.GET, entity, responseType());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).containsEntry("currentPlanName", "Basic Plan");
        assertThat(response.getBody()).containsKey("currentPlanId");
        assertThat(response.getBody().get("scheduledChange")).isNull();
    }

    @Test
    void getCustomerLine_returns404_whenLineNotFound() {
        UUID unknownId = UUID.randomUUID();
        HttpEntity<Void> entity = new HttpEntity<>(headers());

        assertThatThrownBy(() -> restTemplate.exchange(
                baseUrl("/api/v1/provisioning/lines/" + unknownId),
                HttpMethod.GET, entity, responseType()))
                .isInstanceOf(HttpClientErrorException.NotFound.class);
    }

    @Test
    void getCustomerLine_returns403_whenTokenMissing() {
        HttpEntity<Void> entity = new HttpEntity<>(new HttpHeaders());

        assertThatThrownBy(() -> restTemplate.exchange(
                baseUrl("/api/v1/provisioning/lines/" + customerId),
                HttpMethod.GET, entity, responseType()))
                .isInstanceOf(HttpClientErrorException.Forbidden.class);
    }
}
