# Design

## Overview

The Smart Billing Assistant is composed of four independently deployable services: a **web-ui** (nginx static SPA) that provides a browser-based customer chat interface, an **agent-service** (Python/FastAPI) that owns all customer-facing conversation and LangChain orchestration, a **billing-service** (Java/Spring WebFlux) that owns invoices, payments, and disputes, and a **provisioning-service** (Java/Spring MVC) that owns plan definitions and line configuration. The web-ui calls agent-service directly from the browser; the agent-service calls the two Java services over synchronous REST to carry out user requests. All conversational state is held in session-scoped LangGraph memory within the agent-service process. Observability is split by layer: LangSmith traces the agent's reasoning loop; Micrometer feeds Prometheus and Grafana for Java service metrics.

---

## Architecture

### Diagram 1: Logic Flow (User Journey)

```mermaid
sequenceDiagram
    actor Customer
    participant AS as agent-service<br/>(FastAPI + LangChain)
    participant BS as billing-service<br/>(Spring WebFlux)
    participant PS as provisioning-service<br/>(Spring MVC)

    Customer->>AS: POST /chat (JWT + message)
    AS->>AS: Validate JWT, extract customer_id
    AS->>AS: Load session state (LangGraph)

    note over AS: Session start only
    AS->>BS: GET /invoices/current
    AS->>PS: GET /plans/eligible
    BS-->>AS: InvoiceDTO
    PS-->>AS: EligiblePlansDTO

    AS->>AS: ReAct loop begins
    loop Reasoning + Acting
        AS->>AS: LLM reasons about intent
        AS->>BS: Tool call (e.g. get_invoice_comparison)
        BS-->>AS: ComparisonDTO
        AS->>AS: LLM observes result, decides next step
    end

    AS-->>Customer: Natural language response
```

---

### Diagram 2: System Architecture

```mermaid
graph TB
    subgraph Client
        C([Customer Browser])
    end

    subgraph web-ui [:3001]
        WU[nginx\nStatic SPA]
    end

    subgraph agent-service [:8000]
        FA[FastAPI\nJWT Auth]
        LC[LangChain ReAct Agent]
        LG[LangGraph\nSession State]
        T[Tool Functions]
        FA --> LC
        LC --> LG
        LC --> T
    end

    subgraph billing-service [:8081]
        BW[Spring WebFlux]
        BDB[(PostgreSQL\nschema: billing)]
        BW --> BDB
    end

    subgraph provisioning-service [:8082]
        PM[Spring MVC]
        PDB[(PostgreSQL\nschema: provisioning)]
        PM --> PDB
    end

    subgraph Observability
        LS[LangSmith]
        PR[Prometheus]
        GR[Grafana]
        PR --> GR
    end

    C -->|HTTP| WU
    C -->|HTTP + JWT| FA
    T -->|REST| BW
    T -->|REST| PM
    LC -.->|Traces| LS
    BW -.->|/actuator/prometheus| PR
    PM -.->|/actuator/prometheus| PR
```

---

### Technology Stack

| Layer | Technology | Version |
|---|---|---|
| Agent service | Python | 3.11 |
| | FastAPI | 0.110+ |
| | LangChain | 0.2+ |
| | LangGraph | 0.1+ |
| | LangSmith | latest |
| Billing service | Java | 21 |
| | Spring WebFlux | 3.x |
| | Project Reactor | included with WebFlux |
| | Flyway | 9+ |
| Provisioning service | Java | 21 |
| | Spring Boot MVC | 3.x |
| | Flyway | 9+ |
| Database | PostgreSQL | 15 |
| Observability | Micrometer | included with Spring Boot |
| | Prometheus | 2.x |
| | Grafana | 10.x |
| Web UI | nginx | alpine |
| | HTML / vanilla JS | — |
| Infrastructure | Docker | 24+ |
| | Docker Compose | v2 |

---

### Directory Structure

