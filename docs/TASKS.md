# Tasks

---

## Task 01: Repository & Service Scaffolding
### Reference: [US-01:S1](REQUIREMENTS.md#user-story-01--view-current-invoice), [US-02:S1](REQUIREMENTS.md#user-story-02--understand-bill-breakdown), [US-03:S1](REQUIREMENTS.md#user-story-03--dispute-a-charge), [US-04:S1](REQUIREMENTS.md#user-story-04--request-a-plan-change), [US-05:S1](REQUIREMENTS.md#user-story-05--check-payment-status), [US-06:S1](REQUIREMENTS.md#user-story-06--contextual-follow-up-questions)
- ST-01: Create root directory structure: `billing-service/`, `provisioning-service/`, `agent-service/`, `docs/`
- ST-02: Initialise `billing-service` as a Spring Boot (WebFlux) Maven/Gradle project (Java 21)
- ST-03: Initialise `provisioning-service` as a Spring Boot (MVC) Maven/Gradle project (Java 21)
- ST-04: Initialise `agent-service` as a Python project with `pyproject.toml` (Python 3.11)
- ST-05: Add `Dockerfile` to each service
- ST-06: Create root `.env.example` documenting all required environment variables
- ST-07: Add `.env` to `.gitignore`

---

## Task 02: Docker Compose & Infrastructure Services
### Reference: [US-01:S1](REQUIREMENTS.md#user-story-01--view-current-invoice), [US-02:S1](REQUIREMENTS.md#user-story-02--understand-bill-breakdown), [US-03:S1](REQUIREMENTS.md#user-story-03--dispute-a-charge), [US-04:S1](REQUIREMENTS.md#user-story-04--request-a-plan-change), [US-05:S1](REQUIREMENTS.md#user-story-05--check-payment-status), [US-06:S1](REQUIREMENTS.md#user-story-06--contextual-follow-up-questions)
- ST-01: Write `docker-compose.yml` with all six services: `billing-service` (8081), `provisioning-service` (8082), `agent-service` (8000), `postgres` (5432), `prometheus` (9090), `grafana` (3000)
- ST-02: Configure `postgres` service with two schemas: `billing` and `provisioning`
- ST-03: Configure Prometheus `prometheus.yml` to scrape `/actuator/prometheus` on both Java services
- ST-04: Provision a basic Grafana datasource pointing to Prometheus
- ST-05: Mount source directories for hot-reload (`uvicorn --reload`, Spring DevTools)
- ST-06: Verify all services start and pass health checks with `docker compose up`

---

## Task 03: billing-service Foundation
### Reference: [US-01:S1](REQUIREMENTS.md#user-story-01--view-current-invoice), [US-01:S2](REQUIREMENTS.md#user-story-01--view-current-invoice), [US-02:S1](REQUIREMENTS.md#user-story-02--understand-bill-breakdown), [US-03:S1](REQUIREMENTS.md#user-story-03--dispute-a-charge), [US-05:S1](REQUIREMENTS.md#user-story-05--check-payment-status)
- ST-01: Add dependencies: `spring-boot-starter-webflux`, `spring-boot-starter-data-r2dbc`, `r2dbc-postgresql`, `flyway-core`, `springdoc-openapi-webflux-ui`, `spring-boot-starter-actuator`, `micrometer-registry-prometheus`
- ST-02: Write Flyway migration `V1__init_billing_schema.sql`:
  - Tables: `customers`, `invoices`, `invoice_line_items`, `payments`, `disputes`
  - Columns per DESIGN.md data model
  - `category` column as enum: `PLAN_FEE`, `DATA`, `VOICE`, `SMS`, `TAX`, `ONE_TIME`
- ST-03: Configure R2DBC datasource and Flyway to target the `billing` schema
- ST-04: Write `X-Internal-Token` validation filter (reject requests missing the header with `403`)
- ST-05: Expose `/actuator/health` and `/actuator/prometheus`
- ST-06: Write integration test verifying Flyway migrations run cleanly against a Testcontainers PostgreSQL instance

---

