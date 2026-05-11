# Requirements

## Introduction

The **Smart Billing Assistant** is an AI-powered conversational agent for telecom customers in a BSS environment. It acts as the intelligent front-end to a set of Java microservices (Billing Service, Provisioning Service), enabling customers to self-serve their most common billing and account needs without calling support.

The assistant is built on a Python/LangChain ReAct agent exposed via FastAPI, with session-scoped conversational memory. It can query invoice data, explain charge anomalies, file dispute tickets, trigger plan changes, and report payment status — all within a single authenticated customer session. When requests exceed its scope or authorization, it escalates to a human agent with full session context.

---

## User Stories

### User Story 01 — View Current Invoice

```
As a telecom customer
I want to ask the assistant for my latest invoice summary
So that I can quickly see the total amount due, due date, and key charges
  without navigating the self-service portal
```

#### Acceptance Criteria:

- Scenario 1: Invoice exists for the current billing cycle
```
Given the customer is authenticated and has an invoice for the current billing cycle
When the customer asks "What is my current bill?"
Then the assistant returns the invoice number, billing period, total amount due,
  due date, payment status, and a summary of line items by category
  (plan fee, usage charges, taxes, one-time charges, prior balance)
```

- Scenario 2: No invoice generated yet for the current cycle
```
Given the customer is authenticated and the billing cycle has not yet closed
When the customer asks "What is my current bill?"
Then the assistant informs the customer that no invoice has been generated yet
  and provides the expected invoice date
```

- Scenario 3: Account is suspended
```
Given the customer's account is suspended
When the customer asks about their bill
Then the assistant surfaces the outstanding balance and informs the customer
  that billing queries on suspended accounts require human agent assistance,
  then offers to escalate
```

