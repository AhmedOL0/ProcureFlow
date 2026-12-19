# Automation Plan: ProcureFlow v0.1.0 Release Candidate

| Field | Value |
|---|---|
| **Status** | APPROVED |
| **Version** | 1.0 |
| **Date** | 2026-12-16 |
| **Owner** | ProcureFlow maintainer (solo project owner) |
| **Source cases / test map** | [test-cases.md](test-cases.md), version 1.0 dated 2026-12-16, approved |
| **Risk matrix / strategy** | [risk-matrix.md](risk-matrix.md) and [test-strategy.md](test-strategy.md), version 1.0 dated 2026-12-16, approved |

## 1. Automation Scope & Selection

**Selection rule:** Automate stable, high-frequency, deterministic regression, smoke and critical paths with clear pass or fail oracles and acceptable maintenance cost. Keep exploratory, human-judgment, one-off and unproven operational rehearsals manual. Return on investment is higher when a case runs frequently and protects a high risk, and lower when the test is expensive to maintain or depends on unavailable infrastructure.

| Case ID | Requirement / Risk | Decision | Rationale / ROI | Level & Scope | Framework / Config | Fixtures / Setup / Teardown | Test Data / Factory | Oracle / Assertion Strategy | Mocks / External Deps | Determinism Controls | CI Stage / Frequency | Runtime Budget | Owner | Evidence |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| TC-001 | REQ-1, INV-1 / R-3 | Automate | Auth regression runs on every push and protects account takeover risk | Integration/API, small | JUnit 6, `AuthFlowIT` | Per-class PostgreSQL container, random tenant slug | HTTP registration fixture with synthetic `ada@slug.test` | Status, AuthResponse schema, exact `TOKEN_REUSED` code, rotated token differs | Real application and PostgreSQL, no external mail | No sleeps, random slug, isolated container | backend-ci every PR, budget under 15 min total | Less than 1 min in shared class | ProcureFlow maintainer | Local `BUILD SUCCESS` and backend-ci history |
| TC-002 | REQ-4 / R-2 | Automate | Approval delegation regression and deterministic expiry | Integration/API, small | JUnit 6, `ApprovalIT`, `JdbcTemplate` | Per-class PostgreSQL container, workflow fixture built over API | Synthetic users and delegation window updated by JDBC | Status 403, ApiError code, decision row count stays one after valid approval | Real application and PostgreSQL | Wall-clock sleep removed, JDBC backdate guarantees expired window | backend-ci every PR | Under 1 min in shared class | ProcureFlow maintainer | Local `BUILD SUCCESS`; sleep removed in this pass |
| TC-003 | INV-4 / R-1 | Automate | Error envelope regression across clients | Integration/API and unit | JUnit 6, `InvalidPathVariableIT`, `RestExceptionHandlerTest` | Per-class PostgreSQL container | Malformed JSON and non-UUID literal | Status 400, ApiError schema, exact error code, no stack trace | Real application | Fixed literal inputs, deterministic response | backend-ci every PR | Under 1 min | ProcureFlow maintainer | Local `BUILD SUCCESS` |
| TC-004 | REQ-2, INV-3 / R-1 | Automate | Tenant boundary is a data-breach risk | Integration/API, medium | JUnit 6, `TenantIsolationIT`, `AuthorizationMatrixIT`, `DocumentExportIT` | Two tenants, owners, admins and drafts created per test | Random slugs and synthetic emails | Status 404 or 403, ApiError schema, no data leak, state unchanged | Real application and PostgreSQL | Unique slugs, no cross-test shared state | backend-ci every PR | Under 2 min in shared classes | ProcureFlow maintainer | Local `BUILD SUCCESS` and repeated run |
| TC-005 | REQ-3, INV-2 / R-2 | Automate | Idempotency replay protects request creation | Integration/API, small | JUnit 6, `ProcurementIT` | Per-class PostgreSQL container | Random `key-UUID` and title `Laptops` | First 201, replay 200 same id plus `X-Replay`, missing key 400, row count one | Real application and PostgreSQL | Random key, synchronized setup | backend-ci every PR | Under 1 min | ProcureFlow maintainer | Local `BUILD SUCCESS` |
| TC-006 | REQ-4, INV-2 / R-2 | Automate | Concurrency race on order and cancellation | Integration/API, medium | JUnit 6, `OrderIT` two-thread race | Per-class PostgreSQL container, approved request fixture | Latch-synchronized threads and admin token | Winner status, loser 409 code, database consistency and order count | Real application and PostgreSQL | Deterministic latch, no sleeps | backend-ci every PR | Under 1 min | ProcureFlow maintainer | Local `BUILD SUCCESS` |
| TC-007 | REQ-4, INV-2 / R-2 | Automate | Money accuracy and duplicate payment prevention | Integration/API, medium | JUnit 6, `InvoiceIT` | Per-class PostgreSQL container and posted order fixture | Invoice total 1000 minor units, random client references | Exact paid value 600, balance 400, conflict code, payment count one | Real application and PostgreSQL | Random reference, two-thread latch | backend-ci every PR | Under 1 min | ProcureFlow maintainer | Local `BUILD SUCCESS` |
| TC-008 | REQ-5 / R-9 | Automate | Malware and formula-injection regression | Integration/API, medium | JUnit 6, `SupplierImportIT`, `InfectedImportIT`, `DocumentExportIT`, ClamAV container | Per-class PostgreSQL and ClamAV container | EICAR signature file, malformed CSV, synthetic formula supplier | Exact error codes, zero persisted supplier rows, neutralized cell text | Real application, PostgreSQL and ClamAV | Fresh containers, static fixture files | backend-ci every PR | ClamAV startup adds about 12 seconds | ProcureFlow maintainer | Local `BUILD SUCCESS` |
| TC-009 | REQ-6 / R-5 | Automate | Outbox reliability and retry alerting | Integration/API, medium | JUnit 6, `AuditOutboxIT`, `AuditIT` | Per-class PostgreSQL container, sink fault injection | Synthetic supplier mutation event | Outbox row, audit row count one-to-one, backoff and metric increment | Real application and PostgreSQL, fault-injected audit sink boundary | Transactions and immediate relay, no polling sleep | backend-ci every PR | Under 1 min | ProcureFlow maintainer | Local `BUILD SUCCESS` |
| TC-010 | REQ-7 / R-4 | Automate | AI isolation and quota race | Integration/API, small | JUnit 6, `AiIT`, `AiQuotaIT`, `ConditionalBeansIT` | Per-class PostgreSQL container, AI profile toggles | Quota limit 1 and two concurrent calls | Status 503 exact `AI_DISABLED`, or 200 versus 429 `AI_QUOTA_EXCEEDED`, ledger count one | Real application and PostgreSQL, provider stubbed behind port | Conditional profiles, latch for race | backend-ci every PR | Under 1 min | ProcureFlow maintainer | Local `BUILD SUCCESS` |
| TC-011 | REQ-8 / R-7 | Automate | Accessibility regressions across 22 pages and mobile | E2E, medium | Playwright 1.65.2, axe-core/playwright 4.14.1, `a11y.spec.ts`, `mobile.spec.ts`, `reflow.spec.ts` | Angular server with route stubs; fresh browser context per test | 22 routes and 9 mobile routes, light, dark, French locale | Zero axe violations, numeric overflow comparison, keyboard focus | Stubbed API, no live backend | Reduced motion, dialog animation promise replaces fixed wait, zero retries | frontend-ci every PR | About 3.3 min for all 121 runs | ProcureFlow maintainer | Local 121 passed |
| TC-012 | REQ-9 / R-8 | Automate | Determinism of browser gates | E2E config and repeated run | Playwright config, `journeys.spec.ts` | Same stubs; CI mode with 2 workers | Analytics chart drill data with mixed currency | Exact filter value, zero skipped, zero retries | Stubbed API | `emulateMedia` reduced motion, retries 0, trace retained on failure | frontend-ci every PR | Within 3.1 min budget | ProcureFlow maintainer | Local 121 passed with zero retries |
| TC-013 | REQ-10 / R-6 | Manual | Requires real target hardware, backups and external credentials | Operational release rehearsal | Release runbook and checklist | Production-shape stack on target hardware, backup archive, seeded tenant | Synthetic tenant and recorded image digests | Recovery within 5 minutes, health `UP`, row counts preserved | Real infrastructure and provider keys | Fixed candidate commit and recorded commands | Before production GO | Under 5 minutes rollback target | ProcureFlow maintainer | Currently UNVERIFIED; release remains NO-GO |

