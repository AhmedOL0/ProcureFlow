# ADR-007: Automated testing strategy

- Status: Accepted (Phase 1, revised 2026-12-16)
- Context: Procurement moves money; regressions are expensive and tenant
  leaks are security incidents. A solo maintainer needs deterministic gates
  that fail fast and stay cheap to run.
- Decision: Pyramid with teeth: JUnit 6 unit tests for rules, Testcontainers
  integration and full HTTP tests through `TestRestTemplate` for
  repositories, migrations, concurrency and cross-tenant negatives, ArchUnit
  for module boundaries, Vitest for pure frontend TypeScript and Playwright
  with axe-core for critical browser journeys, accessibility and mobile
  checks. Playwright runs with zero retries and traces retained on failure.
  No MockMvc, RestAssured, Testing Library or Angular TestBed setup is used.
  The detailed risk-based plan and evidence live in `docs/qa/` and
  `docs/testing/strategy.md`.
- Consequences: Integration suites are slower than pure unit tests, but every
  layer that can break trust is covered. The current baseline is 123 backend
  unit/ArchUnit tests, 247 integration tests over real PostgreSQL 16,
  85 Vitest tests and 121 Playwright runs. Coverage floors line 0.70 and
  branch 0.40 fail the build on regression. A targeted PIT mutation
  profile covers the pure money, password, JWT and AI helpers (99%
  killed) without gating verify; the manual screen-reader pass and live
  operational evidence remain outside the automated suite and are tracked
  as unverified until executed.
