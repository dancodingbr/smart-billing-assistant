package com.smartbilling.provisioningservice.service;

import com.smartbilling.provisioningservice.client.BillingServiceClient;
import com.smartbilling.provisioningservice.domain.CustomerLine;
import com.smartbilling.provisioningservice.domain.Plan;
import com.smartbilling.provisioningservice.dto.ChangePlanRequest;
import com.smartbilling.provisioningservice.dto.ChangePlanResponse;
import com.smartbilling.provisioningservice.dto.CustomerLineDTO;
import com.smartbilling.provisioningservice.dto.EligiblePlansDTO;
import com.smartbilling.provisioningservice.dto.PlanChangeDTO;
import com.smartbilling.provisioningservice.dto.PlanDTO;
import com.smartbilling.provisioningservice.exception.CustomerLineNotFoundException;
import com.smartbilling.provisioningservice.exception.DelinquencyBlockException;
import com.smartbilling.provisioningservice.exception.PlanIneligibleException;
import com.smartbilling.provisioningservice.exception.PlanNotFoundException;
import com.smartbilling.provisioningservice.repository.CustomerLineRepository;
import com.smartbilling.provisioningservice.repository.PlanChangeRepository;
import com.smartbilling.provisioningservice.repository.PlanRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class PlanService {

    private static final Logger log = LoggerFactory.getLogger(PlanService.class);

    private final PlanRepository planRepository;
    private final CustomerLineRepository customerLineRepository;
    private final PlanChangeRepository planChangeRepository;
    private final BillingServiceClient billingServiceClient;
    private final JdbcTemplate jdbcTemplate;

    public PlanService(PlanRepository planRepository,
                       CustomerLineRepository customerLineRepository,
                       PlanChangeRepository planChangeRepository,
                       BillingServiceClient billingServiceClient,
                       JdbcTemplate jdbcTemplate) {
        this.planRepository = planRepository;
        this.customerLineRepository = customerLineRepository;
        this.planChangeRepository = planChangeRepository;
        this.billingServiceClient = billingServiceClient;
        this.jdbcTemplate = jdbcTemplate;
    }

    public EligiblePlansDTO getEligiblePlans(UUID customerId) {
        log.info("Fetching eligible plans");
        CustomerLine line = customerLineRepository.findById(customerId)
                .orElseThrow(() -> new CustomerLineNotFoundException(customerId));

        Set<String> lineFlags = line.getNetworkFlags() == null
                ? Set.of()
                : Arrays.stream(line.getNetworkFlags()).collect(Collectors.toSet());
        String region = line.getRegion();

        List<PlanDTO> eligible = planRepository.findByActiveTrue().stream()
                .filter(plan -> isPlanEligible(plan, lineFlags, region))
                .map(PlanDTO::from)
                .toList();

        return new EligiblePlansDTO(customerId, line.getCurrentPlanId(), eligible);
    }

    @Transactional
    public ChangePlanResponse changePlan(ChangePlanRequest request) {
        log.info("Processing plan change request");
        UUID customerId = request.customerId();
        UUID newPlanId = request.planId();

        CustomerLine line = customerLineRepository.findById(customerId)
                .orElseThrow(() -> new CustomerLineNotFoundException(customerId));

        Plan newPlan = planRepository.findById(newPlanId)
                .orElseThrow(() -> new PlanNotFoundException(newPlanId));

        if (billingServiceClient.isDelinquent(customerId)) {
            throw new DelinquencyBlockException(customerId);
        }

        Set<String> lineFlags = line.getNetworkFlags() == null
                ? Set.of()
                : Arrays.stream(line.getNetworkFlags()).collect(Collectors.toSet());
        if (!isPlanEligible(newPlan, lineFlags, line.getRegion())) {
            throw new PlanIneligibleException(newPlanId, "line does not meet plan requirements");
        }

        UUID fromPlanId = line.getCurrentPlanId();
        boolean isUpgrade = newPlan.getTier() > getPlanTier(fromPlanId);

        if (isUpgrade) {
            // Apply immediately
            line.setCurrentPlanId(newPlanId);
            line.setUpdatedAt(OffsetDateTime.now());
            customerLineRepository.save(line);

            UUID changeId = UUID.randomUUID();
            LocalDate today = LocalDate.now();
            insertPlanChange(changeId, customerId, fromPlanId, newPlanId, "UPGRADE", "APPLIED", today);

            return new ChangePlanResponse(customerId, newPlanId, "UPGRADE", "APPLIED", today);
        } else {
            // Schedule for next billing cycle (first of next month)
            LocalDate nextCycleStart = LocalDate.now().withDayOfMonth(1).plusMonths(1);

            UUID changeId = UUID.randomUUID();
            insertPlanChange(changeId, customerId, fromPlanId, newPlanId, "DOWNGRADE", "SCHEDULED", nextCycleStart);

            return new ChangePlanResponse(customerId, newPlanId, "DOWNGRADE", "SCHEDULED", nextCycleStart);
        }
    }

    public CustomerLineDTO getCustomerLine(UUID customerId) {
        log.info("Fetching customer line");
        CustomerLine line = customerLineRepository.findById(customerId)
                .orElseThrow(() -> new CustomerLineNotFoundException(customerId));

        Plan currentPlan = planRepository.findById(line.getCurrentPlanId()).orElse(null);
        String planName = currentPlan != null ? currentPlan.getName() : null;

        PlanChangeDTO scheduledChange = planChangeRepository
                .findLatestScheduledForCustomer(customerId)
                .map(PlanChangeDTO::from)
                .orElse(null);

        return new CustomerLineDTO(
                line.getCustomerId(),
                line.getCurrentPlanId(),
                planName,
                line.getNetworkFlags(),
                line.getRegion(),
                scheduledChange);
    }

    private boolean isPlanEligible(Plan plan, Set<String> lineFlags, String region) {
        String[] requiredFlags = plan.getRequiredNetworkFlags();
        if (requiredFlags != null && requiredFlags.length > 0) {
            for (String flag : requiredFlags) {
                if (!lineFlags.contains(flag)) return false;
            }
        }
        String[] availableRegions = plan.getAvailableRegions();
        if (availableRegions != null && availableRegions.length > 0 && region != null) {
            boolean regionMatch = Arrays.asList(availableRegions).contains(region);
            if (!regionMatch) return false;
        }
        return true;
    }

    private int getPlanTier(UUID planId) {
        return planRepository.findById(planId).map(Plan::getTier).orElse(0);
    }

    private void insertPlanChange(UUID id, UUID customerId, UUID fromPlanId, UUID toPlanId,
                                  String changeType, String status, LocalDate effectiveDate) {
        jdbcTemplate.update("""
                INSERT INTO provisioning.plan_changes
                    (id, customer_id, from_plan_id, to_plan_id, change_type, status, effective_date)
                VALUES (?, ?, ?, ?, CAST(? AS provisioning.plan_change_type),
                        CAST(? AS provisioning.plan_change_status), ?)
                """,
                id, customerId, fromPlanId, toPlanId, changeType, status, effectiveDate);
    }
}