## Task 04: provisioning-service Foundation
### Reference: [US-04:S1](REQUIREMENTS.md#user-story-04--request-a-plan-change), [US-04:S2](REQUIREMENTS.md#user-story-04--request-a-plan-change), [US-04:S3](REQUIREMENTS.md#user-story-04--request-a-plan-change), [US-04:S4](REQUIREMENTS.md#user-story-04--request-a-plan-change)
- ST-01: Add dependencies: `spring-boot-starter-web`, `spring-boot-starter-data-jpa`, `postgresql`, `flyway-core`, `springdoc-openapi-starter-webmvc-ui`, `spring-boot-starter-actuator`, `micrometer-registry-prometheus`
- ST-02: Write Flyway migration `V1__init_provisioning_schema.sql`:
  - Tables: `plans`, `customer_lines`, `plan_changes`
  - Columns per DESIGN.md data model
  - Seed data: at least 3 plans across tiers for testing
- ST-03: Configure JPA datasource and Flyway to target the `provisioning` schema
- ST-04: Write `X-Internal-Token` validation filter
- ST-05: Expose `/actuator/health` and `/actuator/prometheus`
- ST-06: Write integration test verifying migrations and seed data against Testcontainers PostgreSQL

---

## Task 05: agent-service Foundation
### Reference: [US-01:S1](REQUIREMENTS.md#user-story-01--view-current-invoice), [US-02:S1](REQUIREMENTS.md#user-story-02--understand-bill-breakdown), [US-03:S1](REQUIREMENTS.md#user-story-03--dispute-a-charge), [US-04:S1](REQUIREMENTS.md#user-story-04--request-a-plan-change), [US-05:S1](REQUIREMENTS.md#user-story-05--check-payment-status), [US-06:S1](REQUIREMENTS.md#user-story-06--contextual-follow-up-questions), [US-06:S2](REQUIREMENTS.md#user-story-06--contextual-follow-up-questions)
- ST-01: Add dependencies: `fastapi`, `uvicorn`, `langchain`, `langgraph`, `langsmith`, `httpx`, `python-jose` (JWT), `pydantic-settings`, `pytest`, `pytest-asyncio`, `respx`
- ST-02: Implement `POST /chat/session` — creates session UUID, initialises LangGraph state, returns `session_id`
- ST-03: Implement `POST /chat` — validates JWT (extracts `customer_id`), loads session state, invokes ReAct agent, returns response
- ST-04: Implement JWT validation middleware: verify signature, extract `customer_id` claim, return `401` on failure
- ST-05: Configure `httpx.AsyncClient` with `X-Internal-Token` header injected on all outbound calls to Java services
- ST-06: Implement 30-minute idle session timeout and eviction
- ST-07: Write pytest unit tests for JWT validation (valid token, expired token, missing token)
- ST-08: Write pytest integration test for `POST /chat/session` and a basic `POST /chat` round-trip (mocked LLM + mocked Java services via respx)

---

## Task 06: US-01 — View Current Invoice
### Reference: [US-01:S1](REQUIREMENTS.md#user-story-01--view-current-invoice), [US-01:S2](REQUIREMENTS.md#user-story-01--view-current-invoice), [US-01:S3](REQUIREMENTS.md#user-story-01--view-current-invoice)
- ST-01: **billing-service:**
  - Write failing unit test for `InvoiceService.getCurrentInvoice(customerId)` covering: invoice found (S1), no invoice for current cycle (S2), account suspended (S3)
  - Implement `InvoiceService.getCurrentInvoice` with reactive R2DBC queries
  - Write `GET /api/v1/billing/invoices/current?customerId=` controller with OpenAPI annotations
  - Write failing integration test (Testcontainers + WebTestClient) for all three scenarios
  - Implement until all integration tests pass; refactor
- ST-02: **agent-service:**
  - Write failing pytest unit test for `get_current_invoice(customer_id)` tool (mock httpx responses for S1, S2, S3)
  - Implement `get_current_invoice` tool decorated with `@tool`
  - Inject tool into ReAct agent tool list
  - Write failing pytest integration test: `POST /chat` with "What is my current bill?" triggers `get_current_invoice` and returns a natural language summary
  - Implement until passing; refactor

---

