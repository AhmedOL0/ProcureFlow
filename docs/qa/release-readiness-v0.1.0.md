# Release Readiness Report: ProcureFlow v0.1.0 Release Candidate

| Field | Value |
|---|---|
| **Release candidate** | ProcureFlow v0.1.0 (unsigned release candidate) |
| **Commit / build** | 7c9627e plus QA craft pass and F-6/F-7 remediation changes on branch `chore/qa-craft-pass`, verified 2026-12-17; no production image digest recorded |
| **Environment** | Local candidate verification with Testcontainers and deterministic Playwright stubs; production-shape compose reference only; no staging or production environment provisioned |
| **Date / time** | 2026-12-16 15:24 UTC |
| **QA owner** | ProcureFlow maintainer (solo project owner) |
| **Release owner** | ProcureFlow maintainer (solo project owner) |
| **QA recommendation** | NO-GO |
| **Release owner decision** | NO-GO |
| **Scope / risk matrix / strategy** | [risk-matrix.md](risk-matrix.md) version 1.0, [test-strategy.md](test-strategy.md) version 1.0, [test-cases.md](test-cases.md) version 1.0, all dated 2026-12-16 |
| **Self-critique reference** | [self-critique.md](self-critique.md) version 1.0, verdict CLEAN |

> **Critical-path rule:** all critical-path tests must pass; any failing critical-path test blocks GO. Unavailable or blocked checks are not PASS. QA recommendation is distinct from the named release owner's decision. Evidence is bound to this candidate, environment, command and run time. Missing required evidence or unverified required rollback blocks GO.

## 1. Executive Summary & Recommendation

ProcureFlow v0.1.0 is an unsigned tagged release candidate on Java 25 and Spring Boot 4.1.3 with Angular 21. Local verification on 2026-12-17 passed 123 backend unit and ArchUnit tests, 247 PostgreSQL-backed integration tests, 85 Vitest tests and 121 Playwright runs with zero failures, zero skips and zero retries, and backend JaCoCo sits at 91.85% line and 73.30% branch. A targeted PIT mutation run over the pure money, password, JWT and AI helpers killed 100 of 101 mutants (99%). The automated quality verdict is CLEAN, but production release readiness is not: rollback and restore have never been rehearsed on target hardware, no staging environment exists for critical-path smoke, live Brevo and Groq proof is absent, and the fresh k6 read-mix run has not been executed on this candidate. QA recommends NO-GO and the release owner, the same solo maintainer, records NO-GO for production release; `v0.1.0` remains an unsigned release candidate, not a production release. **Counts amended 2026-12-19:** the local-residual pass grew the suite to 150 backend unit and 248 integration tests (full unit suite re-run green locally; the +1 upgrade IT green locally); the 2026-12-17 figures above remain the full-verify record. Verdict unchanged.

- **QA recommendation rationale:** Required evidence rows for staging smoke, target-hardware rollback and restore, live Brevo and Groq proof, and fresh performance are UNVERIFIED. Under the release rule, unverified required rollback or missing required evidence blocks GO; local automated checks alone cannot override those gaps. Automated suite evidence is strong and passes local gates, so the recommendation is NO-GO only on operational and external proof, not on a failing test or open code defect.
- **Conditions for CONDITIONAL GO:** none because the recommendation is NO-GO; the blockers below must be completed and re-verified before a fresh GO review.
- **Blockers for NO-GO:** RISK-1 target-hardware rollback and restore rehearsal (owner ProcureFlow maintainer; required action: run documented backup restore and image tag rollback drill and record duration and row counts); RISK-2 staging critical-path smoke under 5 minutes (owner ProcureFlow maintainer; action: provision minimal staging stack and run smoke); RISK-3 live Brevo sender and Groq provider proof with cost cap (owner ProcureFlow maintainer; action: validate sender, use secret-store key and record results); RISK-4 fresh k6 read-mix baseline on a live target-like stack (owner ProcureFlow maintainer; action: run load script and record latency and throughput against budget).

## 2. Evidence Table

