# Test Strategy: ProcureFlow v0.1.0 Release Candidate

| Field | Value |
|---|---|
| **Status** | APPROVED |
| **Version** | 1.0 |
| **Date** | 2026-12-16 |
| **Owner** | ProcureFlow maintainer (solo project owner) |
| **Team maturity** | Solo project |
| **Source scope / context** | [QA project context](qa-project-context.md) and [risk matrix](risk-matrix.md) version 1.0 at 2026-12-16 |
| **Review cadence / triggers** | Quarterly, after a new product area or external integration, after any incident or escaped defect, and after a dependency or architecture change |

## 1. Executive Summary

ProcureFlow v0.1.0 is an unsigned tagged release candidate for a Spring Boot 4.2.1 and Angular 21 procurement SaaS. The highest repository risks are the missing staging, restore, live-provider and fresh-performance evidence (R-6, score 16), followed by tenant isolation, money-path correctness and authentication (R-1 to R-3, score 10 each). The suite is a pyramid with 187 backend unit and ArchUnit tests, 250 PostgreSQL-backed integration tests, 85 pure TypeScript Vitest tests and 121 deterministic Playwright runs (counts amended 2026-12-19; the approved 2026-12-16 baseline was 123/247). The main investments of this pass are removing wall-clock sleeps and retries, correcting the stale testing documentation, and producing validated risk, strategy, case, critique and release artifacts. The expected outcome is a clean quality gate with an honest NO-GO release recommendation until rollback, live providers and fresh load evidence are proven.

## 2. Scope & Objectives

- **In scope:** Backend REST API under `/api/v1`, identity and session lifecycle, tenant isolation and authorization, suppliers and file import with antivirus scanning, purchase requests, approvals and delegations, budgets, orders and goods receipts, invoices and payments, documents and exports, notifications, audit outbox, analytics, AI copilot and quota ledger behind a port, PostgreSQL migrations V1 to V23, Angular SPA, accessibility and responsive checks, CI gates, test data safety and release readiness evidence for v0.1.0.
- **Out of scope (why):**
  - Cloud provisioning and Terraform apply, because Terraform is a validate-only skeleton and no cloud account is configured.
  - Live Brevo SMTP delivery and live Groq inference, because no validated sender or real API key exists in the repository or this environment.
  - Production capacity claims, because the single local k6 run predates resilience changes and is not a capacity baseline.
  - Native mobile apps, because the product has no mobile client.
  - Jira ticket workflow, because Jira epics and tickets are closed and remain the historical delivery record outside the repository.
- **Measurable objectives:**
  - Keep backend line coverage at or above 70% and branch coverage at or above 40% in every CI run, with 90% or more line coverage on critical money and identity services.
  - Keep the backend verify suite, 85 Vitest tests and 121 Playwright runs green with zero retries and zero skipped tests.
  - Keep the critical-path smoke subset under 5 minutes and the full local release gate under 30 minutes.
  - Hold flaky test rate below 2% once a 30-day CI window exists, with no unmanaged retry setting.
  - Reach zero failing required release evidence rows before a production GO recommendation; today required rows for rollback, staging smoke, live providers and fresh performance remain UNVERIFIED and drive NO-GO.

## 3. Risk Assessment Reference

- **Risk matrix:** [risk-matrix.md](risk-matrix.md), version 1.0 dated 2026-12-16, approved.
- **Top risks (the risk matrix remains the source of truth):**

| Risk ID | Area | Score / Zone | Priority |
|---|---|---|---|
| R-6 | Release and operations evidence gap | 16 Critical | P0 |
| R-1 | Tenant isolation and authorization boundaries | 10 High | P1 |
| R-2 | Money-path correctness and idempotency | 10 High | P1 |
| R-3 | Authentication and session lifecycle | 10 High | P1 |
| R-4 | AI provider failure and quota race | 9 Medium | P2 |
| R-8 | Test suite determinism and gate trust | 9 Medium | P2 |

**Risk-to-test allocation summary:** R-6 is covered by the release evidence table, rollback verification and staged rollout gate in the release report. R-1 and R-2 receive the deepest automated investment through tenant-isolation and authorization matrix integration tests, two-thread money races, idempotency replay tests and durable read-backs. Medium risks receive targeted integration, contract, accessibility and exploratory coverage at lower cost, and low-risk surfaces rely on existing unit and build checks.

## 4. Test Levels & Ownership