## 2. Framework, Fixtures & Data Plan

- **Framework and runners per level:** JUnit 6, Mockito 5 and ArchUnit 1.5.1 on the backend; Spring Boot `@SpringBootTest` with `TestRestTemplate` and Testcontainers 2 for integration; Vitest 4.1.12 for pure frontend TypeScript utilities; Playwright 1.65.2 with axe-core 4.14.1 for browser journeys and accessibility; openapi-typescript 7.13.0 for contract diff; k6 manually for load.
- **Fixtures, setup and teardown:** Each integration test class declares its own static PostgreSQL 16 container through `@ServiceConnection`; the container is disposed after the class. Tests inside a class create unique tenants through real HTTP registration with random slugs, so no shared mutable state crosses tests or classes. Playwright creates a fresh browser context per test and serves deterministic route stubs from spec helpers.
- **Test data:** All entities are created through HTTP helpers or fixture builders with synthetic values on reserved `.test` domains. No production data, real personal data, real credentials, tokens or card numbers are used. Full detail is in [test-data-plan.md](test-data-plan.md).
- **Secrets and environment configuration:** The test-only JWT secret lives in `backend/src/test/resources/application-test.yml` and is at least 64 characters and distinct from production defaults. Provider integrations are disabled or stubbed in tests. No real API keys are committed or needed for automated suites.