| Check | Required? | Candidate / Environment | Command / Evidence | Result | Level | Notes / Gap |
|---|---|---|---|---|---|---|
| Static analysis, style and type-check | Yes | Candidate working tree, local JDK 25 and Node 24.14 | `cd backend && ./mvnw -B verify` runs Checkstyle and Spotless; `cd frontend && npm run build`; Prettier check on changed e2e files | PASS | E2 | Checkstyle 0 violations, Spotless clean, build exit 0 and Prettier check exit 0; Angular initial bundle 436.26 kB raw and 115.85 kB transfer |
| Unit tests | Yes | Candidate, local | `cd backend && ./mvnw -B verify` Surefire; `cd frontend && npm test` | PASS | E2 | 150 backend unit and ArchUnit tests plus 85 Vitest tests in 17 files, 0 failed, 0 skipped (150 observed locally 2026-12-19) |
| Integration and API tests | Yes | Candidate, local with Docker Testcontainers PostgreSQL 16, MongoDB 8 and ClamAV 1.4 | `cd backend && ./mvnw -B verify` Failsafe | PASS | E2 | 248 integration tests in 31 classes (247 at the 2026-12-17 full verify, +1 upgrade IT green locally 2026-12-19), 0 failed, 0 skipped; fresh migrations V1 to V23 with `ddl-auto=validate`; total verify 09:32 minutes on 2026-12-17 |
| Contract check | Yes | Candidate working tree; no backend API or frontend runtime source changes since 7c9627e | `contract-ci` workflow definition and committed generated types `frontend/src/lib/api-types.gen.ts`; live type regeneration on port 8081 not executed for this working tree | UNVERIFIED | E2 | No API source changed so diff is expected empty, but it will be confirmed by CI on push |
| Critical E2E and acceptance tests | Yes | Candidate, local Angular server with deterministic API stubs, CI mode 2 workers | `cd frontend && $env:CI='true'; npm run test:e2e` | PASS | E2 | 121 passed in 3.3 minutes: 43 functional tests on chromium and firefox, 22 axe sweeps, 9 mobile overflow checks, 4 reflow and text-spacing runs; retries 0; targeted repeat 9 passed in 44.3 seconds |
| Staging critical-path smoke under 5 minutes | Yes | No staging environment exists | Local critical smoke summary in section 3; no staging deployment or staging smoke report exists | UNVERIFIED | E3 | Blocks GO; local smoke is not a staging smoke |
| Accessibility automated checks | Yes | Candidate, local Playwright chromium and mobile chromium | `frontend/e2e/a11y.spec.ts`, `frontend/e2e/mobile.spec.ts` and `frontend/e2e/reflow.spec.ts` inside the Playwright 121-run suite | PASS | E2 | Zero axe violations across 22 page sweeps, no horizontal overflow on 9 mobile routes, no document overflow or clipped text at a 640 CSS px viewport (200% zoom) or under WCAG text-spacing overrides; manual screen-reader pass UNVERIFIED |
| Performance and latency budgets | Yes | No target-like staging hardware; old local k6 run predates resilience changes | No fresh `k6 run` executed for candidate | UNVERIFIED | E3 | Blocks capacity claims and GO; fresh read-mix baseline required |
| Production dependency audit | Yes | Candidate, local Node 24.14 | `cd frontend && npm audit --omit=dev --audit-level=high` | PASS | E2 | Exit 0, found 0 vulnerabilities |
| Container and filesystem security scan | Yes | Candidate code tree, local Trivy not installed; CI workflow exists | `.github/workflows/security.yml` runs Trivy filesystem and configuration at HIGH and CRITICAL plus SPDX SBOM; not rerun locally | UNVERIFIED | E2 | Awaiting CI confirmation on pushed candidate |
| Migration and database boot validation | Yes | Fresh PostgreSQL 16 container per IT class, local | 248 integration tests include boot with Flyway V1 to V23 and Hibernate `ddl-auto=validate`, plus the populated V22-to-V23 upgrade test | PASS | E2 | Forward boot and tag-schema upgrade validated locally; down migrations are not used and restore is tracked separately |
| Live Brevo SMTP delivery proof | Yes | No validated sender and no SMTP credentials present | Mail log-mode and mock assertions in tests only | UNVERIFIED | E3 | Blocks live email claim and GO |
| Live Groq inference proof | Yes | AI disabled by default and no real API key present | Disabled-mode 503 tests, quota tests and stubbed browser journeys only | UNVERIFIED | E3 | Blocks live AI claim and GO |
| Rollback and backup restore on target hardware | Yes | No staging or production hardware; local tag-switch and GnuPG drills exist in operations history | `docs/operations/release-runbook.md` procedure documented; target-hardware rehearsal absent | UNVERIFIED | E3 | Required rollback status UNVERIFIED; blocks GO |
| Self-critique clean | Yes | `docs/qa/self-critique.md` version 1.0 at candidate | `python qa-craft/scripts/qa_audit.py critique docs/qa/self-critique.md` structural PASS; verdict CLEAN | PASS | E1 | No unresolved anti-patterns; F-6 (full error-envelope assertions) and F-7 (measured CI flake rate, targeted mutation gate) fixed and re-verified |
| Feature switches, monitoring and release notes | Yes | Candidate configuration and docs | `AI_ENABLED` and `MAIL_PROVIDER` switches covered by `ConditionalBeansIT` and integration tests; Prometheus and Alertmanager configs live in infrastructure monitoring; `CHANGELOG.md` updated | PASS | E1 | Environment switches tested; full rollback kill switch is documented and tested only locally |
| Release signing and final tag decision | Yes | Annotated unsigned `v0.1.0` release candidate tag | `VERSION`, tag record and unsigned `docs/operations/release-checklist.md` | UNVERIFIED | E1 | Unsigned candidate; signing key custody and final release decision are project-owner work before any production release |