| Level / Type | Validates | Owner | Framework / Tool | Target Count / Ratio | Run Frequency / CI Stage | Entry Criteria | Exit Criteria |
|---|---|---|---|---|---|---|---|
| Static checks | Formatting, style and type correctness | ProcureFlow maintainer | Checkstyle, Spotless, Prettier 3.10.2, Angular TypeScript build | Every change | Pre-commit and every pull request | Code compiles and files exist | Zero new style, format or type errors |
| Unit and ArchUnit | Pure business rules, validators, pricing and JWT helpers, module boundaries | ProcureFlow maintainer | JUnit 6, Mockito 5, ArchUnit 1.5.1, jqwik 1.10.2, Vitest 4.1.12 | 235 tests (150 backend plus 85 frontend), about 39% of all test cases | Every commit, backend-ci and frontend-ci | Contracts and inputs known, code compiles | All pass, no skips, critical branches and boundaries covered |
| Integration and API | Real HTTP surface, PostgreSQL migrations V1 to V23, tenant scoping, authorization, idempotency, concurrency, outbox, documents, AI quota | ProcureFlow maintainer | Spring Boot `@SpringBootTest` with random port, `TestRestTemplate`, Testcontainers 2 PostgreSQL 16 and MongoDB 8 | 248 tests in 31 classes, about 41% of all test cases | Every pull request through backend-ci, about 12 to 13 minutes locally | Unit and static checks pass, Docker available | All pass with real migrations, durable state read-backs, no flaky failures |
| Contract | API schema compatibility between backend and generated frontend types | ProcureFlow maintainer | openapi-typescript 7.13.0 against live `/v3/api-docs` | Every endpoint in the live contract | Pull request and main push through contract-ci | Backend jar boots with API docs enabled | Generated types diff is empty |
| End-to-end and accessibility | Critical browser journeys, keyboard and axe checks, mobile overflow, theme behavior against deterministic API stubs | ProcureFlow maintainer | Playwright 1.65.2, axe-core/playwright 4.14.1 | 121 runs, about 21% of all test cases (86 functional, 22 axe, 9 mobile, 4 reflow and text spacing) | Pull request and merge gate through frontend-ci, about 3.1 minutes with 2 workers in CI mode | Frontend build passes, server starts, stubs deterministic | All runs pass on chromium, firefox and mobile-chromium with zero retries |
| Exploratory | Unknown UX, edge cases, IDOR checks and visual judgment not covered by scripts | ProcureFlow maintainer | Manual charters using the qa-craft session template | One charter per risk cycle or major feature | Scheduled before release and after major changes | Charter, risk focus, timebox and seeded environment ready | Session log, debrief, defects or follow-ups and conversion decisions recorded |
| Performance | Read-mix latency and throughput on seeded stack | ProcureFlow maintainer | k6 script in `infrastructure/load/` | One read-mix baseline per candidate before production claims | Manual, required before GO and after major query changes | Representative seed and target-like hardware | Budgets met on current candidate; today UNVERIFIED |
| Security, accessibility and release evidence | Dependencies, secrets, containers, WCAG automated checks, rollback and release gates | ProcureFlow maintainer | Trivy, SPDX SBOM, `npm audit --omit=dev --audit-level=high`, axe-core, release checklist | Every release candidate | Pull request, main push and release gate | Scope, candidate commit and environment fixed | No new high or critical finding; all required release evidence PASS before GO |

## 5. Pyramid Diagnosis & Remediation

**Current counts and baseline:** Unit 272 (187 backend plus 85 frontend) or 41.7%, Integration and API 250 or 38.3%, E2E and accessibility 121 or 20.0% (amended 2026-12-19; approved baseline was 208/247/121). Backend verify takes about 12 minutes locally (12:07 observed 2026-12-27), frontend build about 21 seconds, Playwright 121 runs about 3.3 minutes. Skipped tests: 0. Retries: 0. Flaky test rate: 0.0% in local repeated targeted runs and 0.0% measured over the 30-day CI window (0 of 546 groups). Backend coverage on this candidate is 92.4% line and 75.1% branch (2026-12-17 candidate: 91.85% line and 73.30% branch). Known escapes: historical audit findings existed before PR #46 remediation and are recorded in Stage 3 of the test cases.

**Current shape diagnosis:** Pyramid with an integration-weighted middle. The lower unit layer is substantial on both backend and frontend, the integration and API layer carries the broadest risk coverage over real PostgreSQL migrations, and the Playwright layer stays thin and journey-focused rather than duplicating every business rule. Browser runs are stubbed, so they verify SPA wiring and user journeys without a live backend. The shape is accepted as healthy for a modular monolith with a rich data and authorization surface, though integration cost is the dominant CI duration.

