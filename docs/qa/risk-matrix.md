# Risk Matrix: ProcureFlow v0.1.0 Release Candidate

| Field | Value |
|---|---|
| **Status** | APPROVED |
| **Version** | 1.0 |
| **Date** | 2026-12-16 |
| **Owner** | ProcureFlow maintainer (solo project owner) |
| **Source scope / context** | [QA project context](qa-project-context.md) at 2026-12-16; repository base `7c9627e` plus QA pass changes |

## 1. Scope & Context

**In scope:** The ProcureFlow v0.1.0 release candidate across backend API, Angular SPA, PostgreSQL migrations V1-V23, audit outbox, AI provider port and quota ledger, import and export pipelines, accessibility, security scans, CI gates, test data and release operations readiness.

**Out of scope (why):**
- Cloud infrastructure apply and Terraform state backend, because Terraform is a validate-only skeleton and no cloud account is configured.
- Live Brevo SMTP delivery and live Groq inference, because no validated sender or real API key is present in the repository or this environment.
- Production performance capacity claims, because the only k6 run predates the resilience changes and was executed on a small local seed.
- Mobile native applications and public sign-up, because neither exists in the product scope.
- Jira delivery tracking as a live system, because Jira epics and tickets are closed and remain the historical delivery record outside this repository.

**Assumptions / stakeholders:**
- Single maintainer acts as developer, QA owner, release owner and on-call owner. CONFIRMED.
- `v0.1.0` is an unsigned tagged release candidate, not a production release. CONFIRMED from `VERSION`, the annotated tag and `README.md`.
- No production users, real customer data or staging environment exist. CONFIRMED from `docs/audit/case-study-facts.md` and `qa-project-context.md`.
- Live provider proof, staging smoke, rollback rehearsal on target hardware and fresh load evidence are required before a production GO. ASSUMED (delegated) to the maintainer as release owner.
- Production defect escape rate is UNKNOWN because no production usage exists; scores use repository evidence and conservative likelihood. The 30-day CI flake rate was measured on 2026-12-17 from GitHub Actions history (see section 6).

## 2. Scoring Rubric

**Risk Score = Impact (1-5) x Likelihood (1-5).** Zones: Critical 15-25, High 10-14, Medium 5-9, Low 1-4.

| Score | Impact (how bad if it fails) | Likelihood / Probability (how likely to fail) |
|---:|---|---|
| 5 | Catastrophic: revenue loss, data breach, legal or safety issue, widespread outage or irrecoverable data | Frequent: expected in most releases; high churn, complexity, no tests or known debt |
| 4 | Major: large segment or SLA breach, data corruption, major journey broken with costly workaround | Likely: probable this quarter; recent changes, partial coverage or complex dependencies |
| 3 | Moderate: workflow disrupted, workaround exists, limited segment | Possible: has happened before; moderate complexity or coverage |
| 2 | Minor: cosmetic or minor UX, slow non-critical path, small subset | Unlikely: stable or simple, good coverage, low change |
| 1 | Negligible: no user impact, internal or cosmetic | Rare: well tested, rarely changed, simple |

**Scoring guidance:** Impact and Likelihood are scored independently using repository evidence. Severity (impact) is not a substitute for composite risk. Assumptions are labelled explicitly.

## 3. Ranked Risk Matrix