```
smart-billing-assistant/
├── agent-service/
│   ├── app/
│   │   ├── api/          # FastAPI routers (chat endpoint, health)
│   │   ├── agent/        # LangChain ReAct agent setup, LangGraph state
│   │   └── tools/        # One tool function per action
│   ├── tests/
│   ├── Dockerfile
│   └── pyproject.toml
├── billing-service/
│   ├── src/main/
│   │   ├── java/         # Controllers, services, repositories, domain
│   │   └── resources/
│   │       └── db/migration/   # Flyway SQL migrations
│   ├── src/test/
│   └── Dockerfile
├── provisioning-service/
│   ├── src/main/
│   │   ├── java/
│   │   └── resources/
│   │       └── db/migration/
│   ├── src/test/
│   └── Dockerfile
├── web-ui/
│   ├── app/
│   │   ├── index.html    # Chat UI shell
│   │   └── app.js        # Session + chat JS logic
│   ├── Dockerfile
│   └── nginx.conf
├── docker-compose.yml
├── .env.example
└── docs/
```

---

### Components and Interfaces

#### Backend

**agent-service**
- Owns: customer session lifecycle, LangChain ReAct orchestration, LangGraph session state, JWT validation, escalation logic
- Exposes: `POST /chat` (receive customer message, return assistant response), `POST /chat/session` (start new session), `POST /auth/demo-token` (issue demo JWT; active only when `DEMO_MODE=true`), `GET /health`
- Calls: billing-service and provisioning-service via HTTP using `httpx` async client
- CORS middleware enabled; browser calls accepted from all origins in v2 (restrict to web-ui origin in production)

**billing-service**
- Owns: invoices, invoice line items, payments, disputes, customer account/delinquency status
- Built with Spring WebFlux for non-blocking reactive I/O
- Exposes REST API documented via SpringDoc OpenAPI (Swagger UI at `/swagger-ui.html`)

**provisioning-service**
- Owns: plan catalogue, eligibility rules, customer line configuration, plan change scheduling
- Built with Spring MVC (blocking) for straightforward transactional writes
- Exposes REST API documented via SpringDoc OpenAPI

#### Frontend

**web-ui**
- Owns: browser-side session lifecycle, JWT storage (in-memory), chat message rendering
- Served by: nginx (alpine) as static files on port 3001; stateless — no server-side logic
- Calls (from browser JS): `POST /auth/demo-token` to obtain a demo JWT, then `POST /chat/session` and `POST /chat` directly against agent-service

#### REST API Contract

**agent-service** (`http://agent-service:8000`)

| Method | Path | Description |
|---|---|---|
| `POST` | `/chat/session` | Create a new session; returns `session_id` |
| `POST` | `/chat` | Send a message; returns assistant response |
| `POST` | `/auth/demo-token` | Issue a demo JWT for a given `customer_id` (`DEMO_MODE=true` only) |
| `GET` | `/health` | Health check |

**billing-service** (`http://billing-service:8081/api/v1`)

| Method | Path | Description |
|---|---|---|
| `GET` | `/billing/invoices/current?customerId=` | Latest invoice with line items |
| `GET` | `/billing/invoices/comparison?customerId=` | Current vs. prior cycle comparison |
| `GET` | `/billing/payments/status?customerId=` | Payment status + last_updated timestamp |
| `POST` | `/billing/disputes` | File a new dispute ticket |
| `GET` | `/billing/disputes/{disputeId}` | Get dispute status by ID |
| `GET` | `/billing/customers/{customerId}/status` | Account status + delinquency flag |

**provisioning-service** (`http://provisioning-service:8082/api/v1`)

| Method | Path | Description |
|---|---|---|
| `GET` | `/provisioning/plans/eligible?customerId=` | Plans available for the customer's line |
| `POST` | `/provisioning/plans/change` | Request upgrade or downgrade |
| `GET` | `/provisioning/lines/{customerId}` | Current plan + scheduled change |

---

### Testing Strategy

#### Unit Tests
- **Java (JUnit 5 + Mockito):** Test service layer logic in isolation. Mock repository calls. Cover all business rules (dispute window, delinquency block, downgrade scheduling).
- **Python (pytest):** Test each tool function in isolation with mocked `httpx` responses. Test agent routing logic with mocked LLM responses.

#### Integration Tests
- **Java (Spring Boot Test + WireMock):** Start the full Spring context against a real PostgreSQL test container (Testcontainers). WireMock stubs any outbound HTTP calls. Test each REST endpoint end-to-end.
- **Python (pytest + httpx test client):** Start the FastAPI app in test mode. Mock Java service responses via `httpx` respx fixtures. Test the full chat flow from POST /chat to tool execution.

