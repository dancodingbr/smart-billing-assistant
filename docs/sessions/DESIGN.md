# Session: DESIGN
**Date:** 2026-03-07
**Participants:**
- **[AR]** Architect
- **[DEV]** Development Team

---

## Topic 1: System Decomposition

**[DEV]** We have three logical concerns: the AI agent, billing data, and provisioning. How do we split these into services?

**[AR]** Three independent services with clear ownership boundaries:

1. **agent-service** — Python/FastAPI. Owns the conversational interface and all LangChain orchestration. This is the only service a customer ever talks to.
2. **billing-service** — Java/Spring. Owns invoices, payments, and disputes. It is the source of truth for all financial data.
3. **provisioning-service** — Java/Spring. Owns plan definitions, eligibility rules, and plan activation. It is the source of truth for what a customer's line is configured to use.

No service shares a database with another. No service calls another's database directly. All cross-service communication goes through REST.

**[DEV]** Why REST and not an event bus or messaging queue?

**[AR]** KISS. The agent needs synchronous responses — the customer is waiting. An event-driven approach would require correlation IDs, reply topics, and timeout handling for no benefit in v1. REST gives us predictable latency and simple error propagation. If volume grows and we need async processing (e.g., batch dispute resolution), we revisit in v2.

> **Decision D-A:** Three services (agent-service, billing-service, provisioning-service). No shared databases. Synchronous REST for inter-service communication in v1.

---

## Topic 2: Java Service Boundaries

**[DEV]** Both Java services are Spring-based, but you mentioned different flavors — why?

**[AR]** The billing service handles high-volume read queries — invoice lookups, usage aggregations, payment status checks. These are I/O-bound operations hitting PostgreSQL. Spring WebFlux with reactive streams (Project Reactor) lets us handle concurrent requests without blocking threads, which matters under load.

The provisioning service handles lower-frequency, write-heavy operations — checking eligibility, scheduling or immediately applying plan changes. These are simpler transactional operations. Standard Spring MVC (blocking, thread-per-request) is perfectly adequate and much simpler to reason about and test. No need for reactive complexity where it adds no value.

**[DEV]** Should both services share a single PostgreSQL instance with separate schemas, or separate instances?

**[AR]** Separate schemas within a single Postgres instance for local development — simpler Docker Compose setup. In production, separate instances are preferred for isolation, but that's an infrastructure concern outside v1 scope. The schema-per-service boundary enforces that neither service can reach into the other's tables.

**[DEV]** Database migrations?

**[AR]** Flyway in both services. Migrations live in `src/main/resources/db/migration` per service and run at startup. This keeps schema evolution versioned and reproducible.

> **Decision D-B:** Billing Service = Spring WebFlux (reactive) for high-volume reads. Provisioning Service = Spring MVC (blocking) for transactional writes. Separate PostgreSQL schemas per service. Flyway for migrations in both.

---

## Topic 3: Python Agent Design

**[DEV]** What's the internal structure of the agent-service? How does LangChain fit in?

**[AR]** The agent uses LangChain's ReAct (Reasoning + Acting) pattern. The LLM reasons about what the customer wants, decides which tool to call, calls it, observes the result, and reasons again until it has enough to respond. This loop is a natural fit for the multi-step scenarios in our requirements (e.g., "Why is my bill high?" → fetch invoice → fetch prior invoice → compare → respond).

Each user story maps to one or more Python tool functions:

| Tool | Calls |
|---|---|
| `get_current_invoice` | `GET /api/v1/billing/invoices/current` |
| `get_invoice_comparison` | `GET /api/v1/billing/invoices/comparison` |
| `file_dispute` | `POST /api/v1/billing/disputes` |
| `get_dispute_status` | `GET /api/v1/billing/disputes/{id}` |
| `get_payment_status` | `GET /api/v1/billing/payments/status` |
| `get_eligible_plans` | `GET /api/v1/provisioning/plans/eligible` |
| `change_plan` | `POST /api/v1/provisioning/plans/change` |
| `escalate_to_agent` | Internal — triggers handoff flow |

Each tool is a simple Python function decorated with LangChain's `@tool`. No abstraction layers on top — just functions. KISS.

**[DEV]** Where does customer authentication happen?

**[AR]** At the FastAPI boundary. The customer sends a JWT with every request. The FastAPI middleware validates it and extracts `customer_id`. All downstream tool calls include `customer_id` as a parameter — the Java services trust calls from agent-service and verify only that `customer_id` in the request matches what they have in the DB.

**[DEV]** How does the agent pre-load customer context at session start (as required by D-6)?

**[AR]** When a new chat session is created, the FastAPI endpoint calls `get_current_invoice` and `get_eligible_plans` eagerly before the first user message is processed. The results are injected into the LangGraph session state as the initial context. The agent's system prompt also includes a rendered summary of this context, so the LLM starts every session already knowing the customer's plan and current bill.

> **Decision D-C:** ReAct agent with one tool function per action. Tools are plain Python functions decorated with `@tool` — no extra abstraction. Customer context pre-loaded into LangGraph state at session start. JWT validated at FastAPI boundary; `customer_id` passed as parameter to all tools.

---

## Topic 4: Data Model

**[DEV]** What are the key entities each service owns?

**[AR]** Keep it focused on what the requirements actually demand.

**Billing Service (PostgreSQL schema: `billing`)**
- `customers` — id, account_status, delinquency_flag, delinquency_threshold
- `invoices` — id, customer_id, billing_period_start, billing_period_end, total_amount, due_date, payment_status, created_at
- `invoice_line_items` — id, invoice_id, category (PLAN_FEE | DATA | VOICE | SMS | TAX | ONE_TIME), description, amount
- `payments` — id, customer_id, amount, status (PAID | PENDING | OUTSTANDING), processed_at, last_updated_at
- `disputes` — id, customer_id, invoice_id, line_item_id, reason, status (OPEN | RESOLVED | REJECTED), reference_number, created_at

