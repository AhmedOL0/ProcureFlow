# Testing strategy

The detailed risk-based QA plan for the release candidate lives in
`docs/qa/`: [project context](../qa/qa-project-context.md),
[risk matrix](../qa/risk-matrix.md), [test strategy](../qa/test-strategy.md),
[test cases](../qa/test-cases.md),
[automation plan](../qa/automation-plan.md),
[test data plan](../qa/test-data-plan.md),
[self-critique](../qa/self-critique.md) and
[release readiness](../qa/release-readiness-v0.1.0.md). This page is the
short engineering reference.

## Test levels

- **Static checks:** Checkstyle and Spotless on the backend, Prettier on
  changed frontend files, TypeScript compiler during `npm run build`.
- **Unit and architecture (JUnit 6, Mockito 5, ArchUnit 1.5.1):** pure
  business rules, validators, pricing math, mappers, JWT service and the
  module boundary rules from `docs/architecture/modular-monolith.md`.
  No Spring context. 150 tests today, including jqwik property tests
- **Integration and API (Spring Boot `@SpringBootTest` with random port,
  `TestRestTemplate`, Testcontainers 2 PostgreSQL 16):** full HTTP layer
  against the real migration chain (V1-V23), `ddl-auto=validate`, tenant
  scoping, authorization matrix, idempotency and concurrency races, audit
  outbox, document export, import scanning and auth flows. 248 tests in 31
  `*IT` classes today (one is the standalone V22-to-V23 upgrade-path test).
  Each class owns its static container; no MockMvc or
  RestAssured is used.
- **Contract (openapi-typescript 7.13.0):** `contract-ci` boots the jar with
  API docs enabled, fetches `/v3/api-docs`, generates TypeScript types and
  diffs them against `frontend/src/lib/api-types.gen.ts`. The frontend never
  hand-edits that file.
- **Frontend unit (Vitest 4.1.12, Node environment):** pure TypeScript
  utilities and services such as auth token parsing, money formatting,
  chart option builders, download helpers, i18n and client references. 85
  tests in 17 files. There is no Testing Library or Angular TestBed setup;
  component behavior is covered by Playwright.
- **End-to-end and accessibility (Playwright 1.65.2, axe-core 4.14.1):**
  Chromium and Firefox run the functional journeys with deterministic API
  stubs; Chromium runs 22 axe page sweeps; mobile Chromium runs 9 overflow
  checks at 390x844, plus 4 reflow and text-spacing runs on mobile Chromium. 121 runs today. No live backend, external provider or
  database is required.
- **Performance (k6, manual):** the read-mix script and its limits are in
  `infrastructure/load/`. One local run predates the resilience changes and
  is not a capacity claim; a fresh run is required before publishing
  throughput numbers.

## Gates

- `backend-ci`: `./mvnw -B verify` runs Checkstyle, Spotless, 150
  unit/ArchUnit tests, 248 integration tests and JaCoCo. Coverage floors are
  line 0.70 and branch 0.40; per-module floors remain future work.
- `contract-ci`: generated API types match the live contract.
- `frontend-ci`: `npm run build`, `npm test` (85), `playwright test` (121
  runs) on Chromium, Firefox and mobile Chromium, plus Prettier on changed
  files.
- `infrastructure-ci`: compose dev and prod config validation, Terraform
  fmt/validate, Prometheus and Alertmanager config checks, Docker image
  builds and formatting checks.
- `security`: Trivy filesystem and configuration scan at HIGH/CRITICAL,
  SPDX SBOM, `npm audit --omit=dev --audit-level=high` gate and a
  report-only full audit.
- Flaky tests are fixed or quarantined the same day they flake; a red main
  branch blocks all merges until green. Playwright CI retries are `0`;
  traces are retained on failure instead of retrying to hide instability.

## Determinism and data

- Integration fixtures create tenants with random slugs and synthetic
  addresses on reserved `.test` domains. `application-test.yml` lives only
  in test resources and carries a fixed test-only JWT secret of at least 64
  characters.
- Tests do not sleep on wall-clock time. `ApprovalIT` backdates a delegation
  window with one JDBC update instead of sleeping for a one-second expiry.
- Playwright runs no fixed waits. Chart drill tests emulate reduced motion
  before navigation so ECharts skips entrance tweens, and the dialog axe
  test awaits the element's own Web Animations instead of a 500 ms delay.
- Testcontainers 2 boots a fresh PostgreSQL 16 database per IT class. The
  chain from V1 to V23 is applied for every class; no shared mutable state
  crosses classes.
- `DemoSeederIT` activates the `test` and `dev` profiles, runs the real demo
  seed and pins user, order, invoice, notification and audit counts so the
  manual walkthrough cannot drift silently.

## Current limits

- A targeted PIT mutation gate covers the pure money, password, JWT and
  AI-validation helpers through the `mutation` Maven profile
  (`./mvnw -B -Pmutation test-compile pitest:mutationCoverage`): 101
  mutants generated, 100 killed (99%), one equivalent survivor in
  `MoneyParse` (a `lastComma > lastDot` boundary whose equality case is
  unreachable). The profile is deliberately not bound to `verify`.
- Automation covers WCAG checks on Chromium plus automated 200% zoom
  reflow and WCAG 1.4.12 text-spacing overrides in
  `frontend/e2e/reflow.spec.ts`; the manual screen-reader pass remains
  unverified.
- The 30-day CI flake rate was measured on 2026-12-17 for 2026-11-16 to
  2026-12-16: 0 of 546 workflow/commit groups failed then passed on the
  same commit (0.0%). Every failure in the window is an explained true
  positive (blocked Dependabot major upgrades, plus one scheduled
  security run whose audit findings were later fixed).
- Staging smoke, live Brevo and Groq proof, a fresh k6 run and a full-stack
  restore/rollback drill on target hardware are not available in this
  repository and block a production GO recommendation.