**Skipped and blocked checks disclosed:** contract confirmation, Trivy and SBOM scans await CI on push; staging smoke and target-hardware rollback are blocked by absent environment and hardware; live Brevo, live Groq and fresh k6 are unrun due missing credentials and live target-like stack. Owners are all ProcureFlow maintainer.
**Evidence binding:** All rows refer to 7c9627e plus QA craft pass working tree at 2026-12-16; historical operations drills and CI runs on the parent are explicitly noted as supporting context, not as current-candidate evidence.

## 3. Critical-Path Smoke Summary

| Journey | Risk Link | Result | Duration / Evidence |
|---|---|---|---|
| Auth, session rotation and expired-session handling | R-3 | PASS | Included in local 3.3-minute Playwright suite and `AuthFlowIT` inside 09:32 backend verify; refresh reuse and rotation assertions passed |
| Request draft, submit, approval and delegation window | R-2 | PASS | Playwright request-to-approval journeys plus `ProcurementIT` and `ApprovalIT` in backend verify; deterministic expired delegation case passed |
| Supplier, budget, order, invoice and payment flows | R-2, R-9 | PASS | Playwright journeys plus `SupplierIT`, `OrderIT`, `InvoiceIT`, `SupplierImportIT`, `InfectedImportIT` and `DocumentExportIT` in backend verify |
| Analytics multi-currency display and chart drill | R-10, R-7 | PASS | Included in 3.5-minute suite; analytics drill repeated across chromium and firefox; 9 targeted repeats passed in 44.3 seconds |
| Accessibility and mobile viewport sweep | R-7 | PASS | 22 axe sweeps, 9 mobile overflow checks and 4 reflow and text-spacing runs inside the 3.3-minute suite |

**Total runtime:** 3m 18s (full local Playwright suite of 121 runs including the critical journeys; target is 5 minutes or less)
**Environment:** Local candidate verification with deterministic API stubs and Testcontainers PostgreSQL; no staging or production environment exists. This is local critical-path evidence, not staging smoke and not production post-deploy smoke.
**Skipped or blocked journeys:** Staging critical-path smoke and live-provider smoke are UNVERIFIED and block GO.

## 4. Test & Quality Summary

- **Passed:** 604 automated tests in the current suite (150 unit and ArchUnit, 248 integration and API, 85 Vitest, 121 Playwright runs; 576 at the 2026-12-17 full verify) plus targeted Playwright repeats from the determinism pass
- **Failed:** 0
- **Skipped:** 0 skipped or disabled tests in backend and frontend suites
- **Blocked:** 2 operational checks blocked by missing environment: staging critical-path smoke and target-hardware rollback and restore rehearsal
- **Unrun:** 4 checks not executed: live Brevo SMTP proof, live Groq inference proof, fresh k6 read-mix run, and contract plus Trivy confirmation on CI push
- **Coverage trend:** Backend JaCoCo on this candidate is 91.85% line (5658 of 6160) and 73.30% branch (1307 of 1783), up from 90.63% line and 70.72% branch after the workflow, contact and error-handler unit tests, and above enforced floors 70% line and 40% branch; frontend coverage is not measured because no coverage tool is configured, so no frontend percentage is claimed
- **Flaky test rate:** 0.0% observed in local runs (121-run Playwright suite passed in CI mode with retries 0), 0 skipped tests; the 30-day CI flake rate is measured at 0.0% from GitHub Actions history (2026-11-16 to 2026-12-16, 0 of 546 workflow/commit groups failed then passed on the same commit; all 57 failures were explained true positives)
- **Automation/CI status:** Local backend verify BUILD SUCCESS in 09:32 with 0 failures, Checkstyle 0 violations, Spotless clean and coverage checks met; frontend build, 85 Vitest and 121 Playwright passed; targeted PIT mutation run at 99% killed; GitHub Actions workflows will execute on push of the remediation branch
- **Open known quality gaps:** Issues below and unverified rows in section 2; no open code defect was observed in the executed automated suites

