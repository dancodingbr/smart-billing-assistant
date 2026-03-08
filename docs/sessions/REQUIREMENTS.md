# Session: REQUIREMENTS
**Date:** 2026-03-07
**Participants:**
- **[BM]** Billing Manager — BSS/Telecom Domain Expert (Stakeholder)
- **[DEV]** Development Team — Product & Engineering

---

## Topic 1: Core Self-Service Use Cases

**[DEV]** We're building an AI-powered assistant that sits in front of our Java billing and provisioning microservices. Before we write any user stories, we'd like to understand from your perspective — which customer interactions consume the most support volume today?

**[BM]** Without a doubt, four things dominate our inbound contact volume:

1. "How much do I owe and when is it due?" — customers want their invoice at a glance, not buried in a portal.
2. "Why is my bill higher this month?" — usage overages and one-time activation fees confuse customers constantly.
3. "I want to change my plan." — upgrade and downgrade requests, mostly toward month-end.
4. "Did you receive my payment?" — payment confirmation anxiety, especially after our self-serve payment portal had that outage last quarter.

Disputes are a lower volume but a high-cost interaction — when a customer disputes a charge, it touches our billing ops team and sometimes legal. So even if disputes are less frequent, they need a clean self-service entry point to reduce cost-per-contact.

**[DEV]** That gives us five primary scenarios. Should we also handle account suspension or reconnection flows?

**[BM]** Not in v1. Suspension and reconnection touch our OSS/provisioning boundary in ways that require manual verification — fraud checks, identity re-validation. Keep the AI assistant away from those flows for now. Scope it to read-heavy operations plus plan changes and dispute flagging.

> **Decision D-1:** v1 scope = view invoice, explain bill, dispute a charge, plan change, payment status. Suspension/reconnection out of scope.

---

## Topic 2: Invoice Data Requirements

**[DEV]** For the "view invoice" and "explain bill" stories — what data fields must the assistant be able to surface?

**[BM]** At a minimum, an invoice summary must include:
- Invoice number and billing period (start/end dates)
- Total amount due and due date
- Line items: base plan fee, usage charges (data, voice, SMS separately), taxes and regulatory fees, and any one-time charges (e.g., device installment, activation fee)
- Previous balance carried over, if any
- Current payment status (paid, outstanding, overdue)

For "explain bill", the agent needs to compare the current invoice against the prior cycle. The delta in usage charges is almost always what surprises customers. If data usage increased by more than 20% versus prior month, the assistant should proactively call that out.

**[DEV]** Should we expose raw CDR-level detail, or aggregated usage per category?

**[BM]** Aggregated. CDR-level is too granular for a customer-facing tool and raises privacy concerns. Aggregate by type: total data (GB used vs. plan allowance), total voice minutes, total SMS. If they hit an overage threshold, show the overage charge per unit.

> **Decision D-2:** Invoice API must expose: invoice header, line items by category (plan fee, usage per type, taxes, one-time charges), prior balance, payment status. Usage detail = aggregated per type, not raw CDRs.

---

## Topic 3: Plan Change Flows

**[DEV]** For plan changes — what can the assistant approve autonomously, and what must escalate to a human agent?

**[BM]** Upgrades can be autonomous — if the customer wants to move to a higher tier plan, it's low-risk. Provision it immediately and prorate the difference on their next invoice.

Downgrades are trickier. In our BSS, a downgrade cannot take effect mid-cycle — it must be scheduled for the next billing cycle start to avoid proration disputes. The assistant should inform the customer of this and confirm the scheduled date.

**[DEV]** What about plan availability? Are all plans available to all customers?

**[BM]** No — plan availability is region-based and sometimes tied to network capability flags on the customer's line. The Provisioning Service should expose an eligibility check endpoint. If the requested plan is not available for the customer's line, the assistant must explain why and offer eligible alternatives.

Escalate to a human agent if:
- The customer's account has an outstanding balance over a defined threshold (e.g., >$150 overdue) — we don't provision changes on delinquent accounts.
- The plan change would require a hardware/SIM swap.

> **Decision D-3:** Upgrades = immediate provisioning + proration. Downgrades = next-cycle scheduling. Ineligible plans → offer alternatives. Delinquent accounts and SIM-swap requirements → escalate to human agent.

---

## Topic 4: Dispute Handling

**[DEV]** For charge disputes — can the assistant auto-reverse a charge, or is it flag-only?

**[BM]** Flag-only in v1. Auto-reversal requires a financial approval workflow that involves our Revenue Assurance team. The assistant's job is to: (1) capture the disputed charge reference, (2) record the customer's reason, (3) register a dispute ticket in the Billing Service, and (4) give the customer a reference number and SLA expectation.