#### Acceptance Tests (BDD)
- Gherkin feature files map 1:1 to the scenarios in [REQUIREMENTS.md](REQUIREMENTS.md).
- Java: Cucumber-Spring.
- Python: pytest-bdd.
- Each scenario exercises the full stack (agent → Java service → DB) in a Docker Compose test environment.

#### Regression Tests
- The full unit, integration, and BDD acceptance test suites are re-run on every pull request via CI before merge.
- Any bug fix must be accompanied by a new test that reproduces the defect before the fix is applied (Red), then passes after (Green). This prevents the same defect from recurring.
- After a new feature is merged, the previously passing test suite for all other user stories must continue to pass in full — no story is considered safe unless it is covered by an automated test that runs in CI.
- Non-functional regression: billing-service endpoint p95 latency and agent-service end-to-end response time are recorded as baseline metrics in Grafana after each release. Significant deviations in subsequent releases trigger investigation before deployment proceeds.

---

### Security Considerations

- **Customer authentication:** JWT validated at the FastAPI boundary on every request. Token must include `customer_id` claim. Expired or invalid tokens return `401`.
- **Internal service trust:** agent-service includes a shared secret header (`X-Internal-Token`) on all calls to billing-service and provisioning-service. Java services reject requests missing this header.
- **Data exposure:** Raw CDR records are never returned by billing-service. Usage data is always aggregated per category before leaving the service (enforced at the repository layer).
- **Logging:** `customer_id` and `session_id` are logged for correlation. Invoice amounts, payment details, and all other financial PII are never written to logs.

---

### Performance Considerations

- **billing-service** uses Spring WebFlux (Project Reactor) to handle concurrent invoice and payment queries without blocking threads. This is the highest-read-volume service.
- **provisioning-service** uses Spring MVC. Plan changes are infrequent and transactional — blocking I/O is acceptable.
- **agent-service** uses `httpx` async client for all tool calls, keeping the FastAPI event loop non-blocking during LangChain tool execution.
- **Database:** HikariCP connection pool (default Spring Boot configuration) for both Java services. No query caching in v1.
- **No CDN, no cache layer in v1.** Payment status has a known overnight batch lag — this is a business constraint, not a performance optimisation opportunity.

---

### Deployment Configuration

**Local development (Docker Compose):**

| Service | Port | Notes |
|---|---|---|
| web-ui | 3001 | nginx serving static HTML/JS; browser JS calls agent-service directly |
| agent-service | 8000 | uvicorn --reload, source mounted |
| billing-service | 8081 | Spring DevTools live reload |
| provisioning-service | 8082 | Spring DevTools live reload |
| postgres | 5432 | Two schemas: `billing`, `provisioning` |
| prometheus | 9090 | Scrapes both Java services |
| grafana | 3000 | Pre-configured datasource + dashboards |

Configuration is provided exclusively via environment variables. A `.env.example` file documents all required variables. The `.env` file is git-ignored.

**Production:** Each service is independently containerised. Production deployment target (Kubernetes, ECS, etc.) is out of v1 scope.

---

**CI/CD Pipeline (GitHub Actions):**

```mermaid
flowchart LR
    A([Local: Green\nfeat/fix commit]) --> B[git push\nfeature branch]
    B --> C[ci.yml\ntriggers on push]
    C --> D[test-billing-service\ntest-provisioning-service\ntest-agent-service\nin parallel\npath-filtered]
    D --> G([Open PR\nto main])
    G --> H[ci.yml\ntriggers on PR]
    H --> D2[tests + sast + dast\non PR]
    D2 --> I[CI green +\ncode review]
    I --> J[Merge to main]
    J --> K[release.yml\ntriggers]
    K --> L([Semantic Release\nGitHub Release + tag])
```

| Commit prefix | Version bump | GitHub Release created? |
|---|---|---|
| `feat:` | minor (0.X.0) | Yes |
| `fix:` | patch (0.0.X) | Yes |
| `BREAKING CHANGE:` footer | major (X.0.0) | Yes |
| `docs:`, `refactor:`, `chore:` | none | No |

CI workflow files: [`.github/workflows/ci.yml`](../.github/workflows/ci.yml) (tests + SAST + DAST on PRs), [`.github/workflows/release.yml`](../.github/workflows/release.yml) (Semantic Release on merge to main)
Dependency scanning: [`.github/dependabot.yml`](../.github/dependabot.yml) (weekly, all four ecosystems)

