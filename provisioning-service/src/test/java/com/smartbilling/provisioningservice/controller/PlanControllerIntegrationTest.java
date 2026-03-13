package com.smartbilling.provisioningservice.controller;

import com.smartbilling.provisioningservice.client.BillingServiceClient;
import com.smartbilling.provisioningservice.dto.ChangePlanRequest;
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
import org.springframework.http.MediaType;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.flyway.enabled=false",
                "billing.service.url=http://localhost:9999"
        }
)
@Testcontainers
class PlanControllerIntegrationTest {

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
    static final UUID BASIC_ID    = UUID.fromString("00000000-0000-0000-0000-000000000001");
    static final UUID STANDARD_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    static final UUID PREMIUM_ID  = UUID.fromString("00000000-0000-0000-0000-000000000003");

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
        h.setContentType(MediaType.APPLICATION_JSON);
        return h;
    }

    private String baseUrl(String path) {
        return "http://localhost:" + port + path;
    }

    // ── S1: upgrade immediately applied ──────────────────────────────────────

    @Test
    void changePlan_upgrade_returnsAppliedImmediately() {
        when(billingServiceClient.isDelinquent(any())).thenReturn(false);

        ChangePlanRequest req = new ChangePlanRequest(customerId, STANDARD_ID);
        HttpEntity<ChangePlanRequest> entity = new HttpEntity<>(req, headers());

        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                baseUrl("/api/v1/provisioning/plans/change"),
                HttpMethod.POST, entity, responseType());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).containsEntry("changeType", "UPGRADE");
        assertThat(response.getBody()).containsEntry("status", "APPLIED");
    }

    // ── S2: downgrade scheduled for next cycle ────────────────────────────────

    @Test
    void changePlan_downgrade_returnsScheduled() {
        jdbcTemplate.update("""
                UPDATE provisioning.customer_lines SET current_plan_id = ? WHERE customer_id = ?
                """, STANDARD_ID, customerId);

        when(billingServiceClient.isDelinquent(any())).thenReturn(false);

        ChangePlanRequest req = new ChangePlanRequest(customerId, BASIC_ID);
        HttpEntity<ChangePlanRequest> entity = new HttpEntity<>(req, headers());

        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                baseUrl("/api/v1/provisioning/plans/change"),
                HttpMethod.POST, entity, responseType());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).containsEntry("changeType", "DOWNGRADE");
        assertThat(response.getBody()).containsEntry("status", "SCHEDULED");
    }

    // ── S3: plan ineligible (flag missing) ────────────────────────────────────

    @Test
    void changePlan_returns422_whenPlanIneligible() {
        when(billingServiceClient.isDelinquent(any())).thenReturn(false);

        ChangePlanRequest req = new ChangePlanRequest(customerId, PREMIUM_ID);
        HttpEntity<ChangePlanRequest> entity = new HttpEntity<>(req, headers());

        assertThatThrownBy(() -> restTemplate.exchange(
                baseUrl("/api/v1/provisioning/plans/change"),
                HttpMethod.POST, entity, responseType()))
                .isInstanceOf(HttpClientErrorException.class)
                .satisfies(ex -> assertThat(((HttpClientErrorException) ex).getStatusCode().value()).isEqualTo(422));
    }

    // ── S4: delinquency block ─────────────────────────────────────────────────

    @Test
    void changePlan_returns422_whenAccountDelinquent() {
        when(billingServiceClient.isDelinquent(any())).thenReturn(true);

        ChangePlanRequest req = new ChangePlanRequest(customerId, STANDARD_ID);
        HttpEntity<ChangePlanRequest> entity = new HttpEntity<>(req, headers());

        assertThatThrownBy(() -> restTemplate.exchange(
                baseUrl("/api/v1/provisioning/plans/change"),
                HttpMethod.POST, entity, responseType()))
                .isInstanceOf(HttpClientErrorException.class)
                .satisfies(ex -> assertThat(((HttpClientErrorException) ex).getStatusCode().value()).isEqualTo(422));
    }

    // ── getEligiblePlans ──────────────────────────────────────────────────────

    @Test
    @SuppressWarnings("unchecked")
    void getEligiblePlans_returnsFilteredPlans() {
        HttpEntity<Void> entity = new HttpEntity<>(headers());

        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                baseUrl("/api/v1/provisioning/plans/eligible?customerId=" + customerId),
                HttpMethod.GET, entity, responseType());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<Map<String, Object>> plans =
                (List<Map<String, Object>>) response.getBody().get("eligiblePlans");
        assertThat(plans).hasSize(2);
        assertThat(plans).extracting(m -> m.get("name"))
                .containsExactlyInAnyOrder("Basic Plan", "Standard Plan");
    }

    // ── missing token ─────────────────────────────────────────────────────────

    @Test
    void changePlan_returns403_whenTokenMissing() {
        HttpHeaders noToken = new HttpHeaders();
        noToken.setContentType(MediaType.APPLICATION_JSON);
        ChangePlanRequest req = new ChangePlanRequest(customerId, STANDARD_ID);
        HttpEntity<ChangePlanRequest> entity = new HttpEntity<>(req, noToken);

        assertThatThrownBy(() -> restTemplate.exchange(
                baseUrl("/api/v1/provisioning/plans/change"),
                HttpMethod.POST, entity, responseType()))
                .isInstanceOf(HttpClientErrorException.Forbidden.class);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Class<Map<String, Object>> responseType() {
        return (Class) Map.class;
    }
}