| Risk ID | Area / Feature | Impact (1-5) | Likelihood (1-5) | Score | Zone | Priority / Rank | One-sentence justification (required for High/Critical) | Owner |
|---|---|---:|---:|---:|---|---|---|---|
| R-6 | Release and operations evidence gap | 4 | 4 | 16 | Critical | P0 / 1 | No staging environment, no full-stack restore or rollback drill on target hardware, no live Brevo or Groq proof and no fresh k6 run exist for this candidate, so a production release cannot be supported by evidence today. | ProcureFlow maintainer |
| R-1 | Tenant isolation and authorization boundaries | 5 | 2 | 10 | High | P1 / 2 | A cross-tenant read or write leaks customer procurement data, and while TenantIsolationIT and AuthorizationMatrixIT cover the 404-before-permission rule, any new endpoint can bypass it. | ProcureFlow maintainer |
| R-2 | Money-path correctness and idempotency | 5 | 2 | 10 | High | P1 / 3 | Wrong budget reservations, duplicate orders, over-invoicing or double payments corrupt financial records, mitigated by row locks, client references and two-thread race tests. | ProcureFlow maintainer |
| R-3 | Authentication and session lifecycle | 5 | 2 | 10 | High | P1 / 4 | Refresh token reuse, throttle bypass or a weak JWT configuration can enable account takeover, mitigated by rotation, reuse revocation, throttling and boot-time secret checks. | ProcureFlow maintainer |
| R-4 | AI provider failure and quota race | 3 | 3 | 9 | Medium | P2 / 5 | Provider latency or a quota race could degrade copilot and extraction flows, mitigated by the AiProvider port, disabled-by-default 503 behavior and atomic quota reservation. | ProcureFlow maintainer |
| R-8 | Test suite determinism and gate trust | 3 | 3 | 9 | Medium | P2 / 6 | Flaky waits or retries can hide regressions and erode trust in a solo-maintained gate, mitigated by removing wall-clock sleeps, zero Playwright retries and per-class containers. | ProcureFlow maintainer |
| R-9 | Import, export and antivirus handling | 4 | 2 | 8 | Medium | P2 / 7 | A malicious upload or spreadsheet formula injection can compromise exports or the host, mitigated by ClamAV scanning, size and row limits and formula guards in DocumentExportIT. | ProcureFlow maintainer |
| R-5 | Audit outbox and notification delivery | 3 | 2 | 6 | Medium | P2 / 8 | A lost audit event or notification weakens traceability, mitigated by the transactional outbox, retry with backoff, alert counter and after-commit notification delivery. | ProcureFlow maintainer |
| R-7 | Accessibility and responsive UI regressions | 3 | 2 | 6 | Medium | P2 / 9 | A regression in contrast, focus, labels or mobile reflow excludes users, mitigated by 22 axe page sweeps, mobile overflow checks and keyboard smoke tests, though manual passes are missing. | ProcureFlow maintainer |
| R-10 | Analytics and multi-currency correctness | 3 | 2 | 6 | Medium | P2 / 10 | Merging different currencies or loading unbounded entity sets can misstate spend and slow dashboards, mitigated by server-side split aggregates, bounded reads and AnalyticsIT coverage. | ProcureFlow maintainer |

## 4. Failure-Mode Analysis (required for every score >= 10)

### R-6 Release and operations evidence gap (Score 16, Critical)

- **Failure mode:** A deployment fails or corrupts data and the team cannot restore within the target window, or email and AI integrations fail silently because they were never proven live.
- **Trigger:** Promoting the candidate without a rehearsed rollback on target hardware, with unvalidated Brevo sender or Groq key, or with stale performance assumptions.
- **Blast radius:** Every tenant on the deployment; email verification, password reset and notifications stop; AI features return 503; corrupted data may require backup restore with unverified recovery time.
- **Detection method:** Post-deploy smoke failures, health checks, 5xx rate and latency alerts, audit outbox failed counter and oldest-age gauge, operator report; none of these has been exercised against a production-like rollout.
- **Current mitigation / tests:** Release runbook and checklist exist, compose dev and production-shape configs validate, Prometheus and Alertmanager configs are checked in CI, backup and restore scripts have local tag-switch and GPG drills, and conditional provider switches are covered by ConditionalBeansIT and disabled-mode tests.
- **Gap:** No staging environment, no full-stack restore or rollback drill on target hardware, no signed release record, no live Brevo or Groq evidence and no fresh k6 run for this candidate. This gap drives the NO-GO recommendation.

### R-1 Tenant isolation and authorization boundaries (Score 10, High)

- **Failure mode:** A request in one tenant can read, mutate, export or infer the existence of another tenant's records, or a member performs an action outside their permissions.
- **Trigger:** A new repository query or controller path omits tenant scoping, checks permission before tenant, or leaks existence through 403 instead of 404.
- **Blast radius:** All tenants whose records are exposed; procurement requests, suppliers, budgets, orders, invoices, audit rows and exports are confidential business data.
- **Detection method:** TenantIsolationIT, AuthorizationMatrixIT, DocumentExportIT cross-tenant cases and ArchUnit boundaries; no production monitoring exists yet because no production deployment exists.
- **Current mitigation / tests:** TenantFilter populates TenantContext and clears it in finally; repositories use tenant-scoped queries; cross-tenant reads and writes answer 404 before permission checks; drafts are visible only to requester and tenant admins; audit outbox is tenant-scoped.
- **Gap:** Permission-matrix negative paths in `AuthorizationMatrixIT` and `TenantIsolationIT` now assert the full error envelope (status, exact code, non-blank message and traceId, no exception text) through the shared `assertErrorEnvelope` helper, and `RestExceptionHandlerTest` pins every handler mapping. A structural gate now requires tenant-owned repository reads to name the tenant in the derived path or Query (documented exceptions only), complementing ArchUnit and IT coverage (2026-12-27).

