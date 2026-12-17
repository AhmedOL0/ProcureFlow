# QA-craft audit and remediation pass (2026-12-16)

- Scope: ProcureFlow v0.1.0 release candidate across backend API, Angular
  SPA, PostgreSQL migrations V1 to V23, audit outbox, AI port and quota,
  documents, accessibility, CI gates and release operations.
- Method: local `qa-craft` skill workflow, phases 0 to 6, mandatory gates
  G0 to G6, refusal protocol and honest `UNVERIFIED` labels.
- Baseline: `main` at `7c9627e`; work performed on branch
  `chore/qa-craft-pass`.
- Owner: ProcureFlow maintainer (solo project owner).

## Gate verdicts

| Gate | Phase | Verdict | Evidence |
|---|---|---|---|
| G0 | Context | PASS | `docs/qa/qa-project-context.md` created with product journeys, stack, test stack, environments, quality goals, risks, ownership and unknowns |
| G1 | Risk | PASS | `docs/qa/risk-matrix.md` validated by `qa_audit.py risk`; R-1 to R-10 scored, failure-mode blocks for R-6, R-1, R-2 and R-3, allocation and assumptions recorded |
| G2 | Strategy | PASS | `docs/qa/test-strategy.md` validated by `qa_audit.py strategy`; levels, pyramid remediation, CI gates, KPIs, tool rationale and assumptions recorded |
| G3 | Cases | PASS | `docs/qa/test-cases.md` validated by `qa_audit.py cases`; 11 requirements, 3 rules, 4 invariants, 12 test-map rows, 13 structured cases, historical-bug completion and Stage 4 review with 13 KEEP decisions |
| G4 | Automation and data | PASS | `docs/qa/automation-plan.md` and `docs/qa/test-data-plan.md` created; determinism fixes applied and re-verified |
| G5 | Execution and self-critique | PASS | `docs/qa/self-critique.md` validated by `qa_audit.py critique`; verdict CLEAN; local backend and frontend gates pass with zero failures, zero skips and zero retries |
| G6 | Release readiness | NO-GO | `docs/qa/release-readiness-v0.1.0.md` validated by `qa_audit.py release`; QA recommendation NO-GO and release owner decision NO-GO because rollback, staging smoke, live provider proof and fresh performance evidence are UNVERIFIED |

## Phase summary

- Phase 0 established project context and separated repository evidence from
  external actions and unknowns.
- Phase 1 produced the risk matrix with ten scored risks and failure-mode
  analysis for the Critical and High zones. R-6 release and operations
  evidence carries score 16 and drives the release verdict.
- Phase 2 produced a risk-based test strategy with accurate suite inventory,
  KPI table, tool rationale and unknown markers for CI flake history and
  defect escape rate.
- Phase 3 decomposed requirements and produced thirteen structured cases
  covering normal, boundary, error, permission, state change, concurrency
  and NFR behavior, plus historical-bug completion and a Stage 4 review gate.
- Phase 4 planned automation and synthetic test data, then remediated the
  remaining nondeterministic tests and permissive Playwright config.
- Phase 5 executed the full local gates, reviewed the suite against eight
  anti-pattern checks and recorded quantitative checks.
- Phase 6 assembled the release readiness report. Automated evidence is
  strong, but required operational and external evidence is missing, so the
  report records NO-GO rather than an unsupported GO or CONDITIONAL GO.

## Findings and fixes

| ID | Severity | Finding | Fix | Re-verification |
|---|---|---|---|---|
| F-1 | High | `ApprovalIT.expiredDelegationCannotDecide` used `Thread.sleep(1500)` after a one-second delegation, introducing wall-clock flakiness | Create a 3600-second delegation and backdate `starts_at` and `ends_at` into the past with one `JdbcTemplate` update asserted to change one row | Backend verify passed, BUILD SUCCESS in 11:00 |
| F-2 | High | `playwright.config.ts` allowed 2 CI retries and retained traces only on first retry, which could hide flakes and lose failing evidence | Set `retries: 0` for all environments and `trace: 'retain-on-failure'`; updated comments and docs | Full 117-run suite in CI mode passed in 3.5 minutes with zero retries; targeted repeat passed 9 of 9 |
| F-3 | High | Analytics chart drill used two `waitForTimeout(1000)` calls and the supplier import dialog axe test used `waitForTimeout(500)` | Emulate reduced motion before navigating to analytics; await Web Animations `finished` promises on the dialog overlay in the accessibility test | Full suite and targeted repeat passed |
| F-4 | Medium | `docs/testing/strategy.md` claimed MockMvc or RestAssured and Testing Library component tests that do not exist, and carried stale counts | Rewrote `docs/testing/strategy.md` with actual tools, suite counts, determinism rules and limits; revised `docs/decisions/ADR-007-testing-strategy.md` | Reviewed against repository structure and package files |
| F-5 | Medium | No structured QA artifacts existed for the release candidate | Created the full `docs/qa/` set and the pass report; updated `docs/README.md`, `CHANGELOG.md` and progress tracker | `qa_audit.py` PASS for risk, strategy, cases, critique and release |
| F-6 | Low | Older permission-matrix negative tests asserted status and absence of side effects without parsing the full error envelope; `RestExceptionHandlerTest` covered 1 of its mappings; WorkflowService and ContactService had weak branch coverage | Added shared `assertErrorEnvelope` (exact code, non-blank message and traceId, no exception text) and converted `AuthorizationMatrixIT` and `TenantIsolationIT` to it, which also exposed and pinned the resource-specific `USER_NOT_FOUND` and `DEPARTMENT_NOT_FOUND` codes; expanded `RestExceptionHandlerTest` to 10 tests (every handler, every constraint mapping, 500-path non-leakage); added `WorkflowServiceTest` (10 tests) and `ContactServiceTest` (8 tests) | Targeted IT run green; full backend verify green with the new unit counts (see Verification evidence) |
| F-7 | Low | CI 30-day flake rate unmeasured; mutation testing not configured; 200% zoom and text-spacing accessibility checks were manual-only | Measured the window from GitHub Actions history (2026-11-16 to 2026-12-16): 613 runs, 0 of 546 workflow/commit groups failed then passed on the same commit (0.0% flake); all 49 failure groups are explained true positives (48 blocked Dependabot upgrades, 1 scheduled security run later fixed). Added a targeted PIT `mutation` Maven profile over money, password, JWT and AI helpers: 82% killed initially, boundary tests raised it to 99% (100 of 101; the survivor is an equivalent `MoneyParse` mutant). Added `frontend/e2e/reflow.spec.ts` (200% zoom reflow at 640 CSS px plus WCAG 1.4.12 text-spacing overrides, 4 runs) | PIT BUILD SUCCESS with reports in `backend/target/pit-reports`; reflow spec 4 passed locally; the full frontend suite rerun is recorded below |