**Target mix:** Unit 35% / Integration 45% / E2E 20% (235 / 248 / 121 today, within tolerance; the E2E share drops naturally as backend unit tests grow). Target CI duration for full release gates under 30 minutes, backend verify under 15 minutes, flaky test rate under 2%, line coverage floor 70%, branch floor 40%, and critical-service line coverage at or above 90%.

**Remediation plan:** No inverted-shape remediation is required because the suite is a pyramid, not an ice-cream cone or hourglass. Continuous improvement actions below keep the shape healthy:

| Issue | Action | Owner | Due | Verification |
|---|---|---|---|---|
| Weak branch coverage in several services such as WorkflowService, InvoiceService and ContactService | Add branch-focused unit tests for the lowest-coverage services without asserting private internals | ProcureFlow maintainer | 2027-03-31 | Fresh JaCoCo report shows improved branch coverage while floors hold |
| Integration suite duration around 9.5 minutes observed (budget 15) | Keep per-class containers, watch slow IT classes and consider targeted reuse of test containers only if isolation proof holds | ProcureFlow maintainer | 2027-03-31 | CI duration trend stays under 15 minutes without flakes |
| No component-level frontend tests and no Testing Library setup | Keep pure TypeScript unit tests and Playwright journey coverage as the chosen split, and add tests only where a real behavior gap appears | ProcureFlow maintainer | 2027-03-31 | Coverage map shows no duplicate assertions across levels |
| Targeted mutation gate (PIT `mutation` profile over money, password, JWT and AI helpers) | Keep the profile manual (not bound to verify), rerun per release, and kill survivors with boundary tests; first run 82%, after boundary tests 99% (100 of 101, one equivalent survivor in MoneyParse) | ProcureFlow maintainer | Per release | Mutation reports stay at 99% or better with no weakened assertions |

## 6. Test Design & Exploratory Approach

- **Systematic test design:** Each risk maps to techniques chosen by failure mode. Equivalence partitioning and boundary value analysis drive amount, quantity, pagination, row-limit and token-lifetime cases. State transition testing drives request status, approval decisions, order and invoice status, and outbox delivery. Decision tables drive permission matrices and AI enable and quota conditions. Idempotency and duplicate-retry design drives every create, receipt, payment and refresh path. Concurrency design drives two-thread race tests on approvals, budget reservations, order creation and payments. Oracles are separated from code under test: expected status, response envelope, schema shape, specific error codes, durable database read-backs, count equality and independent repository queries. Every API case asserts status plus body shape plus a specific value or error code, never status alone. Every state-changing case verifies a durable postcondition or a negative side effect, not only the HTTP response.
- **Exploratory plan:** Charters are scheduled before each release candidate and after any major feature or incident. Priority charters cover tenant-boundary probing on newly added endpoints, mixed-currency display and export spot checks, keyboard and screen-reader behavior on dialogs and tables, and first-use empty states. Each session uses a 45 to 90 minute timebox, logs observations with timestamps and evidence, ends with a debrief and converts actionable findings into regression tests or accepted follow-ups. No exploratory session artifacts are claimed for this pass because the release decision is already blocked by required evidence gaps; the plan is recorded here and owned by the maintainer.
- **Coverage categories:** Normal, boundary, error, permission, state change, idempotency and concurrency, contract, security, accessibility and release operational evidence. Compatibility is limited to current Chromium, Firefox and mobile Chromium viewports; older browsers are out of scope. Non-functional performance is planned but currently UNVERIFIED.
- **Traceability:** Requirements, business rules and invariants in [test-cases.md](test-cases.md) trace to risk IDs and to automated tests or release checks. Where a case is not fully automated, the case names the manual or operational evidence required and the current UNVERIFIED status is surfaced in the release report instead of being hidden.

## 7. Automation, CI & Gates