### R-2 Money-path correctness and idempotency (Score 10, High)

- **Failure mode:** Approval reserves budget twice or loses a reservation on cancel, order creation races cancellation, or retries double-book receipts, invoices or payments.
- **Trigger:** Concurrent approval, cancel and order requests; duplicate payment or receipt client references; replay after a lost reply; mixed-currency amounts merged or rounded incorrectly.
- **Blast radius:** Budgets, purchase requests, orders, invoices and payment records for affected tenants; financial reporting and audit trail become wrong.
- **Detection method:** OrderIT, BudgetIT, InvoiceIT, ApprovalIT and ProcurementIT two-thread race tests, idempotency replay assertions, server-side totals and durable read-backs; integration tests fail on duplicate effects.
- **Current mitigation / tests:** Row locks on money-moving paths; per-tenant unique clientReference for receipts and payments; Idempotency-Key scoped to tenant and requester with REQUIRES_NEW loser handling; immutable decisions; budget reservation released on cancel; integer minor units with ISO currency; mixed currencies split.
- **Gap:** A targeted PIT mutation gate now covers the pure money, password, JWT and AI-validation helpers (99% killed, one equivalent survivor) via the `mutation` Maven profile. Property-based tests now cover the money-parsing helpers (jqwik, 5 properties) and InvoiceService gained 22 branch-focused unit tests (2026-12-19); property coverage now also spans MoneyText round-trips and PasswordPolicy invariants (2026-12-27); widening further stays future work.

### R-3 Authentication and session lifecycle (Score 10, High)

- **Failure mode:** An attacker reuses a refresh token, bypasses throttling, logs in with a weak or default secret, or keeps a session alive after logout or password change.
- **Trigger:** Refresh token replay or race, spoofed forwarded-for headers, placeholder JWT secret, credential reset or role demotion, token parsing differences between browsers.
- **Blast radius:** Any account or tenant reachable through stolen or forged tokens; workspace takeover is possible for admin accounts.
- **Detection method:** AuthFlowIT, AccountIT, InviteIT, RoleProvisioningIT, JwtServiceTest, AuthAttemptThrottleTest and Playwright expired-session journey; boot-time secret validation fails startup on placeholder secrets.
- **Current mitigation / tests:** HS512 access tokens with 15-minute lifetime; single-use opaque refresh tokens hashed at rest with reuse revoking the chain; login, refresh, reset and invite throttles; per-tenant disambiguation; password policy; logout revocation; base64url padding restored before browser JWT parsing.
- **Gap:** Rate limiting depends on the trusted edge overwriting X-Forwarded-For and the backend staying unpublished; no edge or WAF configuration is deployed or tested end to end.

## 5. Risk-to-Coverage Allocation

