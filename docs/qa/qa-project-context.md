# QA Project Context

- **Project / product:** ProcureFlow, an AI-assisted multi-tenant B2B procurement and supplier management SaaS covering request to approval, order, receipt, invoice, payment, budget and audit.
- **Repository / paths:** Monorepo at the repository root: `backend/` (Spring Boot 4.1.3, Java 25), `frontend/` (Angular 21 SPA), `infrastructure/` (compose, monitoring, Terraform skeleton, k6), `docs/` and `context/`.
- **Last verified:** 2026-12-16
- **Owner / maintainers:** ProcureFlow maintainer (solo project owner)
- **Status:** Current, with explicit unknowns listed in section 9

Evidence labels used in this file: `OBSERVED` (with source path or command), `CONFIRMED` (stated in project charter or owner decision), `PROPOSED` (recommended, not yet decided), `ASSUMED (delegated)`, `UNKNOWN`.

## 1. Product & Critical Journeys

- **Product type:** Multi-tenant B2B SaaS web application with a REST API.
- **Users / customers:** Requesters, approvers, procurement officers, finance and tenant administrators in buying organizations; auditors read the audit trail.
- **Release cadence:** Solo, milestone-based; `v0.1.0` is an unsigned release candidate. `CONFIRMED` from `VERSION` and the annotated `v0.1.0` tag.
- **Compliance / regulatory:** No formal certification claimed. Tenant isolation, audit trail, GDPR-shaped data handling and WCAG 2.2 AA accessibility are engineering goals. `CONFIRMED` from `README.md` and `context/project-overview.md`.
- **Critical journeys:**
  1. Register or sign in, obtain a 15-minute access token and rotate single-use refresh tokens; reuse of a spent refresh token revokes the chain. `OBSERVED` in `AuthFlowIT`.
  2. Create a purchase request draft with an `Idempotency-Key`, edit lines, submit it and approve or reject it with budget reservation on approval. `OBSERVED` in `ProcurementIT`, `ApprovalIT`, `BudgetIT`.
  3. Delegate approval power for a bounded window and enforce that the delegate only decides the delegator's current step while the grant is active. `OBSERVED` in `ApprovalIT`.
  4. Create a purchase order from an approved request, send it, record goods receipts and cancel or race cancellation without creating an order on a cancelled request. `OBSERVED` in `OrderIT`.
  5. Record a supplier invoice matched to ordered and received quantities, pay in parts with an idempotent client reference and never over-invoice or overpay under concurrency. `OBSERVED` in `InvoiceIT`.
  6. Import suppliers from CSV or XLSX through antivirus scanning and export PDF or XLSX documents with formula-injection guards. `OBSERVED` in `SupplierImportIT`, `InfectedImportIT`, `ClamAvScannerIT`, `DocumentExportIT`.
  7. Read spend, approval and supplier analytics with mixed currencies split, never merged, and drill charts into filters. `OBSERVED` in `AnalyticsIT` and `frontend/e2e/journeys.spec.ts`.
  8. Use the AI copilot or extraction history while AI stays optional, disabled by default, quota-limited and isolated from core procure-to-pay flows. `OBSERVED` in `AiIT`, `AiQuotaIT`, `CopilotService`.
  9. Mutations enqueue an audit outbox row in the producer transaction and relay it to the audit trail with retry and alerting. `OBSERVED` in `AuditIT`, `AuditOutboxIT`, `V23__audit_outbox.sql`.

## 2. Tech Stack & Architecture

| Area | Choice / version | Source / evidence |
|---|---|---|
| Frontend | Angular 21.2.27, Angular Material 21.2.14, TypeScript, Signals, RxJS, Reactive Forms, ECharts 6.1.0 | `OBSERVED` in `frontend/package.json` and `context/ui-context.md` |
| Backend / API | Java 25 LTS, Spring Boot 4.1.3, Spring Framework 7, Security 7, Hibernate 7, Jackson 3, springdoc 3.3.0, REST under `/api/v1` | `OBSERVED` in `backend/pom.xml` and `docs/decisions/ADR-015-java-25-spring-boot-4.md` |
| Data stores / queues | PostgreSQL 16 with Flyway V1-V23 and `ddl-auto=validate`; MongoDB 8 optional for derived AI extraction history; transactional outbox tables in PostgreSQL | `OBSERVED` in `backend/src/main/resources/db/migration/`, `docker-compose.yml`, `backend/src/main/resources/application.yml` |
| Hosting / observability | Local Docker Compose, production-shape overlay with TLS edge, Prometheus and Alertmanager configs, Grafana starter dashboard; Terraform is a validate-only skeleton. No cloud deployment exists. | `OBSERVED` in `docker-compose.yml`, `docker-compose.prod.yml`, `infrastructure/`, `docs/operations/` |
| Repo layout | Modular monolith backend with domain packages and ArchUnit boundaries; single Angular SPA; monorepo root with infra and docs | `OBSERVED` in `backend/src/main/java/com/procureflow/` and `ArchitectureRulesTest` |

