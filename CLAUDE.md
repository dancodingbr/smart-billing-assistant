# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

**Smart Billing Assistant** — an AI-powered telecom customer support agent that integrates a Python Intelligence Layer into a Java Microservices (BSS) ecosystem. See [docs/PROJECT_IDEA.md](docs/PROJECT_IDEA.md) for the full spec.

## Documentation

- Project Idea: @docs/PROJECT_IDEA.md
- Requirements: @docs/REQUIREMENTS.md, @docs/GLOSSARY.md
- Design: @docs/DESIGN.md
- Tasks: @docs/TASKS.md

## Design Principles

Apply KISS, YAGNI, AHA (prefer over DRY when readability improves), and SOLID to all code decisions.

## Testing

- No task is "Done" without a 100% pass rate on all new logic.
- Shift-left security:
    - SAST: SonarQube (runs on PRs via CI)
    - DAST: OWASP ZAP (runs on PRs via CI when service files change; non-blocking)
    - SCA: GitHub Dependabot (weekly)

## Quality Gates

- **Code Coverage:** New code must have ≥ 80% line coverage. Uncovered branches are not "Done."
- **Regression Tests:** Re-run functional and non-functional tests to ensure previously passing tests still pass after any change.

### Metrics (SonarQube Quality Gate)
- **Maintainability Rating:** MUST be 'A'. Technical Debt Ratio must stay < 5%.
- **Cognitive Complexity Thresholds:**
    - Java (WebFlux/MVC): Max 15 per method (SonarQube default).
    - Python (FastAPI/LangGraph): Max 15 per function/node; max 10 for production code under `app/` (test files exempt).
- **Size Constraints:**
    - Max Method Length: 30 lines (Java) / 25 lines (Python production code; test functions exempt).
    - Max Class/Module Length: 300 lines.


## Task Completion Protocol

1. Implement the task using TDD (Red → Green → Refactor).
2. Run the full local test suite and confirm all tests pass.
3. **[User story `feat:` tasks only — tasks that implement a user story from REQUIREMENTS.md] Local Validation:**
   a. Start the full stack: `docker compose up --wait`
   b. Resolve auth credentials from `.env` (`INTERNAL_TOKEN`, `JWT_SECRET`) and look up the demo customer ID from the database.
   c. Execute each acceptance scenario derived from the user story as HTTP calls. Assert: expected HTTP status codes, key response fields, and DB state changes. For agent-service chat scenarios, assert keyword presence in LLM responses. On 429 RESOURCE_EXHAUSTED, retry once after 30 s; if still failing, mark the scenario as SKIPPED (rate-limited) and note it in the report.
   d. Present a structured pass/fail table (scenario | expected | status).
   e. Keep the stack running and wait for the user to confirm before tearing down. The user is free to explore the running app but is not required to relay any output — the automated results are the ground truth.
   f. Once the user confirms: `docker compose down`, proceed to step 4.
   g. If any scenario fails: fix code, re-run tests (step 2), re-run validation (back to b). Maximum 3 fix-and-retry cycles before escalating to the user.
4. Commit with a Conventional Commits message. Use `feat:` for user story implementations, `ci:` for CI/tooling changes, `fix:`, `docs:`, `refactor:`, or `chore:` as appropriate.
5. Push the branch and open a PR: `gh pr create --fill`.
6. Monitor CI: `gh pr checks --watch` — wait for all checks to complete.
7. If CI fails:
   a. Get the failure logs: `gh run view --log-failed`
   b. Identify the root cause from the logs.
   c. Fix the code and run tests locally.
   d. Commit the fix with a `fix:` prefix and push.
   e. Return to step 6. Maximum 3 total attempts before escalating to the user.
8. Once all CI checks are green, report: "CI passed — please review and merge the PR."
9. After the user merges to main, the `release.yml` CD pipeline runs automatically.

## Git & Delivery Workflow

- **Commit Pattern:** Use Conventional Commits (e.g., `feat:`, `fix:`, `docs:`, `refactor:`, `chore:`).
- **Atomic Commits:** Commit after every "Green" phase of a TDD cycle. Do not bundle multiple features into one commit.
- **Pre-Push Check:** Before suggesting a push, verify that tests pass locally.
- **Breaking Changes:** If a change breaks an API contract, the commit must include `BREAKING CHANGE:` in the footer.

## GitHub Actions Integration

- **Release Trigger:** The pipeline creates a GitHub Release when code is merged to `main` based on commit types.
- **Artifacts:** Do not manually bump versions in `pom.xml` or `pyproject.toml` — Semantic Release handles versioning.
- **Documentation:** When a feature is completed, update docs within the same commit as the feature.
- **README:** After any task that changes user-visible behavior, update `README.md` following `@docs/templates/README_TEMPLATE.md`. Include the update in the same commit — do not create a separate docs commit.

## Version Planning Protocol

Whenever a new version is planned and features are approved:
1. Update `docs/REQUIREMENTS.md` (and `docs/GLOSSARY.md` if new terms are introduced) with new user stories and acceptance criteria; append decisions to the Requirements History Notes.
2. Update `docs/DESIGN.md` with architecture changes (diagrams, tech stack, directory structure, REST API contract, deployment table); append decisions to the Design History Notes.
3. Update `docs/TASKS.md` with new task entries referencing the updated requirements.

All three files must be updated in a single `docs:` commit before any implementation begins.
