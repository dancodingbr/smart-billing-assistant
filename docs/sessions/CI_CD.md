# CI/CD — Architect Discussion

**Format:** Architect ([AR]) ↔ Dev Team ([DEV])
**Date:** 2026-03-08
**Topic:** CI/CD pipeline design — how the pipeline is structured and when commits and pushes happen in the XP workflow

---

## Topic 1: Local Git Workflow — When Do We Commit and Push?

**[DEV]:** We follow TDD (Red → Green → Refactor). When exactly should we commit and push?

**[AR]:** Commit atomically — one commit per phase. As soon as a test goes Green, commit. Don't wait for the whole feature to be done. This is the XP "atomic commit" rule. It gives you a clean history and makes rollbacks surgical.

**[DEV]:** And pushing?

**[AR]:** Push only after all local tests pass. Never push a broken build. The sequence is: Red → commit (WIP, optional) → Green → commit `feat:` or `fix:` → Refactor → commit `refactor:` → all tests green → `git push`. That push is the trigger for CI.

**[DEV]:** What branch strategy?

**[AR]:** Feature branches, short-lived. One branch per task from `TASKS.md`. Branch name mirrors the task: `feature/task-06-view-invoice`. When the task is done and CI is green, open a PR to `main`. No long-running branches. This is trunk-based development at its simplest.

**Decision D-H — CI Trigger:** CI runs on every push to any branch except `main`, and on every pull request targeting `main`. Pushing to `main` directly is not allowed — all changes go through a PR.

---

## Topic 2: CI Pipeline Structure

**[DEV]:** What does the CI pipeline check?

**[AR]:** Five jobs. Three test jobs run in parallel — one per service. Then SAST and DAST run after all three pass.

```
test-billing-service   ──┐
test-provisioning-service─┼── sast
test-agent-service     ──┘    dast
```

**[DEV]:** Why parallel test jobs?

**[AR]:** Speed and isolation. If `billing-service` fails its tests, you know immediately without waiting for the Python tests to finish. And isolating failures helps the developer fix the right thing first.

**[DEV]:** What do the test jobs actually run?

**[AR]:** Java services: `mvn verify`. That runs unit tests and integration tests (Testcontainers spins up PostgreSQL in the job). Python: `pytest` with respx mocks for the Java service calls. No Docker Compose needed for unit and integration tests.

**[DEV]:** And SAST?

**[AR]:** SonarQube via SonarCloud. It analyses Java and Python source after the tests produce coverage reports. We don't gate on a coverage number in v1, but the dashboard gives us a baseline.

**[DEV]:** DAST?

**[AR]:** OWASP ZAP baseline scan. Docker Compose spins up all services — the full stack. ZAP probes the `agent-service` at port 8000. Baseline mode means it runs passive + light active checks, not a full crawl. It catches obvious misconfigurations and exposed headers without being destructive. After the scan, Docker Compose tears down.

---

## Topic 3: Release Pipeline and Semantic Release

**[DEV]:** How does a GitHub Release get created?

**[AR]:** Automatically, via Semantic Release, triggered by a push to `main`. Semantic Release reads the commit messages since the last tag, determines the version bump, creates the tag, and publishes the GitHub Release. No human touches a version number.

**[DEV]:** So `pom.xml` versions stay at `0.0.1-SNAPSHOT` or something?

**[AR]:** Exactly. Leave them at a placeholder. The release version lives in the Git tag only. The GitHub Release is the artifact of record — not a bumped `pom.xml`. This is the YAGNI-safe choice for v1: we're not publishing to Maven Central, so there's no need for version numbers in the build files.

**[DEV]:** What commit types trigger a release?

**[AR]:** `feat:` → minor bump. `fix:` → patch bump. `BREAKING CHANGE:` in the footer → major bump. `docs:`, `refactor:`, `chore:` → no release created. The pipeline still runs but Semantic Release exits cleanly without publishing.

**[DEV]:** What about re-running tests on `main` before releasing?

**[AR]:** Always. The `release.yml` re-runs the full test suite before calling Semantic Release. Even if CI passed on the PR, we verify again on `main`. Defense in depth.

**Decision D-I — Release Automation:** Semantic Release handles all versioning and GitHub Release creation. `pom.xml` and `pyproject.toml` version fields are not bumped by CI. Version is the Git tag.

---

## Topic 4: Dependency Security (SCA)

**[DEV]:** How do we handle dependency vulnerabilities? CLAUDE.md mentions Dependabot.

**[AR]:** GitHub Dependabot runs weekly on all four ecosystems: Maven for billing-service, Maven for provisioning-service, pip for agent-service, and github-actions for the workflow files themselves. It opens PRs automatically when it finds outdated or vulnerable dependencies. Those PRs go through the normal CI pipeline before merge.

**[DEV]:** Why weekly and not daily?

**[AR]:** Noise reduction. Daily Dependabot PRs on a greenfield project are distracting. Weekly is enough to stay current without overwhelming the team. Revisit if a critical CVE process demands faster cadence.

**Decision D-J — SCA Cadence:** Dependabot runs weekly across all four package ecosystems. Dependabot PRs must pass CI before merge, same as any other PR.

---

## Summary of Decisions

| ID | Decision |
|---|---|
| D-H | CI triggers on push to non-main branches and on PRs to main. Direct push to main is not permitted. |
| D-I | Semantic Release automates versioning and GitHub Release creation. Build file versions are not manually bumped. |
| D-J | GitHub Dependabot performs weekly SCA across Maven (×2), pip, and github-actions ecosystems. |
