# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

**Smart Billing Assistant** — an AI-powered telecom customer support agent that integrates a Python Intelligence Layer into a Java Microservices (BSS) ecosystem. This is a greenfield project; see [docs/PROJECT_IDEA.md](docs/PROJECT_IDEA.md) for the full spec.

## Planned Architecture

The system has two layers:

**Java Side — "The Body" (Spring Boot microservices)**
- **Billing Service**: Spring WebFlux (reactive), PostgreSQL, manages invoices and payments
- **Provisioning Service**: Spring Boot, handles plan upgrades/downgrades
- Each service exposes clean OpenAPI (Swagger) docs and is containerized via Docker
- Metrics via Micrometer → Prometheus/Grafana

**Python Side — "The Brain" (LangChain/FastAPI)**
- FastAPI service hosting a LangChain ReAct agent
- Agent tools are Python functions making REST calls to the Java services (e.g., `get_customer_bill`, `upgrade_plan`)
- Conversation memory via LangGraph or `ConversationBufferMemory`
- Observability via LangSmith tracing

## Documentation Templates

[docs/templates/](docs/templates/) contains structured templates to fill in as the project is built:
- `REQUIREMENTS_TEMPLATE.md` — user stories with BDD acceptance criteria
- `DESIGN_TEMPLATE.md` — architecture diagrams, tech stack, component interfaces, testing strategy
- `TASKS_TEMPLATE.md` / `TASKS.md` — task breakdown linked from requirements
- `CODING.md` — coding history, test suite notes, pair programming decisions
- `TESTING.md` — test scenarios
- `RELEASE.md` — release notes
- `DOCUMENTATION_TEMPLATE.md` — general docs structure

When implementing features, use the relevant templates as a base to create the corresponding doc files directly inside `docs/` (e.g., `docs/REQUIREMENTS.md`, `docs/DESIGN.md`).

## Additional Instructions

### General
- **Project Documentation:** 
    - Project Idea: @docs/PROJECT_IDEA.md
    - Requirements: @docs/REQUIREMENTS.md, @docs/GLOSSARY.md
    - Design: @docs/DESIGN.md
    - Coding: @docs/TASKS.md

### Design Principles
- **KISS:** Complexity should be avoided. If a problem can be solved with a simple way, don't reach for a complex design pattern.
- **YAGNI:** Do not add libraries or abstractions unless a current requirement demands them.
- **Dry/AHA:** Prioritize "Avoid Hasty Abstractions" over "Don't Repeat Yourself" if it improves readability.
- **SOLID:** Make software more understandable, flexible, and maintainable.

### Test-Driven Development (TDD)
- **Workflow:** Red -> Green -> Refactor.
- **Pair Programming:** Two developers: the Driver (who writes the code) and the Navigator (who reviews the code as it's written and thinks about the "big picture").
- **Shift-Left Security:** Testing for security vulnerabilities while the code is being written, not after it's finished.
    - SAST: SonarQube
    - DAST: OWASP ZAP
    - SCA: GitHub Dependabot
- **Requirement:** No PR or "Done" status without 100% pass rate on new logic.

### Quality Gates
- **Code Coverage:** New code should aim for high test coverage. If a logic branch is untested, it is not "Done."
- **Regression Tests:** Re-run functional and non-functional tests to ensure that previously developed and tested software still performs correctly after a change (like a bug fix or a new feature).

### Task Completion Protocol
1. After all tests pass, the user expects the changes to be committed after each task done (@docs/TASKS.md).
2. Use `git commit -m "[type]: [description]"` based on Conventional Commits.
3. If the task is fully verified, ask the user: "Should I push these changes to trigger the GitHub Release?"

### Git & Delivery Workflow (XP Style)
- **Commit Pattern:** Use Conventional Commits (e.g., `feat:`, `fix:`, `docs:`, `refactor:`, `chore:`).
- **Atomic Commits:** Commit after every "Green" phase of a TDD cycle. Do not bundle multiple features into one commit.
- **Pre-Push Check:** Before suggesting a push, verify that tests pass locally.
- **Breaking Changes:** If a change breaks an API contract, the commit must include `BREAKING CHANGE:` in the footer.

### GitHub Actions Integration
- **Release Trigger:** Our pipeline creates a GitHub Release when code is merged to `main` based on commit types.
- **Artifacts:** Ensure the configuration and manifest files (e.g. `pom.xml` and `package.json`) versions are not manually bumped; let the CI handle versioning via Semantic Release.
- **Documentation:** When a feature is completed, update the `README.md` or docs within the same task so the release is fully documented.
