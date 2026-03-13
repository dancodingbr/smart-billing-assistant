package com.smartbilling.provisioningservice.service;

import com.smartbilling.provisioningservice.client.BillingServiceClient;
import com.smartbilling.provisioningservice.domain.CustomerLine;
import com.smartbilling.provisioningservice.domain.Plan;
import com.smartbilling.provisioningservice.dto.ChangePlanRequest;
import com.smartbilling.provisioningservice.dto.ChangePlanResponse;
import com.smartbilling.provisioningservice.dto.EligiblePlansDTO;
import com.smartbilling.provisioningservice.exception.CustomerLineNotFoundException;
import com.smartbilling.provisioningservice.exception.DelinquencyBlockException;
import com.smartbilling.provisioningservice.exception.PlanIneligibleException;
import com.smartbilling.provisioningservice.exception.PlanNotFoundException;
import com.smartbilling.provisioningservice.repository.CustomerLineRepository;
import com.smartbilling.provisioningservice.repository.PlanChangeRepository;
import com.smartbilling.provisioningservice.repository.PlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlanServiceTest {

    @Mock PlanRepository planRepository;
    @Mock CustomerLineRepository customerLineRepository;
    @Mock PlanChangeRepository planChangeRepository;
    @Mock BillingServiceClient billingServiceClient;
    @Mock JdbcTemplate jdbcTemplate;

    PlanService planService;

    static final UUID CUSTOMER_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    static final UUID BASIC_ID    = UUID.fromString("00000000-0000-0000-0000-000000000001");
    static final UUID STANDARD_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    static final UUID PREMIUM_ID  = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @BeforeEach
    void setUp() {
        planService = new PlanService(
                planRepository, customerLineRepository, planChangeRepository,
                billingServiceClient, jdbcTemplate);
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    /**
     * Build a Plan mock. Always call this BEFORE any enclosing when() to avoid
     * Mockito's UnfinishedStubbingException from nested when() chains.
     */
    private Plan mockPlan(UUID id, String name, int tier, String[] flags, String[] regions) {
        Plan p = mock(Plan.class);
        when(p.getId()).thenReturn(id);
        when(p.getName()).thenReturn(name);
        when(p.getTier()).thenReturn(tier);
        when(p.getMonthlyFee()).thenReturn(new BigDecimal("20.00"));
        when(p.getRequiredNetworkFlags()).thenReturn(flags);
        when(p.getAvailableRegions()).thenReturn(regions);
        when(p.getActive()).thenReturn(true);
        return p;
    }

    private Plan basicPlan()    { return mockPlan(BASIC_ID,    "Basic Plan",    1, new String[]{},     new String[]{"US","CA"}); }
    private Plan standardPlan() { return mockPlan(STANDARD_ID, "Standard Plan", 2, new String[]{},     new String[]{"US","CA","EU"}); }
    private Plan premiumPlan()  { return mockPlan(PREMIUM_ID,  "Premium Plan",  3, new String[]{"5G"}, new String[]{"US","CA","EU"}); }

    /**
     * Build a CustomerLine mock. Always call this BEFORE any enclosing when() to avoid
     * Mockito's UnfinishedStubbingException from nested when() chains.
     */
    private CustomerLine mockLine(UUID currentPlanId, String region, String... flags) {
        CustomerLine l = mock(CustomerLine.class);
        when(l.getCustomerId()).thenReturn(CUSTOMER_ID);
        when(l.getCurrentPlanId()).thenReturn(currentPlanId);
        when(l.getRegion()).thenReturn(region);
        when(l.getNetworkFlags()).thenReturn(flags);
        when(l.getActive()).thenReturn(true);
        return l;
    }

    // ── getEligiblePlans ─────────────────────────────────────────────────────

    @Test
    void getEligiblePlans_returnsFilteredList_forCustomerInUS() {
        // Pre-create mocks BEFORE the when() call to avoid nested stubbing
        CustomerLine line = mockLine(BASIC_ID, "US");
        Plan basic = basicPlan();
        Plan standard = standardPlan();
        Plan premium = premiumPlan();

        when(customerLineRepository.findById(CUSTOMER_ID)).thenReturn(Optional.of(line));
        when(planRepository.findByActiveTrue()).thenReturn(List.of(basic, standard, premium));

        EligiblePlansDTO result = planService.getEligiblePlans(CUSTOMER_ID);

        // Premium requires 5G flag; customer has none → only Basic + Standard eligible
        assertThat(result.eligiblePlans()).hasSize(2);
        assertThat(result.eligiblePlans()).extracting("name")
                .containsExactlyInAnyOrder("Basic Plan", "Standard Plan");
        assertThat(result.currentPlanId()).isEqualTo(BASIC_ID);
    }

    @Test
    void getEligiblePlans_returnsEmpty_whenNoPlansMatchRegion() {
        CustomerLine line = mockLine(BASIC_ID, "AU"); // AU not in any plan's regions
        Plan basic = basicPlan();
        Plan standard = standardPlan();
        Plan premium = premiumPlan();

        when(customerLineRepository.findById(CUSTOMER_ID)).thenReturn(Optional.of(line));
        when(planRepository.findByActiveTrue()).thenReturn(List.of(basic, standard, premium));

        EligiblePlansDTO result = planService.getEligiblePlans(CUSTOMER_ID);

        assertThat(result.eligiblePlans()).isEmpty();
    }

    @Test
    void getEligiblePlans_throwsCustomerLineNotFound_whenNoLine() {
        when(customerLineRepository.findById(CUSTOMER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> planService.getEligiblePlans(CUSTOMER_ID))
                .isInstanceOf(CustomerLineNotFoundException.class);
    }

    // ── changePlan – S1: upgrade immediately applied ─────────────────────────

    @Test
    void changePlan_upgrade_appliesImmediately() {
        CustomerLine line = mockLine(BASIC_ID, "US");
        Plan standard = standardPlan();
        Plan basic = basicPlan();

        when(customerLineRepository.findById(CUSTOMER_ID)).thenReturn(Optional.of(line));
        when(planRepository.findById(STANDARD_ID)).thenReturn(Optional.of(standard));
        when(planRepository.findById(BASIC_ID)).thenReturn(Optional.of(basic));
        when(billingServiceClient.isDelinquent(CUSTOMER_ID)).thenReturn(false);
        when(jdbcTemplate.update(anyString(), any(), any(), any(), any(), anyString(), anyString(), any()))
                .thenReturn(1);

        ChangePlanResponse response = planService.changePlan(
                new ChangePlanRequest(CUSTOMER_ID, STANDARD_ID));

        assertThat(response.changeType()).isEqualTo("UPGRADE");
        assertThat(response.status()).isEqualTo("APPLIED");
        assertThat(response.planId()).isEqualTo(STANDARD_ID);
        verify(customerLineRepository).save(any(CustomerLine.class));
    }

    // ── changePlan – S2: downgrade scheduled for next cycle ──────────────────

    @Test
    void changePlan_downgrade_schedulesForNextCycle() {
        CustomerLine line = mockLine(STANDARD_ID, "US");
        Plan basic = basicPlan();
        Plan standard = standardPlan();

        when(customerLineRepository.findById(CUSTOMER_ID)).thenReturn(Optional.of(line));
        when(planRepository.findById(BASIC_ID)).thenReturn(Optional.of(basic));
        when(planRepository.findById(STANDARD_ID)).thenReturn(Optional.of(standard));
        when(billingServiceClient.isDelinquent(CUSTOMER_ID)).thenReturn(false);
        when(jdbcTemplate.update(anyString(), any(), any(), any(), any(), anyString(), anyString(), any()))
                .thenReturn(1);

        ChangePlanResponse response = planService.changePlan(
                new ChangePlanRequest(CUSTOMER_ID, BASIC_ID));

        assertThat(response.changeType()).isEqualTo("DOWNGRADE");
        assertThat(response.status()).isEqualTo("SCHEDULED");
        // customer_line NOT saved for downgrade — takes effect at next cycle
        verify(customerLineRepository, never()).save(any());
    }

    // ── changePlan – S4: delinquency block ───────────────────────────────────

    @Test
    void changePlan_throwsDelinquencyBlock_whenAccountDelinquent() {
        CustomerLine line = mockLine(BASIC_ID, "US");
        Plan standard = standardPlan();

        when(customerLineRepository.findById(CUSTOMER_ID)).thenReturn(Optional.of(line));
        when(planRepository.findById(STANDARD_ID)).thenReturn(Optional.of(standard));
        when(billingServiceClient.isDelinquent(CUSTOMER_ID)).thenReturn(true);

        assertThatThrownBy(() -> planService.changePlan(
                new ChangePlanRequest(CUSTOMER_ID, STANDARD_ID)))
                .isInstanceOf(DelinquencyBlockException.class);
    }

    // ── changePlan – plan ineligible (network flag mismatch) ─────────────────

    @Test
    void changePlan_throwsPlanIneligible_whenFlagMissing() {
        CustomerLine line = mockLine(BASIC_ID, "US"); // no 5G flag
        Plan premium = premiumPlan();

        when(customerLineRepository.findById(CUSTOMER_ID)).thenReturn(Optional.of(line));
        when(planRepository.findById(PREMIUM_ID)).thenReturn(Optional.of(premium));
        when(billingServiceClient.isDelinquent(CUSTOMER_ID)).thenReturn(false);

        assertThatThrownBy(() -> planService.changePlan(
                new ChangePlanRequest(CUSTOMER_ID, PREMIUM_ID)))
                .isInstanceOf(PlanIneligibleException.class);
    }

    // ── changePlan – plan not found ───────────────────────────────────────────

    @Test
    void changePlan_throwsPlanNotFound_whenPlanMissing() {
        UUID unknownPlanId = UUID.randomUUID();
        CustomerLine line = mockLine(BASIC_ID, "US");

        when(customerLineRepository.findById(CUSTOMER_ID)).thenReturn(Optional.of(line));
        when(planRepository.findById(unknownPlanId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> planService.changePlan(
                new ChangePlanRequest(CUSTOMER_ID, unknownPlanId)))
                .isInstanceOf(PlanNotFoundException.class);
    }

    // ── changePlan – customer line not found ──────────────────────────────────

    @Test
    void changePlan_throwsCustomerLineNotFound_whenNoLine() {
        when(customerLineRepository.findById(CUSTOMER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> planService.changePlan(
                new ChangePlanRequest(CUSTOMER_ID, STANDARD_ID)))
                .isInstanceOf(CustomerLineNotFoundException.class);
    }
}