- **Automation versus manual split:** Deterministic, high-frequency, contract-bound checks are automated: static checks, unit and ArchUnit, integration and API over real PostgreSQL, generated API type contract diff, Playwright journeys, axe sweeps, mobile overflow and dependency security scans. Human judgment stays manual: exploratory UX hunts, manual screen-reader checks (200% zoom reflow and text-spacing overrides are automated), release approval, provider credential validation and full-stack rollback rehearsal. Automation is chosen for repeatability and fast failure localization, not to maximize a test count.
- **CI stages, triggers and budgets:** Pull requests and pushes to main trigger five GitHub Actions workflows. backend-ci runs Checkstyle, Spotless, 187 unit and ArchUnit tests, 250 integration tests and JaCoCo with a 15-minute local budget. frontend-ci runs build, 85 Vitest tests, 121 Playwright runs on chromium, firefox and mobile-chromium with zero retries, plus Prettier on changed files; target under 10 minutes. contract-ci boots the jar, generates TypeScript types and fails on diff. infrastructure-ci validates compose dev and prod configs, Terraform format and validate, monitoring configs, Docker builds and formatting. security runs Trivy filesystem and configuration scans at HIGH and CRITICAL, SPDX SBOM, production `npm audit --omit=dev --audit-level=high` and a report-only full audit. Release verification is a manual gate bound to the release commit and checklist.
- **Quality gates and thresholds:** Pull request gate requires all backend tests and coverage floors line 0.70 and branch 0.40, frontend build and tests, contract diff empty, no new high or critical security finding and no skipped or retried tests. Merge gate requires a green main branch and reviewed diff. Release gate requires every required row in [release-readiness-v0.1.0.md](release-readiness-v0.1.0.md) to be PASS, rollback verified, staging smoke under 5 minutes and no open P0 or P1 issue. Any red gate blocks merge or release.
- **Evidence and artifacts:** JaCoCo report artifact from backend-ci, Playwright trace retained on failure, SPDX SBOM from security, committed generated API types, QA artifacts under `docs/qa/`, pass report under `docs/audit/` and release checklist in `docs/operations/`. Every artifact binds to a commit or candidate and states the environment and timestamp. Unrun or blocked checks are recorded as UNVERIFIED or BLOCKED rather than passed.
- **Determinism and data controls:** No wall-clock sleeps in tests. ApprovalIT backdates a delegation window with one JDBC update. Playwright emulates reduced motion for chart drills and awaits dialog Web Animations instead of fixed delays. Playwright retries are 0 and traces are retained on failure. Per-class Testcontainers isolation prevents cross-class state leaks. Playwright workers are capped at 2 in CI and 4 locally. Flake policy: fix or quarantine same day with owner and expiry under 14 days; retries are not a fix. No current quarantines exist.

## 8. Test Data & Environments

- **Data plan:** Full detail lives in [test-data-plan.md](test-data-plan.md). All data is synthetic. Backend integration fixtures create tenants with random slugs and reserved `.test` domains such as acme and boss, with no real personal data, secrets, tokens or card numbers. Test factories and HTTP registration helpers produce users, requests, approvals, budgets, orders, invoices, suppliers and files inside each test class. The test JWT secret lives only in test resources, is at least 64 characters and is clearly marked test-only. Playwright stubs deterministic API responses and never calls a live backend or external provider. Reset and cleanup rely on minimal fixtures, unique slugs and Testcontainers disposal per class rather than truncating shared state. Any future fixture with sensitive or personal data must be generated or anonymized before use, never copied from production.
- **Environment strategy:**

| Environment | Purpose | Parity gaps vs production | Data | Test types run here | Owner / access |
|---|---|---|---|---|---|
| Local | Developer feedback and candidate verification | No TLS edge, no staging scale, providers disabled by default, Angular dev server instead of the built image | Synthetic `.test` tenants, random slugs, demo seed | Static, unit, integration, contract when backend is booted on port 8081, Playwright, manual exploration | ProcureFlow maintainer |
| CI / ephemeral | Automated gates on pull requests and main | Ephemeral containers and stubbed browser API, no live external providers | Fresh PostgreSQL 16 and MongoDB 8 containers, synthetic browser stubs, generated contract | Backend verify, contract diff, frontend build and Playwright, infra checks, security scans | ProcureFlow maintainer |
| Staging / preview | Pre-production validation and full-stack smoke | Complete gap today, no staging stack is provisioned | Would use synthetic seed and non-production provider credentials | Staging smoke, full-stack E2E, restore drill and load runs are UNVERIFIED | ProcureFlow maintainer |
| Production | Release and post-deploy smoke | Not applicable until a future GO | Live tenant data, read-only synthetic smoke account only | Planned safe post-deploy smoke and monitoring after a future approved GO | ProcureFlow maintainer |