## Task 07: US-02 — Understand Bill Breakdown
### Reference: [US-02:S1](REQUIREMENTS.md#user-story-02--understand-bill-breakdown), [US-02:S2](REQUIREMENTS.md#user-story-02--understand-bill-breakdown), [US-02:S3](REQUIREMENTS.md#user-story-02--understand-bill-breakdown)
- ST-01: **billing-service:**
  - Write Flyway migration for any additional columns needed for prior-cycle comparison
  - Write failing unit test for `InvoiceService.getInvoiceComparison(customerId)` covering: overage detected (S1), one-time charge detected (S2), no anomaly (S3)
  - Implement comparison logic: query current and previous invoice, compute delta per line-item category, flag overages (usage > allowance) and one-time charges
  - Write `GET /api/v1/billing/invoices/comparison?customerId=` controller
  - Write failing integration test for all three scenarios; implement until passing; refactor
- ST-02: **agent-service:**
  - Write failing pytest unit test for `get_invoice_comparison(customer_id)` tool
  - Implement `get_invoice_comparison` tool
  - Write failing pytest integration test: "Why is my bill so high?" triggers `get_invoice_comparison` and returns an explanation including delta amounts
  - Implement until passing; refactor

---

## Task 08: US-03 — Dispute a Charge
### Reference: [US-03:S1](REQUIREMENTS.md#user-story-03--dispute-a-charge), [US-03:S2](REQUIREMENTS.md#user-story-03--dispute-a-charge), [US-03:S3](REQUIREMENTS.md#user-story-03--dispute-a-charge)
- ST-01: **billing-service:**
  - Write failing unit test for `DisputeService.fileDispute(customerId, lineItemId, reason)` covering: valid dispute filed (S1), duplicate dispute blocked (S2), charge outside 90-day window rejected (S3)
  - Implement `DisputeService` with 90-day window check and duplicate detection
  - Write `POST /api/v1/billing/disputes` controller (request body: `customerId`, `invoiceId`, `lineItemId`, `reason`)
  - Write failing unit test for `DisputeService.getDisputeStatus(disputeId)`
  - Implement + write `GET /api/v1/billing/disputes/{disputeId}` controller
  - Write failing integration tests for all scenarios; implement until passing; refactor
- ST-02: **agent-service:**
  - Write failing pytest unit tests for `file_dispute(customer_id, line_item_id, reason)` and `get_dispute_status(dispute_id)` tools
  - Implement both tools
  - Write failing pytest integration test: "I want to dispute this charge" triggers `file_dispute`, returns reference number and 5-business-day SLA
  - Implement until passing; refactor

---

## Task 09: US-04 — Request a Plan Change
### Reference: [US-04:S1](REQUIREMENTS.md#user-story-04--request-a-plan-change), [US-04:S2](REQUIREMENTS.md#user-story-04--request-a-plan-change), [US-04:S3](REQUIREMENTS.md#user-story-04--request-a-plan-change), [US-04:S4](REQUIREMENTS.md#user-story-04--request-a-plan-change)
- ST-01: **provisioning-service:**
  - Write failing unit test for `PlanService.getEligiblePlans(customerId)` covering: plans available (S1/S2), no plans available for region/flags (S3)
  - Implement eligibility check against `customer_lines.network_flags` and `plans.regions`
  - Write `GET /api/v1/provisioning/plans/eligible?customerId=` controller
  - Write failing unit test for `PlanService.changePlan(customerId, planId)` covering: upgrade immediately provisioned (S1), downgrade scheduled for next cycle (S2), delinquency block (S4)
  - Implement `changePlan`: check delinquency flag via billing-service call (use WireMock stub in tests), determine UPGRADE vs. DOWNGRADE, apply immediately or schedule
  - Write `POST /api/v1/provisioning/plans/change` controller
  - Write `GET /api/v1/provisioning/lines/{customerId}` controller
  - Write failing integration tests for S1, S2, S3, S4; implement until passing; refactor
- ST-02: **agent-service:**
  - Write failing pytest unit tests for `get_eligible_plans(customer_id)` and `change_plan(customer_id, plan_id)` tools
  - Implement both tools
  - Write failing pytest integration tests for upgrade (S1), downgrade (S2), ineligible plan (S3), delinquency escalation (S4)
  - Implement until passing; refactor

---

## Task 10: US-05 — Check Payment Status
### Reference: [US-05:S1](REQUIREMENTS.md#user-story-05--check-payment-status), [US-05:S2](REQUIREMENTS.md#user-story-05--check-payment-status), [US-05:S3](REQUIREMENTS.md#user-story-05--check-payment-status)
- ST-01: **billing-service:**
  - Write failing unit test for `PaymentService.getPaymentStatus(customerId)` covering: PAID (S1), PENDING (S2), OUTSTANDING with overdue warning (S3)
  - Implement `PaymentService` including `last_updated_at` timestamp retrieval and overdue detection (compare due date to current date)
  - Write `GET /api/v1/billing/payments/status?customerId=` controller
  - Write failing integration tests for all three states; implement until passing; refactor
