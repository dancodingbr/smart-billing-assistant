# Testing

## Automated Acceptance Tests / BDD

Tests are co-located with the service they cover and run via CI on every pull request.

```
billing-service
└── src/test/java/com/smartbilling/billingservice/
    ├── controller/     InvoiceControllerIntegrationTest.java    (US-01, US-02)
    │                   DisputeControllerIntegrationTest.java    (US-03)
    │                   PaymentControllerIntegrationTest.java    (US-05)
    │                   CustomerControllerIntegrationTest.java   (US-04 delinquency)
    └── service/        InvoiceServiceTest.java
                        DisputeServiceTest.java
                        PaymentServiceTest.java

provisioning-service
└── src/test/java/com/smartbilling/provisioningservice/
    ├── controller/     PlanControllerIntegrationTest.java       (US-04)
    │                   LineControllerIntegrationTest.java       (US-04)
    └── service/        PlanServiceTest.java

agent-service
└── tests/
    ├── test_security.py                     JWT validation (US-01 — US-06)
    ├── test_chat.py                         session + chat round-trip
    ├── tools/
    │   ├── test_billing_tools.py            get_current_invoice, get_invoice_comparison,
    │   │                                    file_dispute, get_dispute_status,
    │   │                                    get_payment_status
    │   └── test_provisioning_tools.py       get_eligible_plans, change_plan
    └── integration/
        ├── test_us01_view_invoice.py
        ├── test_us02_bill_breakdown.py
        ├── test_us03_dispute.py
        ├── test_us04_plan_change.py
        └── test_us05_payment_status.py
```

BDD feature files (Task 13 — Cucumber/pytest-bdd) will be added in a future task and linked here.

---

## Regression Tests

The full unit and integration test suite is re-run on every pull request via CI before merge. No story is considered safe unless covered by an automated test in CI.

Bug fix protocol: a new failing test that reproduces the defect is written (Red) before the fix is applied, then passes after (Green). This prevents recurrence.

---

## Security Testing (DAST)

OWASP ZAP scans run automatically via `dast.yml` on:

- Push to `main` when service files change (`agent-service/**`, `billing-service/**`, `provisioning-service/**`)
- Weekly schedule (Monday 02:00 UTC)
- Manual dispatch

See [`.github/workflows/dast.yml`](../.github/workflows/dast.yml).

---

## Green Build Report

CI status is tracked per pull request via GitHub Actions. All three service test jobs plus the SAST gate must be green before merge. See [`.github/workflows/ci.yml`](../.github/workflows/ci.yml).

---

## Customer Approval (End User Validation)

These checklists are used during the **Local Validation** step (Task Completion Protocol, step 3) to verify each implemented user story against the live stack as a real customer would experience it.

**Pre-conditions (all checklists):**