- **Staging versus production:** No staging or production environment exists today, so parity is a known total gap. Browser E2E uses stubs and integration tests use fresh containers, which is appropriate for regression speed but cannot replace a post-deploy smoke, backup restore and live provider check on target infrastructure.

## 9. Quality Gates, KPIs & Metrics

| Strategy Element | KPI | Baseline | Target | Cadence | Owner | Data Source | Action When Red |
|---|---|---|---|---|---|---|---|
| Defect detection | Defect escape rate | UNKNOWN because no production usage exists | Under 5% once production usage exists | Per release and quarterly trend | ProcureFlow maintainer | Incident notes and escaped-defect ledger once usage exists | Classify escape layer and add a regression test and risk update |
| Suite reliability | Flaky test rate | 0.0% in local repeated targeted runs; 30-day CI window measured at 0.0% (0 of 546 groups, 2026-11-16 to 2026-12-16) | Under 2% of runs with non-deterministic failures | Quarterly re-measurement from CI history | ProcureFlow maintainer | CI test history and Playwright trace output | Fix or quarantine the top flakes with owner and expiry under 14 days; classify root cause |
| Coverage | Line plus branch plus risk coverage | Backend 92.4% line and 75.1% branch on this candidate (91.85% and 73.30% on the 2026-12-17 candidate); frontend has no coverage tool configured | Line at least 70%, branch at least 40% enforced; critical services at or above 90% line | Per pull request and monthly review | ProcureFlow maintainer | JaCoCo report and traceability map | Add risk-focused tests; inspect weak assertions rather than hiding behind exclusions |
| Pyramid shape | Unit to integration to E2E ratio | 272 unit to 250 integration to 121 E2E, about 42 to 38 to 20 percent | 35 to 45 to 20 percent ratio | Monthly review | ProcureFlow maintainer | Test inventory and CI counts | Avoid E2E growth for logic rules; push rules down to unit or integration |
| Feedback speed | CI duration per stage and total | Backend verify 12 to 13 minutes locally, frontend Playwright 3.1 minutes in CI mode, build about 21 seconds | Backend under 15 minutes, full release gate under 30 minutes, smoke under 5 minutes | Weekly review during active development | ProcureFlow maintainer | GitHub Actions run timing and local logs | Profile slowest class or journey; optimize or shard before adding more suites |
| Release confidence | Required release evidence pass rate and smoke duration | 0 open release blockers in code, but rollback, staging smoke, live providers and fresh performance are UNVERIFIED | 100% required rows PASS and smoke at or under 5 minutes before GO | Every release candidate | ProcureFlow maintainer | Release readiness report and checklist | Block GO, keep NO-GO, fix evidence gap and re-run on the same candidate |
| Exploratory | Charters completed versus planned and findings converted | No sessions logged for this pass; process defined | Every planned risk charter completed with debrief and conversion decision | Per release cycle | ProcureFlow maintainer | Exploratory session artifacts under `docs/qa/` | Cover unexplored risk area or revise charter and allocate time |
| Test data safety | Real PII or secret findings and cleanup drift | 0 real PII or secrets observed in tests; no shared state across containers | 0 findings and 0 drift in every run | Per pull request and suite run | ProcureFlow maintainer | Repository scan, test review and fresh container evidence | Remove or rotate leaked data, fix factories or cleanup, and add a scan gate |

## 10. Rollout, Timeline & Ownership

| Phase / Milestone | Deliverables | Owner | Due | Exit Criteria / Evidence |
|---|---|---|---|---|
| Phase 1 Foundation | Risk matrix, test strategy, corrected testing docs, determinism fixes and zero-retry Playwright configuration | ProcureFlow maintainer | 2026-12-16 | Validated risk and strategy artifacts; local backend, frontend build, Vitest and Playwright gates green |
| Phase 2 Coverage and automation | Structured test cases with historical-bug completion, test data plan and QA self-critique | ProcureFlow maintainer | 2026-12-16 | Validated case, critique and automation-plan artifacts with clean verdict |
| Phase 3 Release gates and operations | Release readiness report with honest NO-GO, rollback and staging drill plan, live provider proof plan and fresh k6 run | ProcureFlow maintainer | Before any production GO, target 2027-01-31 | Verified rollback on target hardware, live provider proof, fresh performance report and 100% required release evidence PASS |
| Ongoing review | Re-score risks, review flake rate, add tests for branch gaps and run exploratory charters | ProcureFlow maintainer | Quarterly and after each incident or major change | Updated revision history, re-approved strategy and measured trend |