- ST-02: **agent-service:**
  - Write failing pytest unit test for `get_payment_status(customer_id)` tool
  - Implement tool; ensure `last_updated` timestamp is included in the tool's return value and surfaced in the agent response
  - Write failing pytest integration test: "Did you receive my payment?" triggers `get_payment_status`; response includes timestamp and dunning warning when overdue
  - Implement until passing; refactor

---

## Task 11: US-06 — Contextual Follow-Up & Session Context Pre-load
### Reference: [US-06:S1](REQUIREMENTS.md#user-story-06--contextual-follow-up-questions), [US-06:S2](REQUIREMENTS.md#user-story-06--contextual-follow-up-questions)
- ST-01: **agent-service:**
  - Write failing pytest unit test for session pre-load: on `POST /chat/session`, `get_current_invoice` and `get_eligible_plans` are called eagerly and their results stored in LangGraph state
  - Implement eager pre-load in session creation handler
  - Write failing pytest unit test verifying that LangGraph state populated from pre-load is available to tools on subsequent turns without re-fetching (S1: implicit reference, S2: multi-turn plan change)
  - Implement LangGraph state passing into tool context
  - Write failing pytest integration test: two-turn conversation — first "What is my bill?", then "Why was it so high?" — second turn resolves correctly from session state without re-calling `get_current_invoice`
  - Implement until passing; refactor
  - Write failing pytest integration test: "I want a cheaper plan" after a bill explanation — agent uses pre-loaded plan context without asking customer for their current plan
  - Implement until passing; refactor

---

## Task 12: Observability
### Reference: [US-01:S1](REQUIREMENTS.md#user-story-01--view-current-invoice), [US-02:S1](REQUIREMENTS.md#user-story-02--understand-bill-breakdown), [US-03:S1](REQUIREMENTS.md#user-story-03--dispute-a-charge), [US-04:S1](REQUIREMENTS.md#user-story-04--request-a-plan-change), [US-05:S1](REQUIREMENTS.md#user-story-05--check-payment-status), [US-06:S1](REQUIREMENTS.md#user-story-06--contextual-follow-up-questions)
- ST-01: **billing-service & provisioning-service:**
  - Verify `micrometer-registry-prometheus` is active and `/actuator/prometheus` returns metrics
  - Add custom metrics: request count and latency per endpoint using `MeterRegistry`
  - Configure structured JSON logging with `logstash-logback-encoder`; include `customerId` MDC field on all log lines; assert no financial amounts are logged
- ST-02: **agent-service:**
  - Set `LANGCHAIN_TRACING_V2=true` and wire `LANGCHAIN_API_KEY` from environment via Pydantic `BaseSettings`
  - Configure `structlog` for structured JSON output; include `customer_id` and `session_id` on every log line
  - Write pytest test asserting that financial PII fields (invoice amounts, payment amounts) are absent from log output
- ST-03: **Docker Compose:**
  - Confirm Prometheus successfully scrapes both Java services
  - Provision Grafana dashboard JSON with panels for HTTP request latency and error rate per service

---