## 3. Test Stack Today

| Level / type | Framework + version | Config / test path | Execution status (OBSERVED vs presumed) | Command |
|---|---|---|---|---|
| Static analysis | Checkstyle and Spotless (backend), Prettier 3.10.2, Angular production build | `backend/pom.xml`, `.github/workflows/infrastructure-ci.yml`, `frontend/package.json` | `OBSERVED` passing in local `verify` and Prettier check on changed files | `cd backend && ./mvnw -B verify`; `cd frontend && npx prettier --check e2e/journeys.spec.ts e2e/a11y.spec.ts playwright.config.ts` |
| Unit and ArchUnit | JUnit 6, Mockito 5, ArchUnit 1.5.1 | `backend/src/test/java/com/procureflow/**/*Test.java` | `OBSERVED` passing, 90 tests in 22 classes | `cd backend && ./mvnw -B verify` |
| Integration and API | Spring Boot `@SpringBootTest`, `TestRestTemplate`, Testcontainers 2.0.5 PostgreSQL 16 | `backend/src/test/java/com/procureflow/*IT.java` | `OBSERVED` passing (247-test suite green in CI 2026-12-17; 248th upgrade test green locally 2026-12-19), 248 tests in 31 classes; no MockMvc or RestAssured | `cd backend && ./mvnw -B verify` |
| Contract | openapi-typescript 7.13.0 against live `/v3/api-docs` | `.github/workflows/contract-ci.yml`, `frontend/src/lib/api-types.gen.ts` | `UNKNOWN` for the QA pass commit locally; workflow exists and was green on `7c9627e` parent history | `cd frontend && npm run gen:api` after booting backend on port 8081 |
| Frontend unit | Vitest 4.1.12 in Node environment | `frontend/src/**/*.spec.ts` | `OBSERVED` passing, 85 tests in 17 files; pure TypeScript, no Testing Library or TestBed | `cd frontend && npm test` |
| E2E and accessibility | Playwright 1.65.2, axe-core/playwright 4.14.1 | `frontend/e2e/journeys.spec.ts`, `a11y.spec.ts`, `mobile.spec.ts`, `theme.spec.ts`, `reflow.spec.ts` | `OBSERVED` passing, 121 runs across chromium, firefox and mobile-chromium with deterministic API stubs | `cd frontend && npm run test:e2e` |
| Performance | k6 script, manual only | `infrastructure/load/` | `UNKNOWN` for the current candidate; one old local run predates resilience changes and is not a capacity claim | `k6 run infrastructure/load/*.js` against a seeded stack |
| Security | Trivy filesystem and config, SPDX SBOM, `npm audit --omit=dev --audit-level=high` | `.github/workflows/security.yml` | `OBSERVED` production dependency audit locally; Trivy scan not rerun locally and relies on CI history | `cd frontend && npm audit --omit=dev --audit-level=high` |
| Accessibility / visual | axe-core sweeps on Chromium, mobile overflow checks, 200% zoom reflow and text-spacing overrides, keyboard smoke in Playwright | `frontend/e2e/a11y.spec.ts`, `mobile.spec.ts`, `theme.spec.ts`, `reflow.spec.ts` | `OBSERVED` passing automated checks; manual screen-reader pass `UNVERIFIED` | `cd frontend && npm run test:e2e` |

## 4. CI/CD & Environments

| Environment | Purpose | URL / access | Parity gaps vs production | Data | Test types run here |
|---|---|---|---|---|---|
| Local | Developer feedback and candidate verification | `http://localhost:4200`, backend `:8081` | No TLS edge, no staging scale, providers disabled by default, dev server instead of built frontend image | Synthetic `.test` tenants, random slugs, demo seed | Static, unit, integration, E2E, build, optional manual exploration |
| CI / ephemeral | Automated gates on push and pull request | GitHub Actions; no public environment URL | GitHub-hosted runners use Testcontainers and stubbed E2E; no live external providers | Ephemeral PostgreSQL containers, generated API types, synthetic browser data | Backend verify, contract diff, frontend build and tests, infra checks, security scans |
| Staging / preview | Pre-production validation | None provisioned | Complete parity gap: no staging stack exists | Not available | Staging smoke, full-stack E2E, restore drill, performance are `UNVERIFIED` |
| Production | Release and post-deploy smoke | None deployed | Not applicable yet | Live data absent | Planned read-only synthetic smoke only after a future GO |

