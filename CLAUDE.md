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
    - DAST: OWASP ZAP (auto on merge to main when service files change; weekly schedule; manual dispatch via `dast.yml`)
    - SCA: GitHub Dependabot (weekly)

## Quality Gates

- **Code Coverage:** New code should aim for high test coverage. If a logic branch is untested, it is not "Done."
- **Regression Tests:** Re-run functional and non-functional tests to ensure previously passing tests still pass after any change.

## Task Completion Protocol

1. Implement the task using TDD (Red → Green → Refactor).
2. Run the full local test suite and confirm all tests pass.
3. **[`feat:` tasks only] Local Validation:**
   a. Start the full stack: `docker compose up --wait`
   b. Present a short validation checklist derived from the user story just implemented (which endpoints to call, what inputs to use, what response to expect).
   c. Wait for the user to interact with the running system and confirm the feature works as expected.
   d. If the user finds issues: fix code, re-run tests (step 2), repeat validation.
   e. Once the user confirms: `docker compose down`, proceed to step 4.
4. Commit with a Conventional Commits message (`feat:`, `fix:`, etc.).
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