## 11. Tool Selection Rationale

**Decision:** Keep the existing per-language standard stack instead of adding a second framework per level. JUnit 6, Mockito 5 and ArchUnit 1.5.1 for the Java 25 backend; Spring Boot Test with TestRestTemplate and Testcontainers 2 for integration; Vitest 4.1.12 for pure frontend TypeScript; Playwright 1.65.2 with axe-core for browser journeys and accessibility; openapi-typescript for the contract diff; k6 for manual load. Reuse was chosen because every tool already fits the stack, is maintained, has no license cost and keeps CI and onboarding simple for a solo maintainer.

| Criterion (weight) | Selected stack | Alternative: Jest plus Testing Library components | Alternative: Cypress |
|---|---:|---:|---:|
| Fits tech stack (25%) | 5 | 3 | 3 |
| Team familiarity (20%) | 5 | 4 | 3 |
| CI integration (15%) | 5 | 4 | 3 |
| Community and docs (10%) | 5 | 5 | 4 |
| Maintenance and TCO (10%) | 5 | 4 | 3 |
| Speed and feedback (10%) | 4 | 4 | 3 |
| License and cost (5%) | 5 | 5 | 3 |
| Reporting and observability (5%) | 4 | 4 | 4 |
| **Weighted total** | 4.75 | 3.90 | 3.15 |

**Rationale and TCO notes:** The selected stack already covers 272 unit tests, 250 integration tests and 121 browser runs without extra setup or license cost. Adding jest-dom or Angular TestBed would mean maintaining a second component harness that duplicates Playwright journey assertions, and Cypress would replace a working Playwright and axe setup at migration cost with no risk coverage gain. The main TCO risks are browser download size and backend integration duration; both are controlled with pinned versions, CI caching and per-class container isolation. A full mutation gate would add minutes to the pipeline for a solo project, so mutation runs as a targeted PIT profile over the pure money, password, JWT and AI helpers (99% killed), not as a verify-bound gate.

## 12. Risks, Assumptions & Open Questions

| ID | Risk / assumption / question | Impact | Mitigation / next step | Owner | Trigger / date |
|---|---|---|---|---|---|
| A-1 | Single maintainer owns development, QA and release | Coverage and review capacity depend on one person | Keep deterministic gates, documented checklists and automated negative controls as the primary reviewer | ProcureFlow maintainer | Ongoing |
| A-2 | v0.1.0 is an unsigned release candidate with no production users | Defect escape rate and real traffic behavior are unknown | State NO-GO until operational evidence exists; use repository evidence for likelihood estimates | ProcureFlow maintainer | Before any production GO |
| Q-1 | Where will staging and target rollback hardware live | Blocks staging smoke, restore drill and fresh load evidence | Provision a minimal staging environment and schedule the rollback rehearsal | ProcureFlow maintainer | Before GO, target 2027-01-31 |
| Q-2 | Which Brevo sender and Groq key and cost ceiling are approved | Blocks live email and AI proof | Validate sender, store keys outside the repository and run a smoke with cost cap | ProcureFlow maintainer | Before GO, target 2027-01-31 |
| Q-3 | What is the real 30-day CI flake rate | Resolved 2026-12-17: measured from GitHub Actions history for 2026-11-16 to 2026-12-16 at 0.0% (0 of 546 workflow/commit groups); re-measure quarterly | Quarterly re-measurement from `gh run list` history | ProcureFlow maintainer | Quarterly |
| R-11 | Full-stack restore and rollback remain unverified | A broken production deploy could cause extended outage or data loss | Keep release recommendation NO-GO until the rollback drill passes on target hardware | ProcureFlow maintainer | Before GO |

## 13. Revision History & Approval

| Version | Date | Author | Change summary |
|---|---|---|---|
| 1.0 | 2026-12-16 | ProcureFlow maintainer | QA craft pass: accurate test inventory and gates, validated risk-based strategy, determinism remediation and honest release limits |

| Field | Value |
|---|---|
| **Approval requested for** | Test strategy, KPI table and rollout plan (G2) |
| **Status** | APPROVED |
| **Approved by** | ProcureFlow maintainer (solo project owner) |
| **Approval date** | 2026-12-16 |
| **Version approved** | 1.0 at 7c9627e plus QA pass changes |
| **Scope of approval** | Levels, tools, determinism rules, gates and KPI targets for the v0.1.0 release candidate; material changes to scope or gates need fresh approval |