**[DEV]** What's the dispute eligibility window?

**[BM]** 90 days from the invoice date. Anything older should not be accepted by the assistant — the customer should be directed to their account manager or our formal dispute resolution process.

**[DEV]** Can a customer dispute a charge that's already under an open dispute?

**[BM]** No. The assistant must check for existing open disputes on that charge before filing a new one. If one exists, surface the existing reference number and current status.

> **Decision D-4:** Disputes = flag-only (no auto-reversal in v1). 90-day window from invoice date. No duplicate disputes on the same charge. SLA for resolution = 5 business days (surfaced to the customer at confirmation).

---

## Topic 5: Payment Status

**[DEV]** For payment status — how real-time is the data? Our billing system processes payments through a batch job at midnight.

**[BM]** Right — payments are not real-time. They're processed in nightly batch runs. If a customer pays at 3pm, their account won't show "paid" until the next morning. The assistant must be transparent about this. Surface a "last updated" timestamp alongside the payment status so the customer understands the lag.

**[DEV]** What statuses should we handle?

**[BM]** Three states:
1. **Paid** — balance cleared for the current cycle.
2. **Pending** — a payment has been initiated but the batch hasn't processed it yet.
3. **Outstanding** — no payment on record for the current cycle; due date context should be surfaced.

If a payment is overdue (past the due date and still outstanding), the assistant should surface the overdue notice and advise the customer to pay promptly to avoid a dunning process.

> **Decision D-5:** Payment status has three states: Paid, Pending, Outstanding. Always show "last updated" timestamp. Overdue accounts → surface overdue notice + dunning warning. No real-time payment data in v1.

---

## Topic 6: Conversational Memory

**[DEV]** The LangChain agent will have conversational memory. How should we scope it?

**[BM]** Session-level only. I don't want the assistant hallucinating from context of a call the customer had two weeks ago. Every new conversation starts fresh, but within a single session the assistant must maintain context fully — so if a customer asks "why was my bill high?" and then asks "can I downgrade to reduce it?", the assistant should already know which bill and which current plan we're talking about without making the customer re-identify.

**[DEV]** Should we pre-load customer context (plan, account standing) at session start?

**[BM]** Yes, absolutely. The assistant should authenticate the customer at session start and silently load their current plan, account status, and latest invoice. That context should be the base for the entire session.

> **Decision D-6:** Memory = session-scoped only (ConversationBufferMemory or LangGraph with per-session state). Customer context (plan, account status, latest invoice) pre-loaded at session start after authentication.

---

## Topic 7: Escalation Boundary

**[DEV]** When should the AI hand off to a human agent, and what does that look like?

**[BM]** The assistant must escalate whenever:
- The customer explicitly asks to speak to a human.
- The action requested is outside defined scope (e.g., suspension, reconnection, SIM swap).
- The account has a delinquency flag that blocks automated changes.
- Three consecutive turns result in the customer expressing frustration or the assistant failing to resolve the query.

On escalation, the assistant must pass the full session transcript and resolved customer context to the human agent — no cold handoffs. The customer should be told the expected wait time if available.

**[DEV]** Should the assistant attempt to resolve before escalating, or escalate immediately on certain triggers?

**[BM]** Attempt first, except for explicit human requests and delinquency blocks — those should escalate immediately. For out-of-scope requests, the assistant should acknowledge, explain the limitation, and offer to connect them with an agent.

> **Decision D-7:** Escalation triggers: explicit request, out-of-scope action, delinquency block, 3-turn frustration signal. Escalation passes full session transcript. No cold handoffs.

---

## Summary of Decisions

| ID | Decision |
|---|---|
| D-1 | v1 scope: view invoice, explain bill, dispute charge, plan change, payment status. Suspensions out of scope. |
| D-2 | Invoice API surfaces: header, line items by category, prior balance, payment status, aggregated usage (not raw CDRs). |
| D-3 | Upgrades = immediate; downgrades = next-cycle. Ineligible plans → alternatives. Delinquent/SIM-swap → human escalation. |
| D-4 | Disputes = flag-only, 90-day window, no duplicates. Resolution SLA = 5 business days. |
| D-5 | Payment: 3 states (Paid/Pending/Outstanding). Always show "last updated" timestamp. No real-time data in v1. |
| D-6 | Memory = session-scoped. Customer context pre-loaded at session start after authentication. |
| D-7 | Escalation on: explicit request, out-of-scope, delinquency block, 3-turn frustration. Full transcript passed on handoff. |