- Stack is running: `docker compose up --wait`
- Demo customer `00000000-0000-0000-0000-000000000001` is seeded by provisioning-service Flyway migrations
- Auth credentials are resolved from `.env`; see [README — Calling the API](../README.md#calling-the-api)

> **S1 scenarios** are exercisable with default seed data and no manual DB changes.
> **S2/S3/S4 scenarios** note the required DB state change where the default seed does not cover them.

---

### US-01: View Current Invoice

Reference: [REQUIREMENTS.md — User Story 01](REQUIREMENTS.md#user-story-01--view-current-invoice)

| # | Say to the agent | Expected in response |
|---|---|---|
| S1: Invoice exists | `"What is my current bill?"` | Invoice number, billing period, total amount due, due date, payment status, line item summary by category |
| S2: No invoice yet | `"What is my current bill?"` | Informs that no invoice has been generated yet; provides expected invoice date |
| S3: Account suspended | `"What is my current bill?"` | Surfaces outstanding balance; states billing queries on suspended accounts require human assistance; offers escalation |

> **S2**: Requires deleting all rows from `billing.invoices` for the demo customer before asking.
> **S3**: Requires setting `account_status = 'SUSPENDED'` in `billing.customers` for the demo customer.

---

### US-02: Understand Bill Breakdown

Reference: [REQUIREMENTS.md — User Story 02](REQUIREMENTS.md#user-story-02--understand-bill-breakdown)

| # | Say to the agent | Expected in response |
|---|---|---|
| S1: Usage overage | `"Why is my bill so high this month?"` | Identifies overage category (data/voice/SMS), shows delta vs. prior cycle, states overage amount and per-unit rate |
| S2: One-time charge | `"Why is my bill so high this month?"` | Identifies and names the one-time charge and its amount |
| S3: No anomaly | `"Can you explain my bill?"` | Confirms bill is consistent with prior months; offers full line-item breakdown |

> **S1**: Default seed data should include a data overage. Verify `invoice_line_items` has `usage_quantity > allowance_quantity` for the demo customer.
> **S2/S3**: Require adjusting seed data to include a `ONE_TIME` category line item (S2) or removing overages and one-time charges (S3).

---

### US-03: Dispute a Charge

Reference: [REQUIREMENTS.md — User Story 03](REQUIREMENTS.md#user-story-03--dispute-a-charge)

| # | Say to the agent | Expected in response |
|---|---|---|
| S1: Valid dispute | `"I want to dispute this data overage charge"` | Dispute reference number; resolution takes up to 5 business days |
| S2: Duplicate dispute | `"I want to dispute this data overage charge"` *(after S1, same session or new session)* | Surfaces existing dispute reference number and current status; does not create a duplicate |
| S3: Outside 90-day window | `"I want to dispute a charge from 6 months ago"` | Informs that the 90-day dispute window has passed; advises contact with account manager or formal dispute resolution |

> **S2**: Run S1 first, then repeat the same request without clearing the dispute table.
> **S3**: Requires inserting an invoice with `billing_period_start` more than 90 days in the past, then referencing a line item on that invoice.

---

### US-04: Request a Plan Change

Reference: [REQUIREMENTS.md — User Story 04](REQUIREMENTS.md#user-story-04--request-a-plan-change)

| # | Say to the agent | Expected in response |
|---|---|---|
| S1: Upgrade | `"Show me plans with more data"` → `"Switch me to [higher-tier plan name]"` | Confirms plan activated immediately; prorated difference will appear on next invoice |
| S2: Downgrade | `"Show me cheaper plans"` → `"Switch me to [lower-tier plan name]"` | Confirms change is scheduled for next billing cycle start date |
| S3: Ineligible plan | Request a plan name not in the eligible list | Explains why plan is unavailable; presents eligible alternative plans |
| S4: Delinquent account | `"I want to change my plan"` | States plan changes are unavailable due to overdue balance; explains reason; offers human agent escalation |

> **S4**: Requires setting `delinquent = true` in `billing.customers` for the demo customer.
> After running S1 or S2, reset `provisioning.customer_lines` and `provisioning.plan_changes` to restore the original plan state for subsequent runs.

---

### US-05: Check Payment Status

Reference: [REQUIREMENTS.md — User Story 05](REQUIREMENTS.md#user-story-05--check-payment-status)
*(Task 10 — not yet implemented. Checklist is a placeholder.)*

| # | Say to the agent | Expected in response |
|---|---|---|
| S1: Payment confirmed | `"Did you receive my payment?"` | Confirms payment amount and date applied; shows remaining balance; includes "last updated" timestamp |
| S2: Payment pending | `"Did you receive my payment?"` | Shows pending status with amount; explains overnight batch processing; includes timestamp |
| S3: No payment / outstanding | `"Did you receive my payment?"` | Shows outstanding balance and due date; if overdue, surfaces overdue notice and dunning warning |

---

### US-06: Contextual Follow-Up Questions

Reference: [REQUIREMENTS.md — User Story 06](REQUIREMENTS.md#user-story-06--contextual-follow-up-questions)
*(Task 11 — not yet implemented. Checklist is a placeholder.)*

| # | Say to the agent | Expected in response |
|---|---|---|
| S1: Implicit reference | `"What is my current bill?"` then `"Why was it so high?"` | Correctly infers reference to the previously discussed invoice; explains without requesting clarification |
| S2: Multi-turn plan change | `"Why is my bill so high?"` then `"Can I change to a cheaper plan?"` | Presents eligible lower-tier plans using pre-loaded session context; does not ask customer to re-state their current plan |

---

## Testing History Notes (Discussion between The Developers, QA and Stakeholders)

- **Session:** Testing Strategy — TESTING.md Introduction (2026-03-13)

- **Summary of decisions established:**
  - **T-A — Testing document introduced:** `docs/TESTING.md` created as a living document alongside `DESIGN.md` and `REQUIREMENTS.md`. Structure follows `docs/templates/TESTING_TEMPLATE.md`. The "Customer Approval" section serves as the authoritative Local Validation reference for each `feat:` task, replacing ad hoc per-task checklists with a single indexed source.
  - **T-B — Checklist scope:** The S1 (happy-path) scenario with default seed data is the primary manual validation target. Edge-case scenarios (S2, S3, S4) are covered by automated assertions during development (Task Completion Protocol step 3c) and documented here with the DB state change required to reproduce them manually. They need not be re-exercised manually on every validation run.
  - **T-C — Pre-conditions:** All checklists assume the demo customer `00000000-0000-0000-0000-000000000001` seeded by `provisioning-service` Flyway migrations. No manual setup is required for S1 scenarios beyond `docker compose up --wait`.
  - **T-D — Placeholder user stories:** US-05 and US-06 checklists are stubs (Tasks 10 and 11 not yet implemented). They will be fleshed out with exact phrasing and DB state notes when those tasks are completed, in the same commit as the feature.