## 3. Assertion Strategy

| Case / Endpoint | Status / Outcome Assertion | Body / Schema / State Assertion | Specific Value Assertion | Headers / Error Contract | Durable Postcondition / Negative Side Effect | Failure Message / Diagnostics |
|---|---|---|---|---|---|---|
| TC-005 / POST /api/v1/purchase-requests | 201 then replay 200, missing key 400 | Response body is JSON map with id and state fields; ApiError schema on error | Same id on replay, title `Laptops`, row count one | `X-Replay` header present on replay; ApiError code on 400 | Request row count for tenant equals one and replay changed no state | Assertion includes expected versus actual id, count and status |
| TC-004 / tenant boundary reads | 404 on cross-tenant, 403 on denied permission | ApiError code present, never 403 for foreign record existence | Exact code `NOT_FOUND` or `FORBIDDEN`, foreign document body empty | JSON error contract with traceId | Stored request and draft state unchanged in database | Failure reports tenant tokens, status and row count delta |
| TC-007 / POST payment | 201 first, 200 replay, 409 overpayment | Payment schema on success, ApiError schema on conflict | Paid amount 600, balance 400, payment row count one | Idempotent replay header or same payment id | Database ledger row count one and stored balance 400 | Failure prints stored rows and expected balance |
| TC-011 / accessibility and mobile | Zero axe violations, layout pass | AXE result array and numeric scrollWidth versus innerWidth | scrollWidth at most innerWidth plus one pixel, dialog role present | ARIA and focus assertions | No persisted state; no console errors | Failure includes route, viewport, violation id and measured widths |

**API rule:** Status-only assertions are forbidden. Every API test in the existing suite also asserts body shape or error schema plus a specific value or error code, and state-changing operations verify durable state or row counts. Where an older negative-path test checks only a status code, the risk matrix records the gap as R-1 follow-up work.

## 4. CI Stage Plan & Budgets

| Stage | Trigger / Frequency | Suites / Tests | Target Runtime | Failure Behavior / Gate | Artifacts / Evidence |
|---|---|---|---|---|---|
| Static and build | Every pull request and main push | Checkstyle, Spotless, Angular production build, Prettier on changed files | Under 2 minutes | Blocks merge | Build logs |
| Unit | Every pull request and main push | 150 backend unit and ArchUnit tests, 85 frontend Vitest tests | Under 3 minutes | Blocks merge | Surefire and Vitest reports |
| Integration and API | Every pull request and main push | 248 integration tests across 31 classes with Testcontainers and JaCoCo | Under 15 minutes; 09:32 observed on 2026-12-17 at 247 tests | Blocks merge if any test or coverage floor fails | Failsafe reports and JaCoCo artifact |
| Contract | Every pull request and main push | Boot jar, fetch `/v3/api-docs`, generate types, diff | Under 5 minutes | Blocks merge on diff | Generated type diff log |
| E2E and accessibility | Every pull request and main push | 121 Playwright runs on chromium, firefox and mobile-chromium, zero retries | Under 10 minutes, observed about 3.1 minutes with 2 workers | Blocks merge | Trace retained on failure, Playwright report |
| Security and infrastructure | Every pull request and main push | Trivy fs and config HIGH/CRITICAL, SPDX SBOM, production npm audit high gate, compose config, Terraform validate, monitoring checks, Docker builds | Under 10 minutes | Blocks merge on high or critical finding or invalid config | Scan logs and SBOM |
| Release gate | Every release candidate, manual | Required evidence table, critical smoke, rollback rehearsal, live provider proof, fresh k6 read mix | Smoke under 5 minutes, full gate under 30 minutes | Blocks release on any missing or failing required row | Release readiness report and checklist |