- **CI platform / triggers:** GitHub Actions. Workflows `backend-ci`, `frontend-ci`, `contract-ci`, `infrastructure-ci` and `security` run on pull requests and pushes to main with path filters. `OBSERVED` in `.github/workflows/`.
- **Blocking gates today:** backend `./mvnw -B verify` (tests, Checkstyle, Spotless, JaCoCo floors 0.70 line / 0.40 branch), contract diff, frontend build plus 85 Vitest plus 121 Playwright runs with zero retries, Prettier on changed files, compose and Terraform validation, monitoring config checks, Docker builds, Trivy HIGH/CRITICAL, production `npm audit` high gate. `OBSERVED` in workflow files and `frontend/playwright.config.ts`.
- **Artifacts/reports preserved:** JaCoCo report artifact uploaded by `backend-ci`, Playwright traces retained on failure, SPDX SBOM in `security`, generated API types committed. `OBSERVED` in workflow files.
- **Release process / owner:** Solo project owner acts as release owner. `docs/operations/release-checklist.md` and `release-runbook.md` define gates, backup, restore and rollback. `v0.1.0` is tagged as an unsigned release candidate; production release is currently NO-GO. `CONFIRMED` from release checklist and `docs/qa/release-readiness-v0.1.0.md`.

## 5. Quality Goals

| Goal | Current baseline | Target | Status (agreed/proposed/unknown) | Owner |
|---|---|---|---|---|
| Defect escape rate | `UNKNOWN` because no production usage or escaped-defect ledger exists | Under 5% escaped defects once production usage exists | `UNKNOWN` (proposed target) | ProcureFlow maintainer |
| Flaky test rate | `OBSERVED` 0.0% in local repeated runs for changed specs; 30-day CI history measured 2026-12-17 at 0.0% (0 of 546 workflow/commit groups failed then passed on the same commit) | Under 2% of runs with non-deterministic failures | `OBSERVED` meeting target | ProcureFlow maintainer |
| Coverage (line/branch/critical) | Backend line 90.6% and branch 70.7% on the parent candidate; frontend passes build and tests with no coverage tool configured | Critical paths covered by named cases and automated tests; line floor 0.70 and branch floor 0.40 enforced | `CONFIRMED` for enforced floors | ProcureFlow maintainer |
| CI duration | Backend verify about 12-13 minutes locally; frontend build about 21 seconds plus Vitest and Playwright | Backend verify under 15 minutes; critical smoke under 5 minutes | `CONFIRMED` budget | ProcureFlow maintainer |
| Critical smoke duration | Local smoke subset measured in the release report | Under 5 minutes | `CONFIRMED` target | ProcureFlow maintainer |

## 6. Risk Areas