## Task 13: BDD Acceptance Tests
### Reference: [US-01:S1](REQUIREMENTS.md#user-story-01--view-current-invoice), [US-01:S2](REQUIREMENTS.md#user-story-01--view-current-invoice), [US-01:S3](REQUIREMENTS.md#user-story-01--view-current-invoice), [US-02:S1](REQUIREMENTS.md#user-story-02--understand-bill-breakdown), [US-02:S2](REQUIREMENTS.md#user-story-02--understand-bill-breakdown), [US-02:S3](REQUIREMENTS.md#user-story-02--understand-bill-breakdown), [US-03:S1](REQUIREMENTS.md#user-story-03--dispute-a-charge), [US-03:S2](REQUIREMENTS.md#user-story-03--dispute-a-charge), [US-03:S3](REQUIREMENTS.md#user-story-03--dispute-a-charge), [US-04:S1](REQUIREMENTS.md#user-story-04--request-a-plan-change), [US-04:S2](REQUIREMENTS.md#user-story-04--request-a-plan-change), [US-04:S3](REQUIREMENTS.md#user-story-04--request-a-plan-change), [US-04:S4](REQUIREMENTS.md#user-story-04--request-a-plan-change), [US-05:S1](REQUIREMENTS.md#user-story-05--check-payment-status), [US-05:S2](REQUIREMENTS.md#user-story-05--check-payment-status), [US-05:S3](REQUIREMENTS.md#user-story-05--check-payment-status), [US-06:S1](REQUIREMENTS.md#user-story-06--contextual-follow-up-questions), [US-06:S2](REQUIREMENTS.md#user-story-06--contextual-follow-up-questions)
- ST-01: **Java (billing-service & provisioning-service):**
  - Add Cucumber-Spring dependency to both services
  - Write `.feature` files mapping 1:1 to every REQUIREMENTS.md scenario (16 scenarios total)
  - Implement Cucumber step definitions backed by Testcontainers PostgreSQL
  - All scenarios must pass before any story is marked Done
- ST-02: **Python (agent-service):**
  - Add `pytest-bdd` dependency
  - Write `.feature` files for the 6 end-to-end conversation scenarios (one per user story happy path)
  - Implement step definitions using FastAPI test client + respx-mocked Java services
  - All scenarios must pass before any story is marked Done

---

## Task 14: OPS-04 — Python Linting in CI
### Reference: Design decision [D-AD](DESIGN.md#design-history-notes-discussion-between-architect-and-the-developers)
- ST-01: **agent-service:**
  - Add `ruff>=0.4.0` and `mypy>=1.10.0` to `[project.optional-dependencies] dev` in `pyproject.toml`
  - Add `[tool.ruff]` config section: `line-length = 100`, `target-version = "py311"`, `select = ["E", "F", "W", "I"]`
  - Add `[tool.mypy]` config section: `python_version = "3.11"`, `files = ["app"]`, `ignore_missing_imports = true`
  - Run `ruff check . && ruff format --check .` locally; fix all violations in `app/`
  - Run `mypy app` locally; fix all type errors
- ST-02: **CI:**
  - In `.github/workflows/ci.yml`, add two steps to the `test-agent-service` job after "Install dependencies" and before "Run tests":
    - `Lint (ruff)`: `ruff check . && ruff format --check .`
    - `Type check (mypy)`: `mypy app`
  - Verify both steps exit 0 on a clean PR

---

## Task 15: US-07 — Customer Chat UI
### Reference: [US-07:S1](REQUIREMENTS.md#user-story-07--customer-chat-ui), [US-07:S2](REQUIREMENTS.md#user-story-07--customer-chat-ui)
- ST-01: **agent-service:**
  - Add `demo_mode: bool = False` setting to `app/core/config.py`
  - Add `CORSMiddleware` to `app/main.py` (allow_origins=["*"], allow_credentials=True)
  - Write failing pytest unit tests for `POST /auth/demo-token`:
    - `DEMO_MODE=true` + valid `customer_id` → 200, JWT payload contains `customer_id` claim
    - `DEMO_MODE=false` → 403
    - Empty `customer_id` → 400
  - Write integration test asserting `Access-Control-Allow-Origin` header present on `POST /chat/session` response
  - Implement `POST /auth/demo-token` in new file `app/api/auth.py`; JWT signed with `settings.jwt_secret` / `settings.jwt_algorithm`, expiry 1 hour
  - Register auth router in `app/main.py`
  - Implement until all tests pass; refactor
- ST-02: **web-ui:**
  - Create `web-ui/Dockerfile`: `FROM nginx:alpine`; `COPY app/ /usr/share/nginx/html`
  - Create `web-ui/nginx.conf`: serve static files on port 80
  - Create `web-ui/app/index.html`: customer ID input form + chat message thread layout
  - Create `web-ui/app/app.js`: session flow — call `/auth/demo-token` → `/chat/session` → `/chat` per message; render responses; show typing indicator; auto-scroll to latest message
- ST-03: **infrastructure:**
  - Add `web-ui` service to `docker-compose.yml`: port 3001:80, depends on agent-service healthy
  - Update `.env.example`: add `DEMO_MODE=false` with explanatory comment
  - Update `README.md`: add web-ui access (`http://localhost:3001`) to Quickstart and Developer Setup sections