## Verification evidence (refreshed 2026-12-17 after the F-6/F-7 attack)

- Backend `./mvnw -B verify` with Java 25: BUILD SUCCESS in 09:32;
  Checkstyle 0 violations; Spotless clean; 123 unit and ArchUnit tests and
  247 integration tests in 30 classes, 0 failures, 0 errors,
  0 skipped; JaCoCo 91.85% line (5658 of 6160) and 73.30% branch (1307 of
  1783), above enforced floors 0.70 line and 0.40 branch.
- Targeted PIT mutation run (`-Pmutation` profile over MoneyParse,
  MoneyText, CellText, Filenames, PasswordPolicy, JwtServiceImpl and
  AiValidator): BUILD SUCCESS, 101 mutants generated, 100 killed (99%),
  0 no-coverage; the single survivor is an equivalent `MoneyParse`
  mutant (`lastComma > lastDot` boundary whose equality case cannot
  occur).
- 30-day CI flake measurement from GitHub Actions history
  (2026-11-16 to 2026-12-16): 613 runs (520 success, 57 failure,
  36 cancelled); 0 of 546 workflow/commit groups failed then passed on
  the same commit (0.0% flake). All 49 failure groups are explained
  true positives (48 blocked Dependabot upgrades and one scheduled
  security run later fixed).
- Frontend production build: exit 0; initial total 436.26 kB raw and
  115.85 kB transfer.
- Vitest: 17 files, 85 tests passed.
- Playwright in CI mode with two workers and zero retries: 121 passed in
  3.3 minutes (86 functional, 22 axe, 9 mobile, 4 reflow and
  text-spacing). Targeted repeat of the two remediated browser tests with
  `--repeat-each=3`: 9 passed in 44.3 seconds; reflow spec alone:
  4 passed in 17.3 seconds.
- Prettier check on changed e2e files and config: exit 0.
- `npm audit --omit=dev --audit-level=high`: exit 0, 0 vulnerabilities.
- Repository scan of test sources found no `Thread.sleep`, `waitForTimeout`,
  `@Disabled`, `assumeTrue`, `skip`, `only` or unfinished markers in scope;
  test addresses use reserved `.test` domains.
- Validators: `qa_audit.py risk`, `strategy`, `cases`, `critique` and
  `release` all returned PASS.

## Unverified items and limits

- Contract generation diff, Trivy filesystem and configuration scans and SPDX
  SBOM await the CI run on the pushed branch.
- Staging critical-path smoke under five minutes is UNVERIFIED because no
  staging environment exists.
- Rollback and backup restore on target hardware are UNVERIFIED; only
  earlier local tag-switch and GnuPG roundtrip drills exist.
- Live Brevo SMTP delivery and live Groq inference are UNVERIFIED; no real
  provider credentials or validated sender exist in the repository.
- Fresh k6 read-mix performance on the candidate is UNVERIFIED; no capacity
  claim is made.
- Manual screen-reader accessibility pass is UNVERIFIED (human assistive
  technology required). Automated 200% zoom reflow and text-spacing checks
  now exist in `frontend/e2e/reflow.spec.ts`.
- Defect escape rate is UNKNOWN because no production usage exists. The
  30-day CI flake rate is measured at 0.0% and the targeted mutation score
  is 99% (see F-7).
- Release signing, final tag decision and the five-minute demo video remain
  project-owner external tasks.
- Local automated runs are not production monitoring and do not prove
  operational readiness.

## Release recommendation

QA recommendation: NO-GO. Release owner decision: NO-GO for production
release, recorded in `docs/qa/release-readiness-v0.1.0.md`. `v0.1.0`
remains an unsigned release candidate. Automated quality is CLEAN; the
blockers are the unverified operational and external evidence rows RISK-1
to RISK-4.
