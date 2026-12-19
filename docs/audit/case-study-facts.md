# Case-study facts: claims and evidence

This file is the source for the portfolio case study. Each claim must be backed by a repository path, a command or a CI run. Claims that only the author can confirm are listed separately.

Last checked on 2026-12-19 against `main` at `29efd6a`: test counts, commit counts and the upgrade-path test rechecked locally on 2026-12-19; the CI run links below are the 2026-12-17 runs at `70d5e50`. Previous check: 2026-12-17 at `70d5e50`.

## Proven

| Claim | Evidence |
| --- | --- |
| Solo project, active since 2026-10-08; 382 non-Dependabot commits (397 total, 15 Dependabot). | `git log --format='%an' \| sort \| uniq -c`; `git rev-list --count HEAD`; first commit 2026-10-08. |
| 12 backend modules, 19 controllers, 118 HTTP mappings, 35 JPA entities, 23 Flyway migrations. | `backend/src/main/java/com/procureflow/` business module directories (identity, organization, supplier, procurement, approval, budget, purchaseorder, invoice, notification, audit, analytics, ai); `@RestController` / `@*Mapping` counts; 35 classes with a standalone `@Entity`; `backend/src/main/resources/db/migration/`. |
| Backend on Java 25 LTS and Spring Boot 4.1.3. | `backend/pom.xml` parent and `java.version`; `backend/Dockerfile` Temurin 25; `.github/workflows/backend-ci.yml`. |
| 248 integration tests + 150 unit/ArchUnit tests (247/123 at the linked CI run; +1 upgrade IT and +27 unit tests landed 2026-12-19, full unit suite re-run green locally). | [Backend CI run](https://github.com/AhmedOL0/ProcureFlow/actions/runs/50063625940); `backend/src/test/java/com/procureflow/`; `FlywayUpgradeIT`, `InvoiceServiceTest`, `MoneyParsePropertiesTest`. |
| 85 Vitest tests + 121 Playwright runs. | [Frontend CI run](https://github.com/AhmedOL0/ProcureFlow/actions/runs/50063622544); `frontend/src/**/*.spec.ts`; `frontend/e2e/`. |
| Last JaCoCo run: 91.8% line, 73.3% branch (91.77% / 73.30% in the CI artifact). Floors 0.70 line / 0.40 branch. | [Backend CI run](https://github.com/AhmedOL0/ProcureFlow/actions/runs/50063625940) artifact; `backend/target/site/jacoco/jacoco.csv`; `backend/pom.xml` JaCoCo configuration. |
| Targeted PIT mutation run: 101 mutants, 100 killed (99%), 0 no-coverage; the survivor is an equivalent `MoneyParse` mutant. | [QA-craft pass](https://github.com/AhmedOL0/ProcureFlow/blob/main/docs/audit/qa-craft-pass-2026-12-16.md) sections F-7 and Verification evidence; `backend/target/pit-reports`; `-Pmutation` profile. |
| 30-day CI flake measurement: 613 runs from 2026-11-16 to 2026-12-16, 0 of 546 workflow/commit groups flaked (0.0%). | [QA-craft pass](https://github.com/AhmedOL0/ProcureFlow/blob/main/docs/audit/qa-craft-pass-2026-12-16.md) section F-7 (GitHub Actions history; all 49 failure groups explained). |
| Cross-tenant access returns 404, never 403. Error envelope pinned across ITs and handlers. | [TenantIsolationIT.java](https://github.com/AhmedOL0/ProcureFlow/blob/main/backend/src/test/java/com/procureflow/TenantIsolationIT.java); [AuthorizationMatrixIT.java](https://github.com/AhmedOL0/ProcureFlow/blob/main/backend/src/test/java/com/procureflow/AuthorizationMatrixIT.java); `InvalidPathVariableIT.java`; `RestExceptionHandlerTest.java`; `assertErrorEnvelope`. |
| Money invariants: order vs cancel lock, idempotency, atomic budget reservation, 409 on overspend. | `OrderIT.java`, `BudgetIT.java`, `ApprovalIT.java`; [security and tenancy](https://github.com/AhmedOL0/ProcureFlow/blob/main/docs/architecture/security.md). |
| Audit is a transactional outbox with after-commit delivery, retry and alerts. | `AuditOutboxRelay`, `V23__audit_outbox.sql`, `AuditOutboxIT`, [ADR-014](https://github.com/AhmedOL0/ProcureFlow/blob/main/docs/decisions/ADR-014-transactional-audit-outbox.md), `infrastructure/monitoring/prometheus/alerts.yml`. |
| QA-craft pass executed phases 0 to 6; gates G0 to G5 PASS; release gate G6 NO-GO. Automated quality CLEAN; QA and release owner recommend NO-GO for production because rollback, staging smoke, live provider proof and fresh performance evidence are unverified. | [QA-craft pass](https://github.com/AhmedOL0/ProcureFlow/blob/main/docs/audit/qa-craft-pass-2026-12-16.md); `docs/qa/qa-project-context.md`, `risk-matrix.md`, `test-strategy.md`, `test-cases.md`, `automation-plan.md`, `test-data-plan.md`, `self-critique.md`, [release readiness](https://github.com/AhmedOL0/ProcureFlow/blob/main/docs/qa/release-readiness-v0.1.0.md); PRs [#125](https://github.com/AhmedOL0/ProcureFlow/pull/125) and [#126](https://github.com/AhmedOL0/ProcureFlow/pull/126). |
| v0.1.0 release candidate, tagged 29 November 2026 at `66f042f`, unsigned; `VERSION=0.1.0`; no newer tag or candidate. Post-tag hardening on main is maintenance, not release signing. | [Release tag](https://github.com/AhmedOL0/ProcureFlow/releases/tag/v0.1.0); `VERSION`; annotated tag says release candidate; README status block; `CHANGELOG.md`. |
| README, changelog and tag use the same release language. | `README.md` status block; `CHANGELOG.md`; annotated tag; [release checklist](https://github.com/AhmedOL0/ProcureFlow/blob/main/docs/operations/release-checklist.md) unsigned. |
| CI workflows: backend, frontend, contract, infrastructure, security, all green on `70d5e50`. | [Backend](https://github.com/AhmedOL0/ProcureFlow/actions/runs/50063625940), [frontend](https://github.com/AhmedOL0/ProcureFlow/actions/runs/50063622544), [contract](https://github.com/AhmedOL0/ProcureFlow/actions/runs/50063622634), [infrastructure](https://github.com/AhmedOL0/ProcureFlow/actions/runs/50063622522), [security](https://github.com/AhmedOL0/ProcureFlow/actions/runs/50063622693). |
| Trivy: 0 high/critical vulnerabilities; `npm audit --omit=dev`: 0 production vulnerabilities. | [Security CI run](https://github.com/AhmedOL0/ProcureFlow/actions/runs/50063622693). |
| One local k6 run: 5 VUs, 2 min, p50 6.9 ms, p95 20.5 ms, 0/2322 failures. No fresh performance evidence on the candidate. | [Load probe README](https://github.com/AhmedOL0/ProcureFlow/blob/main/infrastructure/load/README.md); QA-craft pass limits. |
| AI copilot behind a provider port: Groq `openai/gpt-oss-120b`, quotas, `AI_ENABLED=false` by default. | `backend/src/main/resources/application.yml`; `GroqAiProvider`; `AiQuotaService`; [ADR-005](https://github.com/AhmedOL0/ProcureFlow/blob/main/docs/decisions/ADR-005-groq-provider-abstraction.md). |
| No public demo instance; local compose with synthetic seed data. | No public app URL in the repo; `docker-compose.yml`; [demo walkthrough](https://github.com/AhmedOL0/ProcureFlow/blob/main/docs/demo.md). |
| Playwright uses deterministic API doubles. The EN screenshots 01-09 and 36 come from the seeded demo workspace; the FR screenshots 42/43 come from the doubles. | `frontend/playwright.config.ts` / e2e setup; [capture-fr.mjs](https://github.com/AhmedOL0/ProcureFlow/blob/main/frontend/scripts/capture-fr.mjs); `docs/screens/`. |
| License is proprietary; source is public for review. | [LICENSE](https://github.com/AhmedOL0/ProcureFlow/blob/main/LICENSE). |

## Partial or caveated

| Claim | Caveat |
| --- | --- |
| Login throttling is implemented. | 10/min/account + 120/h/IP on login, 600/h refresh, 60/h register, reset/invite limits. No WAF/edge layer. |
| Joins are invite-only. | Invite token, 7 days, single-use, bound to email/workspace/roles, email verification. A stale comment in `AuthService` still mentions the old open-slug path; the code is invite-only. |
| Backup/restore is implemented. | GPG AES-256 dump, tamper rejection, restore scratch, PITR zero-loss, local RTO ~100 s. No restore on target hardware; checklist not signed; QA release gate marks rollback UNVERIFIED. |
| Pagination is implemented. | Main directories, inbox, audit, notifications, users, departments, memberships and AI history are paged. Workflows/steps, delegations, budget reservations and invites remain unpaged `List`s. |
| Load test exists. | One local run, small seed, 5 VUs, no p99, no throughput, run predates the resilience phase. Not a scale claim. |
| Release checklist exists. | It is a template/runbook. Demo gate has partial checks; test-env and first-tenant gates remain open. No signed release record. |
| AI copilot is implemented. | No live Groq proof, no golden set, no quality/latency/cost benchmark. It is a credible feature behind a port, not a headline differentiator. |
| QA artifacts exist. | Risk matrix, test strategy, 13 structured cases, automation and data plans, self-critique and release-readiness report in `docs/qa/`; staging smoke and live provider proof are UNVERIFIED. |
| Automated accessibility checks exist. | 22 axe runs and 4 reflow/text-spacing runs in Playwright; manual screen-reader pass is UNVERIFIED. |

## Not provable from the repository

- Hours worked.
- Personal motivation and origin story.
- Exact line-level authorship versus AI assistance.
- External help that did not commit.
- Whether anyone used the demo, even informally.

If AI was used as an assistant, the honest wording is: “I used AI as a coding assistant; I kept the architecture, the decisions and the verification.” Do not claim “100% hand-written” unless that is true.

## Do not claim

- Production-ready or enterprise-ready (QA release recommendation is NO-GO for production).
- Real users or a paying tenant.
- Live AI or live email delivery.
- External security audit, pentest or DAST.
- HA, scalable, 99.9% uptime.
- Throughput or “load tested at scale”.
- “All endpoints paginated.”
- “Release checklist signed.”
- “All screenshots are from v0.1.0.”

## The five claims to keep

1. Solo project, active since 2026-10-08, 382 non-Dependabot commits.
2. 12 modules, 118 endpoints, 35 JPA entities, 23 migrations.
3. 248 integration + 150 unit/ArchUnit tests, 91.8% line / 73.3% branch, 85 Vitest, 121 Playwright, PIT 99%.
4. Tenant isolation 404, money locks, idempotency, race tests, transactional audit outbox.
5. v0.1.0 unsigned release candidate (29 November 2026), green CI, QA verdict NO-GO for production.