## 5. Known Issues & Residual Risk

| ID | Severity | Impact | Workaround | Owner | Decision |
|---|---|---|---|---|---|
| RISK-1 | P0 | Rollback and restore are unverified on target hardware; a failed production deploy could cause extended outage or data loss | Local tag-switch and GnuPG backup drills exist in operations history; forward-fix preferred after append-only migrations | ProcureFlow maintainer | Deferred to pre-GO gate; blocks production release |
| RISK-2 | P1 | No staging environment, so staging critical-path smoke under 5 minutes cannot be executed | Local Playwright and Testcontainers suites provide regression evidence only | ProcureFlow maintainer | Deferred to pre-GO gate; blocks production release |
| RISK-3 | P1 | Live Brevo SMTP delivery and Groq inference are unproven | Mail defaults to log mode and AI defaults to disabled with 503 responses | ProcureFlow maintainer | Deferred to pre-GO gate; blocks live provider claims and release |
| RISK-4 | P1 | Fresh k6 read-mix performance on the current candidate is missing | Do not publish throughput or latency capacity claims; old local run is not reused as proof | ProcureFlow maintainer | Deferred to pre-GO gate; blocks capacity claims and release |
| ISSUE-5 | P2 | Manual screen-reader accessibility pass is unexecuted | Automated axe sweeps, keyboard smoke, mobile overflow, 200% zoom reflow, text-spacing overrides and contrast checks pass | ProcureFlow maintainer | Deferred with expiry 2027-03-31 |
| ISSUE-6 | P2 | CI flake history was unmeasured and mutation testing was not configured | Measured 30-day CI flake rate 0.0% from GitHub Actions history; targeted PIT mutation profile over money, password, JWT and AI helpers kills 100 of 101 mutants (99%, one equivalent survivor) | ProcureFlow maintainer | Resolved 2026-12-17; re-measure quarterly and rerun PIT per release |
| ISSUE-7 | P3 | First-use empty-table filters and dashboard freshness timestamp remain deferred UX items from the prior pass | No functional workaround needed for procurement flows | ProcureFlow maintainer | Deferred with expiry 2027-03-31 |

- **Open P0/P1/blocking issues:** RISK-1, RISK-2, RISK-3 and RISK-4 are open and block production release.
- **Residual risk by risk zone:** Critical R-6 release and operations evidence gap remains open at score 16 and drives NO-GO. High R-1, R-2 and R-3 are mitigated by passing integration and race tests but retain edge residual risk because no production monitoring, WAF or independent security review exists. Medium risks R-4, R-5, R-7, R-8, R-9 and R-10 are covered by tests with live provider, manual accessibility, CI flake history and performance limits recorded. Low residual risk is limited to deferred UX polish.
- **Accepted residual risk owner and date:** ProcureFlow maintainer (solo project owner), 2026-12-16, accepts ISSUE-5, ISSUE-6 and ISSUE-7 as non-critical residual risk for the unsigned release candidate only; critical R-6 and the P1 evidence gaps RISK-1 through RISK-4 are not accepted for production release and keep the decision NO-GO.

## 6. Rollback Verification

- **Rollback status:** UNVERIFIED
- **Rollback owner:** ProcureFlow maintainer (solo project owner) as release and on-call owner, authorized to trigger rollback.
- **Procedure / evidence:** `docs/operations/release-runbook.md` defines the image tag switch, backup and restore commands; local tag-switch and GnuPG backup roundtrip and tamper drills passed in an earlier operations pass, but no full-stack rehearsal on target hardware exists for this candidate. Rehearsal evidence on target hardware is absent, so treated as UNVERIFIED.
- **Prior stable artifact:** No production artifact has ever been deployed, so no prior production image digest exists; the unsigned v0.1.0 candidate images and compose digest pins are the only reference artifacts.
- **Data / migration plan:** Flyway migrations V1 to V23 are append-only and forward boot is validated with `ddl-auto=validate`; forward-fix is preferred over down migrations. Local GnuPG backup roundtrip passed previously, but full backup and point-in-time restore on target hardware is untested, so point of no return and expected data loss are UNKNOWN.
- **Kill switch / feature flag tested:** Partial: `AI_ENABLED` disabled mode and `MAIL_PROVIDER` log mode are covered by `ConditionalBeansIT` and integration tests; no runtime feature flag service exists, and the image tag rollback kill switch is documented but not exercised end to end on target hardware.
- **Baseline-relative rollback thresholds (defined before deploy):** error rate above 2 times baseline for 5 minutes; p95 latency above 3 times baseline for 5 minutes; 3 consecutive health check failures; audit outbox failed counter above 0 for 5 minutes; error budget above 50% burned in 1 hour; manual on-call judgment.
- **Manual rollback triggers:** repeated critical user reports, data corruption, security exploit or high CVE, unmonitored critical metric, on-call judgment.
- **Rollback duration / user impact / communication:** target execution under 5 minutes; maintainer release note and direct notification channel; no public status page exists yet.
- **Post-rollback verification:** health endpoint status UP, synthetic read-only smoke, error rate and latency back to baseline and verified row counts; procedure documented, post-rollback evidence never produced on target hardware.