| Area | Risk level / score (if known) | Business impact | Evidence (incident/churn/coverage/dependency) | Notes / proposals |
|---|---|---|---|---|
| Release and operations evidence | Critical 16 (R-6) | A broken deploy without tested rollback or live provider proof could cause outage or silent email/AI failure | No staging, no full-stack restore drill, no live Brevo or Groq proof, no fresh k6 run; `docs/audit/case-study-facts.md` | Blocks production GO; see risk matrix |
| Tenant isolation and authorization | High 10 (R-1) | Cross-tenant leak is a data breach | `TenantIsolationIT`, `AuthorizationMatrixIT`, `DocumentExportIT`, ArchUnit; historical audit found edge cases fixed in PR #46 | Keep 404-before-permission rule under regression |
| Money path accuracy | High 10 (R-2) | Wrong reservations, orders, invoices or payments corrupt financial records | `ApprovalIT`, `BudgetIT`, `OrderIT`, `InvoiceIT` with two-thread races and idempotency | Additional unit coverage for branches is a proposed improvement |
| Authentication and sessions | High 10 (R-3) | Account takeover or broken session stool | `AuthFlowIT`, `JwtServiceTest`, `AuthAttemptThrottleTest`; refresh reuse revokes chain | Theft response and throttle limits are covered; edge rate limits depend on trusted proxy config |
| Accessibility and responsive UI | Medium 6 (R-7) | Exclusion of users relying on assistive tech | 22 axe page sweeps, mobile overflow checks, keyboard smoke; manual screen-reader and zoom passes missing | Manual passes remain deferred |
| Test suite determinism | Medium 9 (R-8) | Flaky gates erode trust and hide regressions | Fixed sleeps removed in this pass; zero retries; no skipped tests; 30-day CI flake rate measured at 0.0% | Re-measure CI flake rate quarterly |
| Import, export and malware scan | Medium 8 (R-9) | Malicious file upload or spreadsheet formula injection | `SupplierImportIT`, `InfectedImportIT`, `ClamAvScannerIT`, `DocumentExportIT` | ClamAV container not part of default local compose; CI IT covers it |
| Audit outbox and notifications | Medium 6 (R-5) | Missing audit evidence or lost notification with silent failure | `AuditIT`, `AuditOutboxIT`, SMTP tests; live Brevo delivery unverified | Live provider proof pending |
| AI provider and quotas | Medium 9 (R-4) | Provider outage or quota race breaks copilot and could affect core request flow | `AiIT`, `AiQuotaIT`, `ConditionalBeansIT`; AI disabled by default with 503; live Groq unverified | Keep AI secondary and behind a port |
| Analytics and multi-currency aggregation | Medium 6 (R-10) | Wrong spend totals across currencies mislead decisions | `AnalyticsIT` mixed currencies split, bounded all-time queries, frontend currency warning | Fresh performance evidence missing |

## 7. Team & Ownership

- **Team size / QA roles:** One maintainer acting as developer, QA engineer, release owner and on-call owner. No separate QA or SDET role. `CONFIRMED`.
- **Test ownership:** The same maintainer owns unit, integration, contract, E2E, accessibility, security and release evidence. Automated gates are the primary reviewer. `CONFIRMED`.
- **Release / on-call / incident owner:** ProcureFlow maintainer (solo project owner). `CONFIRMED`.
- **Stakeholders:** Product owner is the maintainer. There are no external customers, production users or security reviewers yet. `CONFIRMED` from `docs/audit/case-study-facts.md`.

## 8. Conventions

- Test file naming and location: backend unit tests end in `Test.java` under mirrored packages in `backend/src/test/java/com/procureflow/`; integration tests end in `IT.java` at `backend/src/test/java/com/procureflow/` and run through Maven failsafe. Frontend unit tests are `*.spec.ts` beside source under `frontend/src/`; Playwright specs are in `frontend/e2e/`.
- Selector strategy: Playwright uses role, label and text-based locators first; CSS classes are used for specific canvas stages and computed-style probes where no semantic handle exists.
- Test data strategy: synthetic tenants and random slugs created through the real HTTP registration flow; E2E uses Playwright route stubs; no real PII or credentials. See `docs/qa/test-data-plan.md`.
- Branch/PR/review/approval conventions: feature branches, Conventional Commits, pull request with green gates, solo `--no-ff` merge when driving locally. `CONFIRMED` from `context/ai-workflow-rules.md`.
- Reporting/evidence conventions: QA artifacts under `docs/qa/`, audit and skill pass reports under `docs/audit/`, live state in `context/progress-tracker.md`, release operations in `docs/operations/`.

## 9. Open Questions / Unknowns

- Production defect escape rate is unknown because the product has never run in production; owner: ProcureFlow maintainer; matters for calibrating risk likelihood.
- CI 30-day flake rate measured 2026-12-17 from GitHub Actions history for 2026-11-16 to 2026-12-16: 0.0% (0 of 546 groups); owner: ProcureFlow maintainer.
- Staging environment parity and target hardware for the restore/rollback drill are unknown because no staging environment is provisioned; owner: ProcureFlow maintainer.
- Live Brevo sender verification, Groq API key and cost envelope are unknown because no real keys or validated sender are present; owner: ProcureFlow maintainer.
- Fresh k6 throughput and p95 latency under the current candidate are unknown because the only run predates the resilience changes; owner: ProcureFlow maintainer.
- Manual screen-reader results are unknown because that pass was not executed; automated 200% zoom reflow and text-spacing overrides now run in Playwright (`frontend/e2e/reflow.spec.ts`); owner: ProcureFlow maintainer.
- Release signing owner and key custody for the unsigned archive are unknown and outside the repository; owner: ProcureFlow maintainer.