| Risk ID | Zone | Required test levels / automation | Exploratory / monitoring | Current coverage | Gap / priority / owner |
|---|---|---|---|---|---|
| R-6 | Critical | Release evidence table, staged rollout plan, rollback rehearsal, migration boot, smoke under 5 min, security and contract gates | Manual release review and post-deploy observation plan | Local backend and frontend gates pass; rollback, staging smoke, live providers and fresh performance UNVERIFIED | P0 release blocker; owner ProcureFlow maintainer; complete drill and provider proof before GO |
| R-1 | High | Integration tenant-isolation matrix, API permission matrix, document export cross-tenant cases, ArchUnit boundary rules | Exploratory IDOR and draft-visibility checks per release | TenantIsolationIT, AuthorizationMatrixIT, DocumentExportIT, ArchitectureRulesTest pass; negative paths assert the full error envelope | P1; review new endpoints for tenant scoping; owner ProcureFlow maintainer |
| R-2 | High | Integration two-thread race tests, idempotency replay tests, budget and invoice boundary tests, unit pricing helpers | Exploratory retry and mixed-currency scenarios | OrderIT, BudgetIT, InvoiceIT, ApprovalIT, ProcurementIT, money unit and property tests pass; InvoiceService has 22 branch unit tests | P1; widen property-based coverage beyond money parsing when helpers change; owner ProcureFlow maintainer |
| R-3 | High | Integration auth flows, refresh reuse and concurrent refresh, throttle tests, unit JWT tests, E2E expired session | Exploratory header-spoofing and session revocation checks | AuthFlowIT, AccountIT, InviteIT, JwtServiceTest, AuthAttemptThrottleTest, Playwright session expiry pass | P1; document edge trust assumption in release checklist; owner ProcureFlow maintainer |
| R-4 | Medium | Integration AI disabled 403 and 503 paths, atomic quota tests, conditional bean tests, stubbed copilot E2E | Provider failure spot check and quota monitoring review | AiIT, AiQuotaIT, ConditionalBeansIT and copilot Playwright journeys pass | P2; live Groq proof unverified; owner ProcureFlow maintainer |
| R-5 | Medium | Integration audit outbox relay, rollback and retry tests, notification tests, after-commit delivery | Operator review of outbox failed counter and oldest-age gauge | AuditIT, AuditOutboxIT, NotificationIT pass; live Brevo delivery UNVERIFIED | P2; live provider proof unverified; owner ProcureFlow maintainer |
| R-7 | Medium | Playwright axe page sweeps, mobile overflow checks, 200% zoom reflow and WCAG text-spacing overrides, keyboard smoke, contrast token review | Manual screen-reader session | Automated a11y, mobile, reflow and text-spacing checks pass; manual screen-reader pass UNVERIFIED | P2; schedule manual screen-reader session; owner ProcureFlow maintainer |
| R-8 | Medium | Deterministic integration and Playwright tests, zero retries, parallel workers, repeated targeted runs, coverage floors | CI flake-rate review over 30-day window | Changed tests pass repeated and parallel local runs; zero skipped tests; 30-day CI flake rate measured at 0.0% (0 of 546 workflow and SHA groups failed then passed on the same commit, 2026-11-16 to 2026-12-16) | P2; keep zero-retry rule and re-measure quarterly; owner ProcureFlow maintainer |
| R-9 | Medium | Supplier import validation and ClamAV infected-file IT, export formula-injection and row-cap IT | Malicious file and large export spot checks | SupplierImportIT, InfectedImportIT, ClamAvScannerIT, DocumentExportIT pass | P2; no manual fuzzing; owner ProcureFlow maintainer |
| R-10 | Medium | AnalyticsIT aggregation, period filter, bounded all-time reads, mixed currencies split, Playwright currency journeys | Dashboard spot check with synthetic multi-currency seed | AnalyticsIT and Playwright analytics journeys pass | P2; fresh performance evidence missing; owner ProcureFlow maintainer |

## 6. Assumptions & Unknowns

- Production defect escape rate is UNKNOWN because the product has no production usage; likelihood scores are conservative repository-based estimates.
- CI 30-day flake rate measured 2026-12-17 from GitHub Actions history for 2026-11-16 to 2026-12-16: 613 runs, 520 success, 57 failure, 36 cancelled. Grouped by workflow, commit and event, 0 of 546 groups failed and then passed on the same commit, so the flake rate is 0.0%. All 49 failure-without-success groups are explained true positives: 48 Dependabot upgrade pull requests (blocked major upgrades) and one scheduled security run on 2026-11-16 whose npm audit HIGH findings were later fixed. Main push and schedule runs: 202 runs, 174 success, 1 failure (that security run), 27 cancelled as superseded.
- Live Brevo sender validation and Groq API quota, latency and cost behavior are UNKNOWN; owner ProcureFlow maintainer.
- Target hardware restore time and backup integrity are UNKNOWN until a full-stack restore or rollback drill runs on target hardware; owner ProcureFlow maintainer.
- k6 read-mix latency and throughput under the current candidate are UNKNOWN; the existing local run predates resilience changes and is not a capacity claim.
- Manual screen-reader results are UNKNOWN because a human assistive-technology pass was not executed. Automated 200% zoom reflow (640 CSS px viewport) and WCAG 1.4.12 text-spacing overrides now run in Playwright (`frontend/e2e/reflow.spec.ts`).

**Reassessment triggers:** within 48 hours of any incident or near-miss, after adding a new product area or external integration, after a dependency or architecture change, after the first staging deploy, and at the quarterly review due 2027-03-31.

## 7. Approval

| Field | Value |
|---|---|
| **Approval requested for** | Risk matrix and rankings (G1 hard gate) |
| **Status** | APPROVED |
| **Approved by** | ProcureFlow maintainer (solo project owner) |
| **Approval date** | 2026-12-16 |
| **Version approved** | 1.0 at 7c9627e plus QA pass changes |
| **Scope of approval** | Risk identification, scoring and coverage allocation for the v0.1.0 release candidate; test cases may be designed from this approved baseline and any new risk requires re-scoring |