---

### Trade-Offs

| Decision | Chosen | Alternative | Reason |
|---|---|---|---|
| Language split | Python + Java | Single language (Python or Java) | Python is the natural home for LangChain; Java for high-volume BSS data services. Domain fit outweighs polyglot overhead. |
| Agent pattern | LangChain ReAct | Structured routing / decision tree | ReAct handles the open-ended multi-step nature of billing queries without hardcoding every flow. Risk: LLM may choose wrong tool; mitigated by LangSmith tracing. |
| Session state | LangGraph in-process | Redis session store | Redis adds operational complexity with no v1 benefit. In-process state is lost on restart — accepted for v1 scale. |
| Inter-service comms | REST (sync) | Message queue (async) | Customer is waiting in real time. Async messaging adds correlation complexity for no throughput benefit at v1 scale. |
| Dispute handling | Flag-only | Auto-reversal | Auto-reversal requires Revenue Assurance approval workflow out of scope for v1. Flag-only is safe and sufficient. |

---

## Design History Notes (Discussion between Architect and The Developers)

- **Session:** [DESIGN — Architect Discussion (2026-03-07)](sessions/DESIGN.md)

- **Summary of decisions established:**
  - **D-A — System decomposition:** Three independent services (agent-service, billing-service, provisioning-service) with no shared databases. Synchronous REST is the inter-service communication pattern in v1.
  - **D-B — Java service boundaries:** billing-service uses Spring WebFlux (reactive) for high-volume read queries; provisioning-service uses Spring MVC (blocking) for simpler transactional writes. Each service owns a separate PostgreSQL schema. Flyway handles migrations in both.
  - **D-C — Agent design:** LangChain ReAct agent with one plain `@tool` function per action. JWT validated at the FastAPI boundary; `customer_id` passed as parameter to all tools. Customer context (current invoice + eligible plans) pre-loaded into LangGraph state at session start.
  - **D-D — Data model:** Each service owns its schema exclusively. `customer_id` (UUID) is the only cross-service reference. Entities are scoped strictly to what current requirements demand — no speculative columns.
  - **D-E — Memory:** LangGraph in-process session state keyed by session UUID. 30-minute idle timeout. No Redis in v1 (YAGNI). Session loss on process restart is accepted.
  - **D-F — Observability:** LangSmith traces every agent ReAct loop. Micrometer exports metrics to Prometheus, visualised in Grafana. Structured JSON logs in both layers; `customer_id` + `session_id` for correlation; no financial PII in logs.
  - **D-G — Deployment:** Docker Compose for local dev with six services. All configuration via environment variables (`.env` file, git-ignored). Production deployment platform is out of v1 scope.

- **Session:** [CI/CD — Architect Discussion (2026-03-08)](sessions/CI_CD.md)

- **Summary of decisions established:**
  - **D-H — CI triggers:** CI runs on push to any non-main branch and on PRs to main. Direct push to main is not permitted.
  - **D-I — Release automation:** Semantic Release handles versioning and GitHub Release creation on merge to main. `pom.xml` and `pyproject.toml` version fields are not manually bumped.
  - **D-J — SCA cadence:** GitHub Dependabot runs weekly across Maven (×2), pip, and github-actions ecosystems. Dependabot PRs must pass CI before merge.

- **Session:** CI Optimization & Workflow Automation — Part 1 (2026-03-09)