## 7. Staged Rollout & Post-Deploy Smoke Plan

| Stage | Traffic % / Cohort | Min Duration | Promotion Criteria (vs baseline) | Guardrail Metrics (error/latency/business/infra) | Rollback / Pause Trigger | Owner |
|---|---|---|---|---|---|---|
| Canary | 1% and internal tenant | 30 min | error rate at or below 1.2 times baseline; p95 within budget; no new error types; health OK; post-deploy smoke pass | 5xx rate, exception count, p50 and p95 latency, timeouts, CPU and memory, outbox failed counter | error rate above 2 times baseline for 5 min; p95 above 3 times baseline for 5 min; 3 health failures | ProcureFlow maintainer |
| Early | 10% | 2 h | error and latency stable; no business metric drop; clean support channel | same plus business completion rate and audit outbox age | same plus business degradation or support spike | ProcureFlow maintainer |
| Partial | 25% to 50% | 4 h | stable at scale; headroom and error budget acceptable | same plus capacity, queue, saturation and database connections | same plus error budget above 50% burn in 1 h or on-call judgment | ProcureFlow maintainer |
| Full | 100% | 24 h | no new high severity issue; metrics within baseline; post-deploy smoke pass | all metrics plus customer and business health and backup restore readiness | rollback or forward-fix if trigger; post-incident review | ProcureFlow maintainer |

- **Feature flag plan (if used):** No runtime feature flag service exists; environment switches `AI_ENABLED` and `MAIL_PROVIDER` are deployment settings with AI disabled by default. Rollback uses an image tag switch, not a runtime flag; there are no stale flags to clean up.
- **Post-deploy smoke plan:** run immediately after any future approved deploy, at or under 5 minutes, safe synthetic health, login, read-only list and audit checks only with no destructive operations, owned by ProcureFlow maintainer; failure triggers alert and rollback evaluation. This plan is not yet executed because nothing is deployed.
- **Observation windows:** immediate 0 to 15 minutes, short-term 15 minutes to 2 hours, and medium-term 2 to 24 hours, watching 5xx rate, latency, audit outbox age, backup status and support channel; no production telemetry exists today.
- **Staging versus production differences:** no staging environment exists; local checks use deterministic API stubs, ephemeral Testcontainers and dev-server builds without TLS edge, target hardware scale, live Brevo or Groq, or real backup storage. Post-deploy smoke and phased rollout remain mandatory after staging exists. This plan is not authorized for execution while the recommendation is NO-GO.

## 8. Approvals & Decision Record

| Field | Value |
|---|---|
| **QA recommendation** | NO-GO |
| **QA owner signature / date** | ProcureFlow maintainer (solo project owner), 2026-12-16 |
| **Release owner decision** | NO-GO |
| **Release owner name / date-time** | ProcureFlow maintainer (solo project owner), 2026-12-16 15:24 UTC |
| **Candidate / version approved** | None approved for production; unsigned v0.1.0 release candidate at 7c9627e plus QA craft pass changes remains NO-GO |
| **Conditions / accepted residual risks** | Conditions: none for release because decision is NO-GO. Accepted residual risks for the unsigned candidate only: ISSUE-5, ISSUE-6 and ISSUE-7 with owner ProcureFlow maintainer and expiry dates above. Blockers RISK-1 to RISK-4 require target-hardware rollback rehearsal, staging smoke, live provider proof and fresh k6 run before a fresh GO review. |
| **Next review / post-release retro** | Re-review after rollback, staging, provider and performance evidence is complete; target 2027-01-31; owner ProcureFlow maintainer |