**Parallelism, caching and sharding:** Playwright runs 2 workers in CI to avoid saturating a laptop-sized runner and 4 locally, with traces outside watched source paths when needed. Backend tests run in one failsafe process with per-class containers, which trades some speed for isolation. No sharding or shared reusable container is enabled today because isolation and deterministic results matter more than the last few minutes of duration for a solo project.

## 5. Flake & Determinism Plan

- **Determinism controls:** Fixed literals and random unique slugs per test; no wall-clock sleeps in automated tests; delegation expiry uses one JDBC timestamp update; chart drills emulate reduced motion before navigation; dialog accessibility waits on Web Animations `finished` promises; each test class owns its container; Playwright retries are 0 and traces are retained on failure; no skipped, disabled or focused tests exist.
- **Flake policy:** Any flake is fixed or quarantined the same day with an owner and expiry under 14 days. Retries are not a fix. Local repeated runs of the changed specs are evidence for those specs only. The 30-day CI flake rate was measured on 2026-12-17 from GitHub Actions history (2026-11-16 to 2026-12-16): 0.0%, with 0 of 546 workflow/commit groups failing then passing on the same commit; every failure in the window is an explained true positive.
- **Owned versus external dependencies:** Owned application, PostgreSQL, MongoDB when configured, ClamAV container and generated contract are real in tests. External Brevo SMTP and Groq inference are replaced by fakes, ports or disabled modes; live providers are verified only in a manual pre-release gate today, which remains UNVERIFIED.

## 6. Evidence & Verification

| Check | Command / Procedure | Expected Result / Evidence | Observed Result |
|---|---|---|---|
| Focused test reruns | `cd frontend && npx playwright test e2e/journeys.spec.ts e2e/a11y.spec.ts --repeat-each=3` | All targeted runs pass with zero retries | Recorded in [self-critique.md](self-critique.md) |
| Full backend gate | `cd backend && ./mvnw -B verify` with Java 25 | BUILD SUCCESS, 150 unit and ArchUnit plus 248 integration tests, JaCoCo floors met | Recorded in [self-critique.md](self-critique.md) and pass report |
| Full frontend gate | `cd frontend && npm run build && npm test && $env:CI='true'; npm run test:e2e` | Build clean, 85 Vitest pass, 121 Playwright pass with retries 0 | Recorded in [self-critique.md](self-critique.md) and pass report |
| Contract gate | contract-ci workflow on the candidate | Generated API types produce empty diff | Runs in CI; local claim limited to workflow evidence |
| Data safety scan | Repository search for secrets, real domains and card numbers in test files | Zero real personal data or secrets | Recorded in [test-data-plan.md](test-data-plan.md) |
| Negative control and gate check | Review that JaCoCo floor, retries 0, skipped count and Playwright failure trace are enforced by config | Gate configuration present and verified by config inspection | Recorded in [self-critique.md](self-critique.md); no throwaway broken PR was run in this session |

## 7. Approval

| Field | Value |
|---|---|
| **Approval requested for** | Automation plan and CI stage mapping (G4 planning) |
| **Status** | APPROVED |
| **Approved by** | ProcureFlow maintainer (solo project owner) |
| **Approval date** | 2026-12-16 |
| **Version approved** | 1.0 at 7c9627e plus QA pass changes |
| **Scope of approval** | Automation selection, fixture and assertion strategy, CI stages, determinism controls and evidence procedure for the v0.1.0 release candidate |