- **Summary of decisions established:**
  - **D-K — CI minutes strategy:** Path-based filtering via `dorny/paths-filter` added to `ci.yml`. Each test job runs only when its service directory (`billing-service/`, `provisioning-service/`, `agent-service/`) or shared config files (`.github/workflows/ci.yml`, `docker-compose.yml`) change. A `changes` job runs first and sets outputs; test jobs use `needs: [changes]` and `if:` conditions.
  - **D-L — SAST scope:** SAST (SonarQube) restricted to `pull_request` events only. Running it on every WIP push consumed CI minutes with zero benefit.
  - **D-M — Concurrency cancellation:** A workflow-level `concurrency` group (`${{ github.workflow }}-${{ github.ref }}`, `cancel-in-progress: true`) cancels superseded runs on the same branch when a new push arrives.
  - **D-N — Gate job:** A `gate` job (`if: always()`) aggregates all three test job results and acts as the single required status check for branch protection. This prevents skipped jobs from blocking PRs when only one service's files changed.
  - **D-O — Claude CI feedback loop:** CLAUDE.md Task Completion Protocol updated to an 8-step automated loop: implement → local tests → commit → open PR → watch CI (`gh pr checks --watch`) → on failure, fetch logs (`gh run view --log-failed`), fix, re-push (max 3 attempts) → report green to user. User retains manual merge authority.
  - **D-P — CLAUDE.md trimming:** Removed "Planned Architecture" and "Documentation Templates" sections (duplicated `docs/DESIGN.md`); removed inline definitions of KISS/YAGNI/SOLID and TDD/Pair Programming theory (pre-trained knowledge). Retained only project-specific enforcement rules and tool references.
  - **D-Q — README update rule:** CLAUDE.md now requires `README.md` to be updated (following `docs/templates/README_TEMPLATE.md`) in the same commit as any task that changes user-visible behavior, ensuring the release artifact is always self-documenting.

- **Session:** CI Optimization — Part 2: DAST Decoupling (2026-03-09)

- **Summary of decisions established:**
  - **D-R — DAST cadence (superseded by D-Z):** DAST removed from `ci.yml` entirely and moved to a dedicated `dast.yml` workflow. Triggers: `push` to `main` path-filtered to `agent-service/**`, `billing-service/**`, `provisioning-service/**` (auto-runs after each service task merges) + weekly schedule (Monday 02:00 UTC) + `workflow_dispatch`. Rationale: `docker compose up --wait --timeout 120` wasted ~4 minutes per PR on a stack that doesn't exist yet; ZAP has zero value before Task 05 (agent-service foundation). Path filter ensures DAST fires automatically on service task merges without running on docs/CI-only changes. Re-integration into `ci.yml` as a PR check deferred until all Tasks 03–13 are complete.

- **Session:** Local Workflow Automation — Claude Code Hooks (2026-03-11)

- **Summary of decisions established:**
  - **D-S — Conventional Commit linter hook:** A `PostToolUse` hook on `Bash` reads `git log -1 --format=%s` after every commit command and validates the subject against the Conventional Commits pattern (`^(feat|fix|docs|refactor|chore|test|ci|perf|build)(\(.+\))!?: .+`). Emits a warning (exit 0, non-blocking) if the pattern does not match. `PostToolUse` chosen over `PreToolUse` to avoid HEREDOC parsing edge cases — the commit already exists when the hook fires, so `git log` reads the actual stored message. Script: `.claude/hooks/check-conventional-commit.sh`.
  - **D-T — Version bump guard hook:** A `PreToolUse` hook on `Edit|Write` intercepts any edit to `pom.xml` or `pyproject.toml` and inspects the incoming content for version field changes (`<version>X.Y.Z</version>` in XML; `^version = "X.Y.Z"` in TOML). If the version value changes, exits with code 2 (blocks the edit) and prints a message referencing Semantic Release. Legitimate edits to these files (adding dependencies, updating plugin config) are not affected. Script: `.claude/hooks/guard-version-bump.sh`.
  - **D-U — Auto-test runner rejected:** A `PostToolUse` hook triggering `./gradlew test` on every file edit was proposed and rejected. Rationale: Gradle cold-starts at ~30s; running it on every intermediate edit during TDD would flood context with noise and remove intentional TDD checkpoints. The benefit does not exceed the friction cost (YAGNI).
  - **D-V — GitHub MCP rejected:** Adding the GitHub MCP server for structured CI log access was proposed and rejected. Rationale: `gh` CLI is already pre-authorized in `.claude/settings.json` and its text output is reliably parseable. Adding a separate OAuth auth flow for marginal JSON structure gains is YAGNI on a solo v1 project.
  - **D-W — `/loop` skill for CI polling:** The existing `loop` skill (`/loop 2m gh pr checks`) is the recommended approach for CI monitoring after PR creation. Zero configuration; already available. Replaces the blocking `gh pr checks --watch` pattern, freeing Claude to respond during CI execution.

- **Session:** Local Validation Gate — Product Workflow (2026-03-11)