#### Tasks:
Link to: [TASKS.md — Task 01](TASKS.md#task-01)

---

### User Story 02 — Understand Bill Breakdown

```
As a telecom customer
I want to ask the assistant why my bill is higher than usual
So that I can understand which charges drove the increase
  before deciding whether to dispute or change my plan
```

#### Acceptance Criteria:

- Scenario 1: Usage overage detected
```
Given the customer has an invoice with data, voice, or SMS usage exceeding their plan allowance
When the customer asks "Why is my bill so high this month?"
Then the assistant compares current usage against the prior cycle,
  identifies the overage category and charge, and presents a clear explanation
  (e.g., "You used 12.4 GB but your plan includes 10 GB — the 2.4 GB overage
  was charged at $10/GB = $24.00")
```

- Scenario 2: One-time charge detected
```
Given the customer's invoice includes a one-time charge (e.g., activation fee, device installment)
When the customer asks why their bill is higher
Then the assistant identifies and explains the one-time charge by name and amount
```

- Scenario 3: No significant anomaly
```
Given the current invoice is within 10% of the prior cycle total
  and contains no one-time charges or overages
When the customer asks why their bill is high
Then the assistant confirms the bill is consistent with prior months
  and offers a full line-item breakdown upon request
```

#### Tasks:
Link to: [TASKS.md — Task 02](TASKS.md#task-02)

---

### User Story 03 — Dispute a Charge

```
As a telecom customer
I want to flag a specific charge on my bill that I believe is incorrect
So that it gets registered for review by the billing team
  and I receive a reference number with a resolution timeline
```

#### Acceptance Criteria:

- Scenario 1: Valid dispute filed successfully
```
Given the customer identifies a charge on an invoice dated within the last 90 days
  and no open dispute exists for that charge
When the customer requests to dispute the charge and provides a reason
Then the assistant registers the dispute ticket in the Billing Service,
  returns a dispute reference number, and informs the customer
  that resolution takes up to 5 business days
```

- Scenario 2: Charge already under an open dispute
```
Given an open dispute already exists for the identified charge
When the customer attempts to file a new dispute for the same charge
Then the assistant surfaces the existing dispute reference number and current status
  rather than creating a duplicate ticket
```

- Scenario 3: Charge outside the 90-day dispute window
```
Given the customer identifies a charge on an invoice older than 90 days
When the customer requests to dispute that charge
Then the assistant informs the customer that the dispute window has passed
  and advises them to contact their account manager or formal dispute resolution
```

#### Tasks:
Link to: [TASKS.md — Task 03](TASKS.md#task-03)

---

### User Story 04 — Request a Plan Change

```
As a telecom customer
I want to request an upgrade or downgrade of my current service plan
So that I can adjust my service level without calling the support hotline
```

#### Acceptance Criteria:

- Scenario 1: Upgrade approved and provisioned immediately
```
Given the customer requests a higher-tier plan that is eligible for their line
  and their account has no outstanding delinquency block
When the customer confirms the upgrade
Then the Provisioning Service activates the new plan immediately,
  the assistant confirms the change and informs the customer
  that the prorated difference will appear on their next invoice
```

- Scenario 2: Downgrade scheduled for next billing cycle
```
Given the customer requests a lower-tier plan that is eligible for their line
When the customer confirms the downgrade
Then the Provisioning Service schedules the change for the next billing cycle start date,
  and the assistant confirms the scheduled effective date
```

- Scenario 3: Requested plan not available for the customer's line
```
Given the requested plan is not available in the customer's region
  or is incompatible with their line's network capability flags
When the customer requests that plan
Then the assistant explains why the plan is unavailable
  and presents a list of eligible alternative plans for the customer to choose from
```

- Scenario 4: Delinquent account — escalate to human agent
```
Given the customer's account has an outstanding overdue balance above the defined threshold
When the customer requests a plan change
Then the assistant informs the customer that plan changes are not available
  on accounts with an overdue balance, explains the reason,
  and offers to connect them with a human agent
```

#### Tasks:
Link to: [TASKS.md — Task 04](TASKS.md#task-04)

---

### User Story 05 — Check Payment Status

```
As a telecom customer
I want to know whether my last payment was received and applied to my account
So that I can confirm my account is in good standing
```

#### Acceptance Criteria:

- Scenario 1: Payment confirmed
```
Given the customer's payment for the current cycle has been processed in the nightly batch
When the customer asks "Did you receive my payment?"
Then the assistant confirms the payment amount, date applied,
  and remaining balance (zero if paid in full),
  and displays the "last updated" timestamp of the billing data
```

- Scenario 2: Payment pending (initiated but not yet batch-processed)
```
Given the customer made a payment today that has not yet been processed
When the customer asks about their payment status
Then the assistant shows a "Pending" status with the payment amount,
  explains that payments are processed overnight,
  and displays the "last updated" timestamp
```

- Scenario 3: No payment on record — account outstanding
```
Given no payment has been made for the current billing cycle
When the customer asks about their payment status
Then the assistant shows the outstanding balance and due date;
  if the due date has passed, it additionally surfaces an overdue notice
  and advises the customer to pay promptly to avoid a dunning process
```

#### Tasks:
Link to: [TASKS.md — Task 05](TASKS.md#task-05)

---

### User Story 06 — Contextual Follow-Up Questions

```
As a telecom customer
I want the assistant to remember what I discussed earlier in the conversation
So that I do not have to repeat my account context or re-identify myself
  when asking follow-up questions
```

#### Acceptance Criteria:

- Scenario 1: Follow-up using implicit reference
```
Given the assistant has already retrieved and discussed the customer's current invoice
When the customer asks "Why was it so high?" without specifying the invoice
Then the assistant correctly infers the reference is to the previously discussed invoice
  and proceeds with the explanation without requesting clarification
```

- Scenario 2: Multi-turn plan change flow
```
Given the assistant has explained a bill overage to the customer
When the customer then asks "Can I change to a cheaper plan?"
Then the assistant presents eligible lower-tier plans in context
  of the customer's current plan (already known from session pre-load),
  without asking the customer to re-state their current plan
```

#### Tasks:
Link to: [TASKS.md — Task 06](TASKS.md#task-06)

---

### User Story 07 — Customer Chat UI

```
As a telecom customer
I want a browser-based chat interface
So that I can interact with the billing assistant using a familiar messaging UI
  without needing API tooling or a third-party client
```

#### Acceptance Criteria:

- Scenario 1: Customer starts a new session and sends a billing question
```
Given the customer navigates to the chat UI
When the customer enters their customer ID and clicks "Start chat"
Then a session is created and the chat interface becomes active
And when the customer sends "What is my current bill?"
Then the assistant's response is displayed in the chat thread
```

- Scenario 2: Chat UI preserves conversational context across turns
```
Given the customer has received a bill summary in the chat UI
When the customer sends "Why was it so high?" without restating context
Then the assistant responds with the bill explanation referencing the session context
  without asking the customer to re-identify themselves or repeat their account
```

#### Tasks:
Link to: [TASKS.md — Task 15](TASKS.md#task-15-us-07--customer-chat-ui)

---

---

## Requirements History Notes (Discussion between Stakeholders and The Developers)

- **Session:** [REQUIREMENTS — Billing Manager Stakeholder Discussion (2026-03-07)](sessions/REQUIREMENTS.md)

- **Summary of decisions established:**
  - **D-1 — Scope:** v1 covers view invoice, explain bill, dispute a charge, plan change, and payment status. Account suspension and reconnection are explicitly out of scope.
  - **D-2 — Invoice data:** The Billing Service API must expose invoice header, categorized line items (plan fee, per-type usage, taxes, one-time charges), prior balance, and payment status. Usage detail is aggregated per category — raw CDR data is not surfaced.
  - **D-3 — Plan changes:** Upgrades take effect immediately with proration; downgrades are scheduled for the next billing cycle. Unavailable plans trigger an alternatives offer. Delinquent accounts and SIM-swap requirements escalate to a human agent.
  - **D-4 — Disputes:** Flag-only in v1 (no auto-reversal). 90-day eligibility window from invoice date. Duplicate disputes on the same charge are blocked; existing reference number is surfaced instead. Resolution SLA is 5 business days.
  - **D-5 — Payment status:** Three states (Paid, Pending, Outstanding). A "last updated" timestamp must always accompany the status. Overdue accounts surface a dunning warning. No real-time payment data in v1.
  - **D-6 — Memory:** Conversational memory is session-scoped only (no cross-session persistence). Customer profile (plan, account status, latest invoice) is pre-loaded at session start after authentication.
  - **D-7 — Escalation:** Human handoff is triggered by: explicit customer request, out-of-scope action, delinquency block, or 3 consecutive unresolved turns. The full session transcript is passed to the agent — no cold handoffs.

- **Session:** Requirements Backlog — Future Scope Discussion (2026-03-12)

- **Summary of decisions established:**
  - **D-8 — Future scope placement:** Post-v1 user stories will be recorded in a dedicated `## Future Scope` section at the bottom of this file (above the history notes), using the same Gherkin user story format as v1 stories. This keeps the product requirement signal in one document and maintains traceability without polluting the v1 delivery scope.
  - **D-9 — Customer Chat UI (US-07):** During local v1 validation it was observed that the absence of a browser-based UI creates friction for non-technical users and complicates demos. A lightweight single-page chat frontend is captured as a v2 backlog candidate (US-07). No implementation is scheduled for v1. The agent-service `POST /chat` API contract requires no changes to support it.

- **Session:** v2 Planning — Customer Chat UI (2026-03-26)

- **Summary of decisions established:**
  - **D-10 — US-07 scoped for v2:** US-07 (Customer Chat UI) is promoted from Future Scope to a scheduled v2 story. Implementation: plain HTML/JS SPA served by a new `web-ui` Docker Compose service. A `POST /auth/demo-token` endpoint is added to agent-service (guarded by `DEMO_MODE` flag) to issue demo JWTs for the browser client. No changes to the existing JWT auth model or chat endpoint contract.
