package com.smartbilling.provisioningservice.bdd;

import com.smartbilling.provisioningservice.client.BillingServiceClient;
import io.cucumber.java.Before;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

public class ProvisioningStepDefinitions {

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    BillingServiceClient billingServiceClient;

    RestTemplate restTemplate;

    static final String INTERNAL_TOKEN = "dev-internal-token";

    // Plan IDs seeded by V1__init_provisioning_schema.sql
    static final UUID BASIC_ID    = UUID.fromString("00000000-0000-0000-0000-000000000001");
    static final UUID STANDARD_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    static final UUID PREMIUM_ID  = UUID.fromString("00000000-0000-0000-0000-000000000003");

    // ── Scenario state ──────────────────────────────────────────────────────

    UUID customerId;
    ResponseEntity<Map<String, Object>> lastResponse;
    HttpClientErrorException lastError;

    @Before
    public void setUp() {
        restTemplate = new RestTemplate();
        customerId = UUID.randomUUID();
        lastResponse = null;
        lastError = null;

        jdbcTemplate.update("DELETE FROM provisioning.plan_changes");
        jdbcTemplate.update("DELETE FROM provisioning.customer_lines");
    }

    // ── DB helpers ──────────────────────────────────────────────────────────

    private void insertCustomerLine(UUID planId) {
        jdbcTemplate.update("""
                INSERT INTO provisioning.customer_lines
                    (customer_id, current_plan_id, network_flags, region, active)
                VALUES (?, ?, '{}', 'US', true)
                """, customerId, planId);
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

    @SuppressWarnings("unchecked")
    private static org.springframework.core.ParameterizedTypeReference<Map<String, Object>> responseType() {
        return new org.springframework.core.ParameterizedTypeReference<>() {};
    }

    private void postChangePlan(UUID planId) {
        String body = String.format(
                "{\"customerId\":\"%s\",\"planId\":\"%s\"}", customerId, planId);
        try {
            lastResponse = restTemplate.exchange(
                    baseUrl("/api/v1/provisioning/plans/change"),
                    HttpMethod.POST,
                    new HttpEntity<>(body, headers()),
                    responseType());
        } catch (HttpClientErrorException e) {
            lastError = e;
        }
    }

    // ── US-04: Request a Plan Change ────────────────────────────────────────

    @Given("a non-delinquent customer is on the Basic plan")
    public void nonDelinquentCustomerOnBasicPlan() {
        insertCustomerLine(BASIC_ID);
        when(billingServiceClient.isDelinquent(any())).thenReturn(false);
    }

    @Given("a non-delinquent customer is on the Standard plan")
    public void nonDelinquentCustomerOnStandardPlan() {
        insertCustomerLine(STANDARD_ID);
        when(billingServiceClient.isDelinquent(any())).thenReturn(false);
    }

    @Given("a delinquent customer is on the Basic plan")
    public void delinquentCustomerOnBasicPlan() {
        insertCustomerLine(BASIC_ID);
        when(billingServiceClient.isDelinquent(any())).thenReturn(true);
    }

    @When("the customer requests an upgrade to the Standard plan")
    public void requestUpgradeToStandard() {
        postChangePlan(STANDARD_ID);
    }

    @When("the customer requests a downgrade to the Basic plan")
    public void requestDowngradeToBasic() {
        postChangePlan(BASIC_ID);
    }

    @When("the customer requests a plan requiring 5G capability their line lacks")
    public void requestIneligiblePlan() {
        postChangePlan(PREMIUM_ID);
    }

    @Then("the response status is {int}")
    public void responseStatusIs(int status) {
        if (lastError != null) {
            assertThat(lastError.getStatusCode().value()).isEqualTo(status);
        } else {
            assertThat(lastResponse.getStatusCode().value()).isEqualTo(status);
        }
    }

    @And("the plan change type is {string}")
    public void planChangeTypeIs(String changeType) {
        assertThat(lastResponse).isNotNull();
        assertThat(lastResponse.getBody()).containsEntry("changeType", changeType);
    }

    @And("the plan change status is {string}")
    public void planChangeStatusIs(String changeStatus) {
        assertThat(lastResponse).isNotNull();
        assertThat(lastResponse.getBody()).containsEntry("status", changeStatus);
    }
}
