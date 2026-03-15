# Smart Billing Assistant — AI-Powered Telecom Customer Support Agent

## Project Overview

An AI agent that lets telecom customers query their bills, understand charges, dispute line items, and change plans — all through a natural-language conversation. A Python FastAPI service hosts the LangChain ReAct agent; two Spring Boot microservices (billing and provisioning) own the BSS data.

## Architecture & Tech Stack

```mermaid
graph LR
    C([Customer]) -->|POST /chat JWT| AS

    subgraph agent-service [:8000]
        AS[FastAPI + LangChain ReAct\nLangGraph Session State]
    end

    AS -->|REST + X-Internal-Token| BS
    AS -->|REST + X-Internal-Token| PS

    subgraph billing-service [:8081]
        BS[Spring WebFlux\nR2DBC · PostgreSQL]
    end

    subgraph provisioning-service [:8082]
        PS[Spring MVC\nJPA · PostgreSQL]
    end
```

| Layer | Technology |
|---|---|
| Agent service | Python 3.11, FastAPI 0.110+, LangChain 0.2+, LangGraph 0.1+ |
| Billing service | Java 21, Spring WebFlux 3.x, R2DBC, Flyway |
| Provisioning service | Java 21, Spring MVC 3.x, JPA, Flyway |
| Database | PostgreSQL 15 (schemas: `billing`, `provisioning`) |
| Observability | LangSmith, Micrometer, Prometheus, Grafana |

## Development Process

- TDD: Red → Green → Refactor for all logic
- Conventional Commits (`feat:`, `fix:`, `docs:`, …)
- CI runs on every PR (tests, SAST via SonarQube)
- DAST (OWASP ZAP) runs on merge to main and weekly

## Building and Running

### Pre-requisites

- Docker 24+ and Docker Compose v2
- Java 21 (for local Gradle builds)
- Python 3.11 (for local agent-service development)
- Copy `.env.example` to `.env` and fill in secrets

#### Environment Variables

Copy `.env.example` to `.env`. Most values are pre-configured for Docker Compose — only these require action:

| Variable | How to obtain |
|---|---|
| `INTERNAL_TOKEN` | Any random secret — e.g. `openssl rand -hex 32`. Shared between agent-service and Java services. |
| `JWT_SECRET` | Any random secret — e.g. `openssl rand -hex 32`. Used to sign and verify customer JWTs. |
| `GOOGLE_API_KEY` | [aistudio.google.com](https://aistudio.google.com) → Get API key. Free tier (uses `gemini-2.5-flash`), no credit card required. |
| `LANGCHAIN_API_KEY` | [smith.langchain.com](https://smith.langchain.com) → Settings → API Keys. Optional — set `LANGCHAIN_TRACING_V2=false` to disable tracing. |

#### Instructions

```bash
# 1. Clone the repository
git clone <repo-url>
cd smart-billing-assistant

# 2. Set up environment
cp .env.example .env

# 3. Generate INTERNAL_TOKEN and JWT_SECRET and write them into .env automatically
./scripts/setup-secrets.sh
# Secrets written to .env:
#   INTERNAL_TOKEN=a1b2c3...
#   JWT_SECRET=d4e5f6...

# 4. Fill in the remaining secrets manually in .env:
#    GOOGLE_API_KEY  → https://aistudio.google.com (free, no credit card)
#    LANGCHAIN_API_KEY → https://smith.langchain.com (optional, set LANGCHAIN_TRACING_V2=false to skip)

# 5. Start all services
docker compose up

# 6. Run tests locally (optional)

# agent-service
cd agent-service
python3.11 -m venv .venv && source .venv/bin/activate
pip install -e ".[dev]"
pytest

# billing-service
cd billing-service
./gradlew test

# provisioning-service
cd provisioning-service
./gradlew test
```

#### Calling the API

The agent-service at `http://localhost:8000` is the sole customer entry point.

**Step 1 — Generate a JWT**

All requests require a signed JWT. Run the helper script — it reads `JWT_SECRET` from your `.env` automatically:

```bash
./scripts/generate-token.sh
# eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...
```

Copy the printed token and use it as the `Bearer` value in all subsequent requests. Optionally pass a custom `customer_id`:

```bash
./scripts/generate-token.sh cust-999
```

**Step 2 — Create a session:**

```bash
curl -X POST http://localhost:8000/chat/session \
  -H "Authorization: Bearer <your-jwt>"
# Returns: { "session_id": "uuid..." }
```

**Step 3 — Chat naturally:**

```bash
curl -X POST http://localhost:8000/chat \
  -H "Authorization: Bearer <your-jwt>" \
  -H "Content-Type: application/json" \
  -d '{"session_id": "<session_id>", "message": "What is my current bill?"}'
```

**Example messages you can send:**

| Intent | Example message |
|---|---|
| View current invoice | `"What is my current bill?"` |
| Understand charges | `"Why is my bill so high this month?"` |
| Dispute a charge | `"I want to dispute this data overage charge"` |
| Change plan | `"Show me cheaper plans"` |
| Check payment status | `"Did you receive my payment?"` |
| Follow-up | `"Why was it higher than last month?"` |

#### Observability

| Tool | URL | Notes |
|---|---|---|
| Swagger UI — billing-service | http://localhost:8081/swagger-ui.html | No auth header required — publicly accessible |
| Swagger UI — provisioning-service | http://localhost:8082/swagger-ui.html | No auth header required — publicly accessible |
| Grafana dashboards | http://localhost:3000 | Default credentials: `admin` / `admin` |
| Prometheus | http://localhost:9090 | Scrapes `/actuator/prometheus` on both Java services |
| LangSmith traces | https://smith.langchain.com | Sign in with your account; select the project name set in `LANGCHAIN_PROJECT` (default: `smart-billing-assistant`). Set `LANGCHAIN_TRACING_V2=false` in `.env` to disable. |
| Google AI Studio usage | https://aistudio.google.com | View `gemini-2.5-flash` quota and request history under your API key. |

## API

| Service | Endpoint | Description |
|---|---|---|
| agent-service | `POST /chat/session` | Create a new conversation session (JWT required) |
| agent-service | `POST /chat` | Send a message, receive agent response (JWT required) |
| agent-service | `GET /health` | Health check |
| billing-service | `GET /api/v1/billing/invoices/current` | Latest invoice with line items |
| billing-service | `GET /api/v1/billing/invoices/comparison` | Current vs. prior cycle comparison with overage and one-time charge flags |
| billing-service | `GET /api/v1/billing/payments/status` | Payment status (PAID / PENDING / OUTSTANDING); includes `lastUpdatedAt` timestamp and `overdue` flag when past due |
| billing-service | `GET /api/v1/billing/disputes/{disputeId}` | Dispute status by ID |
| billing-service | `POST /api/v1/billing/disputes` | File a dispute |
| provisioning-service | `GET /api/v1/provisioning/plans/eligible` | Eligible plans |
| provisioning-service | `POST /api/v1/provisioning/plans/change` | Change plan |