**Provisioning Service (PostgreSQL schema: `provisioning`)**
- `plans` — id, name, tier, monthly_fee, data_allowance_gb, voice_minutes, sms_count, regions[], requires_5g
- `customer_lines` — id, customer_id, current_plan_id, scheduled_plan_id, scheduled_effective_date, network_flags[]
- `plan_changes` — id, customer_line_id, from_plan_id, to_plan_id, change_type (UPGRADE | DOWNGRADE), effective_date, status

**[DEV]** Should we have a shared `customers` table?

**[AR]** No. Each service holds only the customer attributes it needs. The billing service holds account/payment state. The provisioning service holds line configuration. `customer_id` is the shared key — nothing more. Duplicating a few fields is intentional; a shared table would couple the services.

> **Decision D-D:** Each service owns its PostgreSQL schema. No shared tables. `customer_id` (UUID) is the only cross-service reference. Entities scoped strictly to what current requirements need — no speculative columns.

---

## Topic 5: Conversational Memory

**[DEV]** Requirements say session-scoped memory. What's the implementation?

**[AR]** LangGraph with an in-process state graph. Each chat session gets a `session_id` (UUID generated at session start). LangGraph stores the message history and the pre-loaded customer context in a Python dict keyed by `session_id`. No external store in v1.

**[DEV]** What happens if the agent-service restarts mid-session?

**[AR]** The session is lost and the customer starts fresh. This is an acceptable trade-off for v1. Adding Redis as a session store is the natural v2 step, but introducing it now violates YAGNI — we'd be building infrastructure for a failure mode that won't happen at v1 scale with Docker Compose.

**[DEV]** How long do sessions live?

**[AR]** 30-minute idle timeout. If no message is received in 30 minutes, the session state is evicted from memory. The customer is informed on their next message that the session has expired and they need to start a new one.

> **Decision D-E:** LangGraph with in-process dict store. Session keyed by UUID. 30-minute idle timeout. No Redis in v1 (YAGNI). Session loss on restart is accepted.

---

## Topic 6: Observability

**[DEV]** How do we observe the system in production?

**[AR]** Two planes of observability, one per layer:

**Python agent — LangSmith**
LangSmith traces every ReAct loop: which tools were called, in what order, what the LLM reasoned, how long each step took. This is critical for debugging agent misbehaviour (wrong tool selected, hallucinated response, etc.). Set `LANGCHAIN_TRACING_V2=true` and provide a `LANGCHAIN_API_KEY` in the environment.

**Java services — Micrometer → Prometheus → Grafana**
Both Spring services include `spring-boot-actuator` and `micrometer-registry-prometheus`. Key metrics: HTTP request latency per endpoint, DB query duration, JVM heap, and active connections. Prometheus scrapes `/actuator/prometheus`. Grafana dashboards visualise the data. Both Prometheus and Grafana run as services in Docker Compose.

**[DEV]** Logging?

**[AR]** Structured JSON logs in both layers. Java: Logback with `logstash-logback-encoder`. Python: `structlog`. Log `customer_id` and `session_id` on every log line for correlation — but never log invoice amounts, payment details, or any PII beyond the ID.

> **Decision D-F:** LangSmith for agent traces (ReAct loop visibility). Micrometer → Prometheus → Grafana for Java service metrics. Structured JSON logging with `customer_id` + `session_id` correlation. No PII in logs.

---

## Topic 7: Deployment

**[DEV]** What's the local development setup?

**[AR]** Docker Compose orchestrates all services locally:
- `billing-service` (port 8081)
- `provisioning-service` (port 8082)
- `agent-service` (port 8000)
- `postgres` (port 5432, two schemas)
- `prometheus` (port 9090)
- `grafana` (port 3000)

Each Java service mounts its source for live reload via Spring DevTools. The Python service mounts its source and runs with `uvicorn --reload`.

**[DEV]** How do we handle environment-specific config?

**[AR]** `.env` file at the repo root for local dev, injected into Docker Compose via `env_file`. Never committed to git. Each service reads its config from environment variables only — no hard-coded URLs or credentials. Spring Boot uses `application.yml` with `${ENV_VAR}` substitution; FastAPI uses Pydantic `BaseSettings`.

**[DEV]** What's the production deployment target?

**[AR]** Out of v1 scope. Each service is independently containerised so it can be deployed to any container platform (Kubernetes, ECS, etc.). The Docker Compose setup serves as the reference architecture for production infra teams.

> **Decision D-G:** Docker Compose for local dev. Six services: billing, provisioning, agent, postgres, prometheus, grafana. Config via environment variables only (`.env` file, not committed). Production deployment platform is out of v1 scope.

---

## Summary of Decisions

| ID | Decision |
|---|---|
| D-A | Three independent services. No shared DBs. Synchronous REST inter-service communication. |
| D-B | Billing = Spring WebFlux (reactive). Provisioning = Spring MVC (blocking). Separate PostgreSQL schemas. Flyway migrations. |
| D-C | ReAct agent with plain `@tool` functions. JWT auth at FastAPI boundary. Customer context pre-loaded at session start. |
| D-D | Each service owns its schema. `customer_id` UUID is the only cross-service key. No speculative columns. |
| D-E | LangGraph in-process state. 30-min idle timeout. No Redis in v1. |
| D-F | LangSmith for agent traces. Micrometer → Prometheus → Grafana for Java. Structured JSON logs, no PII. |
| D-G | Docker Compose local dev (6 services). Env-var config only. Production platform out of v1 scope. |