- **Summary of decisions established:**
  - **D-X — Local validation before commit (`feat:` tasks only):** CLAUDE.md Task Completion Protocol gains a mandatory step 3 triggered exclusively on `feat:` task completions (user story implementations). Claude starts the full Docker Compose stack (`docker compose up --wait`), presents a short validation checklist derived from the user story's acceptance criteria (which endpoints to call, what inputs to use, what response to expect), and waits for the user to interact with the running system as a real customer. If the user finds issues, Claude fixes and re-validates before proceeding to commit. Once confirmed, Claude tears down the stack (`docker compose down`) and continues to step 4 (commit). This gate has no CI/CD component — it is a local, pre-commit human-in-the-loop checkpoint that catches functional and UX issues before they are persisted to GitHub. `fix:`, `docs:`, `refactor:`, and `chore:` tasks bypass step 3 entirely, preserving fast iteration on non-functional changes.

- **Session:** Automated Local Validation — Eliminating the Relay (2026-03-13)

- **Summary of decisions established:**
  - **D-Y — Automated validation replaces manual checklist:** Step 3 of the Task Completion Protocol is updated. Instead of presenting a checklist and waiting for the user to relay results, Claude: (1) reads auth credentials from `.env` (INTERNAL_TOKEN, JWT_SECRET) and looks up the demo customer ID from the DB; (2) executes every acceptance scenario as HTTP calls with programmatic assertions on status codes, response fields, and DB state; (3) for agent-service LLM scenarios, asserts keyword presence in responses (retries once after 30 s on 429, marks as SKIPPED if still rate-limited); (4) presents a structured pass/fail table; (5) keeps the stack running and waits for user confirmation before tearing down — the user is free to explore but is not required to relay any output. If any scenario fails, Claude fixes and re-runs automatically (max 3 cycles). Rationale: the prior "relay" model required the user to copy-paste curl output and report results verbally, adding friction and context-switching cost. The automated model makes the validation observable without burdening the user.

- **Session:** CI Pipeline Simplification (2026-03-14)

- **Summary of decisions established:**
  - **D-Z — CI consolidation (supersedes D-R):** `dast.yml` deleted; DAST re-integrated into `ci.yml` as a non-blocking job running on PRs to `main` when service files change (path filter: `billing-service/**`, `provisioning-service/**`, `agent-service/**`). All tasks 03–13 are now complete, so the "deferred until stack exists" condition from D-R is lifted. `continue-on-error: true` and `fail_action: false` are preserved — DAST findings appear as ZAP report artifacts but do not block merge. The `gate` job remains gated on tests only, not SAST or DAST. `workflow_dispatch` removed from `ci.yml` (no longer needed; branches can be retriggered by a push). `release.yml` stripped of its three duplicate test jobs — it now runs only Semantic Release on merge to `main`, eliminating the double test run that previously occurred (once on PR, once post-merge). Automated GitHub Releases and changelogs are preserved.

- **Session:** v2 Planning — Customer Chat UI & Python Linting (2026-03-26)

- **Summary of decisions established:**
  - **D-AA — web-ui technology:** Plain HTML + vanilla JS over React. No build toolchain needed; KISS principle. A single `index.html` + `app.js` served by nginx:alpine is sufficient for the demo use case. React adds npm tooling overhead with no benefit at this scope.
  - **D-AB — CORS policy:** `CORSMiddleware` added to agent-service allowing all origins (`*`) in v2. The web-ui serves static files; the browser JS calls agent-service directly on a different port. In production, origins should be restricted to the deployed web-ui domain.
  - **D-AC — Demo token endpoint:** `POST /auth/demo-token` issues HS256 JWTs signed with `JWT_SECRET`, guarded by a `DEMO_MODE` env flag (returns 403 if false). This avoids embedding `JWT_SECRET` in the browser while keeping the demo self-contained. Not intended for production use.
  - **D-AD — Python linting: ruff + mypy:** `ruff` is selected as the lint + format tool (replacing the flake8 + isort + black trio — same coverage, single binary, significantly faster). `mypy` added for static type checking scoped to `app/` with `ignore_missing_imports = true` to suppress noise from untyped third-party libraries (LangChain, LangGraph, LangSmith). Both tools are wired into the CI `test-agent-service` job as steps before pytest. No user story required — recorded here as an engineering quality decision.
