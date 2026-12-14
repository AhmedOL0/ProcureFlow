# Skill pass: design-craft and engineering-craft

- **Date:** 2026-12-14
- **Mode:** bounded audit and remediation (engineering-craft M3, design-craft
  redesign/audit mode)
- **Scope:** all shipped surfaces, shared primitives, auth, tables, dialogs,
  dashboard, analytics, dossiers, settings, admin, docs and release context
- **Approval:** the project owner asked for a full pass on all aspects using
  the local `design-craft` and `engineering-craft` skills

## 1. Discovery brief (confirmed from the repo and the request)

| Field | Value |
|---|---|
| D1 Artifact and scope | Existing multi-tenant procure-to-pay SaaS: one Spring Boot API, one Angular SPA, PostgreSQL, MongoDB for derived AI history |
| D2 Primary task and success | A buying team can raise, approve, order, receive, match and audit purchases quickly; every screen supports that flow and survives empty, loading, error and dense states |
| D3 User and context | Requesters, approvers, procurement officers, finance, auditors and tenant admins in a data-dense back office |
| D4 Constraints | Stability-first Java 25 LTS and Spring Boot 4.1.3; Angular 21; tenant isolation; server-side money; no raw colors in components; accessible and responsive |
| D5 Aesthetic intent and anti-goals | One emerald accent, flat 16px surfaces, float-only shadows, strong hierarchy; no SaaS card walls, no decorative gradients, no generic equal KPI rows |
| D6 Modes and governance | Release candidate, unsigned; external Brevo/Groq proof, restore drill, k6 run and demo video remain project-owner work |

No blocking discovery question remained; the repository and prior context
answered D1-D6.

## 2. Bounded change contract (M3)

- **Problem:** the shipped UI had low-contrast light chart steps, 12px
  essential labels, over-wide page descriptions, sub-44px custom targets and
  no dirty/saved state in settings. The engineering process also lacked the
  Foundation Layer and a current audit record.
- **Scope:** frontend tokens, chart palette, page header measure, custom
  targets, settings dirty state, E2E assertions, docs and process artifacts.
- **Non-goals:** no backend behavior change, no API change, no new feature,
  no release signing, no external credential work.
- **Acceptance:** chart steps clear 3:1; essential labels 13px; descriptions
  inside 90 characters; custom targets 44-48px; settings Save disabled while
  pristine; 85 Vitest and 117 Playwright remain green; backend verify green;
  orientation validator passes.
- **Approval:** the project owner requested the full pass; this report records
  the implemented contract and the remaining unverified limits.

## 2a. Engineering system review

| Area | Check | Evidence | Status |
|---|---|---|---|
| Architecture | Module boundaries enforced by ArchUnit; no cross-module entity loading | `ArchitectureRulesTest` in backend verify | Pass |
| Security | JWT-only chain, tenant-scoped 404s, placeholder secret rejected, Trivy/npm audit in CI | static review; CI security job | Pass |
| Data | Flyway V1-V23, `ddl-auto=validate`, transactional outbox | backend boot + integration tests | Pass |
| Reliability | Idempotency replay, row locks on money mutations, refresh reuse detection, audit retry | integration tests | Pass |
| Testing | 247 integration + 90 unit/ArchUnit; 85 Vitest; 117 Playwright | commands below | Pass |
| Ops | Compose, Terraform validate, Prometheus/Alertmanager configs, image builds | main CI | Pass |
| External proof | Brevo and Groq live calls, restore/rollback drill, fresh k6 run, demo video | no credentials/hardware in this session | Unverified |

No TODO/FIXME marker, explicit `any`, hardcoded secret or feature-code
console logging was found. The only `console.error` is the bootstrap
failure sink in `frontend/src/main.ts`. The one `Thread.sleep` is the
documented 1-second provider retry backoff. The JWT service rejects
documented placeholder secrets at boot.


## 2b. Findings and remediation

| ID | Domain | Finding | Evidence | Severity | Status |
|---|---|---|---|---|---|
| F-01 | Color | Light chart steps fell below the 3:1 non-text floor: `#6ee7b7` 1.52:1, `#34d399` 1.92:1, `#10b981` 2.54:1 | design-craft contrast helper against `#ffffff` | 3 | Fixed: light charts now alternate emerald and slate steps, minimum 3.77:1; dark steps minimum 3.55:1 |
| F-02 | Typography | Essential KPI labels, table headers and badges were 12px, below the 13px essential-UI floor | computed DOM sizes; design-craft T-03 | 2 | Fixed: label tokens are 13px; only rail section metadata keeps a 12px `--pf-label-xs` token |
| F-03 | Typography | Page descriptions used a 48rem measure, roughly 100 characters per line | design-craft T-04; page-header CSS | 2 | Fixed: `--pf-measure` 36rem (576px), `--pf-measure-prose` 70ch and `p.pf-muted` capped |
| F-04 | Accessibility | Custom rail rows were 42px, the tenant switcher was 40px and the audit action was text-only | DOM measurements; design-craft A-01/A-03 | 2 | Fixed: rail and tenant 48px, audit action 44px; Material icon buttons expose 48px touch targets |
| F-05 | Interaction | Settings allowed a no-op Save on a pristine form and gave no dirty feedback | Playwright RED: Save profile expected disabled, received enabled | 2 | Fixed: dirty signals, disabled Save, `Unsaved changes` status, reset after save; focused test RED then GREEN |
| F-06 | Tokens | Focus width/offset, measures, tracking and motion were literal values; 2px optical gaps were ad hoc | design-craft G7 / token scan | 2 | Fixed for colors, radii, shadows, focus, measures, tracking, motion and 2px gaps; component geometry literals are documented exemptions |
| F-07 | Tooling | `audit.py css` on the full built stylesheet reports Material-generated tokens as raw literals | audit run: 197 hard failures, all in the Material theme output | 1 | Documented limit; a component-only raw-color scan is clean (`rg` finds no hex/rgb in `frontend/src/app`) |
| F-08 | Empty state | First-use list pages still render filters above an empty table | design-craft empty-state module; list templates | 2 | Open follow-up: hide dead filters on first-use empty without hiding the reset path for no-results |
| F-09 | Dashboard | The dashboard has scope labels (all time, month) but no freshness timestamp | design-craft dashboard module | 1 | Open follow-up: add a load-time freshness line when the API exposes a stable timestamp |
| F-10 | Accessibility | Manual screen-reader, 200% zoom and text-spacing passes were not executed | design-craft G6 evidence rule | 2 | Unverified: automated axe, mobile reflow and keyboard smoke pass; manual checks remain |
| E-01 | Process | The engineering-craft Foundation Layer was missing | new `docs/engineering/project-orientation.md` | 2 | Fixed; `checkpoint_audit.py orientation` passes |
| E-02 | Code hygiene | No TODO/FIXME, explicit `any` or hardcoded secret found; the only console call is the bootstrap error sink; placeholder JWT secret is rejected at boot | static scan; `JwtServiceImpl` guard | 0 | Verified |
| E-03 | Verification | Backend and frontend gates needed a fresh run after the changes | commands below | 2 | Pass: backend BUILD SUCCESS with 247 integration + 90 unit/ArchUnit; 85 Vitest and 117 Playwright |
| E-04 | Docs | Bundle size and screenshots were one pass behind | README and `docs/screens/` | 1 | Updated after the final build and capture |
| E-05 | Decisions | The Java 25 / Spring Boot 4.1 migration had an ADR-002 update note but no full decision record | ADR-002 update line; skill D rules | 1 | Fixed: ADR-015 records drivers, alternatives, consequences and revisit trigger; validator passes |

## 3. Verification evidence

### Backend

- `cd backend && ./mvnw -B verify` with Java 25 (`JAVA_HOME` set).
- Result: BUILD SUCCESS in 12:24, 247 integration tests + 90 unit/ArchUnit
  tests, 0 failures/errors, exit code 0. Checkstyle, Spotless and JaCoCo run
  in the same lifecycle.
- Static scan: no TODO/FIXME, no explicit `any`, no hardcoded secret; the only
  console call is the bootstrap error sink; the one `Thread.sleep` is the
  provider retry backoff.

### Frontend

- `npm run build`: clean, 436.26 kB initial raw, 115.85 kB transfer.
- `npm test`: 17 files, 85 tests passed.
- `npm run test:e2e`: 117 passed across Chromium, Firefox and mobile.
- Settings focused test: RED (Save enabled) then GREEN (Save disabled until
  dirty, hint visible, reset after save).
- Prettier: clean on all changed frontend files.
- axe: light, dark, EN and FR page sweeps pass.

### Design checks

| Check | Evidence |
|---|---|
| Text contrast | Slate on white 7.58:1; emerald link 5.48:1; heading 9.72:1; danger 7.60:1; warning 6.84:1; success 7.29:1; dark slate 7.63:1; dark link 8.80:1; dark heading 14.50:1 |
| Chart non-text contrast | Light chart steps 3.77-10.35:1; spend series 4.76/3.77/5.48:1; dark steps 3.55-13.19:1 |
| Target sizes | Rail row 48px; tenant switcher 48px; toolbar icon button touch target 48x48; audit action 44px |
| Typography | KPI label 13px, table header 13px, badge 13px, rail metadata 12px |
| Measure | Page description 576px max; long prose 70ch; empty/error copy 28rem |
| Keyboard smoke | First Tab reaches the skip link with a 2px focus ring; Account menu opens with Enter, closes with Escape and returns focus to the Account button |
| Web server | 1440 and 390 widths: no page-level horizontal overflow |

### Token and process checks

- Local skill test suites: engineering-craft 51 tests and design-craft 13
  tests pass with `python -m unittest discover`.
- Component raw-color scan: `rg` finds no hex/rgb in `frontend/src/app`.
- `design-craft/scripts/audit.py` contrast helper used for the ratios above.
- `engineering-craft/scripts/checkpoint_audit.py orientation` passes.
- `design-craft/audit.py css` full-stylesheet scan is not usable as a gate
  here: it scans the Material theme output and reports its generated
  variables as raw literals. The component-level scan and the token source
  review are the evidence used instead.

## 4. Gate verdicts

### Design-craft

| Gate | Verdict | Evidence / limit |
|---|---|---|
| G1 Discovery | Pass | D1-D6 confirmed above |
| G2 Hierarchy | Pass | Hero metric, supporting cards, asymmetric lead column, one primary action per decision area; screenshots and DOM checks |
| G3 States | Pass for touched surfaces | Material components provide default/hover/pressed/focus/disabled; custom rail, tenant, audit action and settings dirty states added; exhaustive manual state walkthrough not run |
| G4 Feedback | Pass | Loading, busy, error and success states; timing not latency-tested |
| G5 Task-specificity | Pass | Procurement-specific vocabulary, budget reservation, approval lanes, audit trail; no generic equal KPI wall |
| G6 Accessibility | Conditional | Contrast, targets, axe, mobile reflow and keyboard smoke pass; manual screen-reader, 200% zoom and text-spacing checks are unverified |
| G7 Tokens | Conditional | Colors, radii, shadows, focus, measures, tracking and motion are tokenized; component geometry literals are documented exemptions; full-stylesheet scanner has Material false positives |

### Engineering-craft

| Check | Verdict | Evidence |
|---|---|---|
| Orientation / Foundation Layer | Pass | `docs/engineering/project-orientation.md`; validator exit 0 |
| Design-before-code | Pass | User-approved bounded pass; findings and fixes recorded here |
| RED before behavior change | Pass | Settings focused test failed before the dirty implementation |
| Focused and full tests | Pass | 85 Vitest, 117 Playwright; backend BUILD SUCCESS with 247 integration + 90 unit/ArchUnit |
| Conformance and scope | Pass | Changes stay within frontend design tokens, settings UX, tests and docs; no backend behavior change |
| Honest evidence | Pass | Manual accessibility and live external checks are labeled unverified |

## 5. Residual risks and follow-ups

1. **F-08 first-use empty tables.** Hide the dead filter console on a truly
   empty first-use list while keeping a clear reset path when filters return
   no results. This needs a per-list `hasActiveFilters` check.
2. **F-09 dashboard freshness.** Add a load-time "as of" line when the API
   can provide a stable timestamp.
3. **F-10 manual accessibility.** Run a manual screen-reader pass, 200% zoom,
   200% text spacing and a full keyboard walkthrough on the target browsers.
4. **External proof.** Live Brevo and Groq credentials, the restore/rollback
   drill, a fresh k6 read-mix and the five-minute demo video remain
   project-owner work, not repository claims.
5. **Release status.** `v0.1.0` remains an unsigned release candidate; this
   pass does not sign, retag or publish it.

## 6. Files touched by this pass

- `frontend/src/styles.scss`: label/measure/tracking/focus/chart tokens,
  chart palette, skip link, focus ring, table and badge spacing.
- `frontend/src/app/features/settings/*`: dirty state, disabled save, hint,
  i18n keys.
- `frontend/src/app/shared/components/page-header/*`: measure, action
  alignment, active states.
- `frontend/src/app/shared/components/empty-state/*`,
  `error-state/*`: measure token.
- `frontend/src/app/layout/shell/*`: rail/tenant targets, active state,
  motion token.
- `frontend/src/app/features/admin/audit-trail/*`: action target and active
  state.
- `frontend/src/app/features/dashboard/*`: audit note measure, avatar/type
  token.
- `frontend/src/app/features/analytics/*`,
  `procurement/request-detail/*`, `suppliers/*`, `copilot/*`,
  `budgets/dialogs/*`: tracking, measure and optical gap tokens.
- `frontend/e2e/journeys.spec.ts`: settings dirty-state assertions.
- `docs/engineering/project-orientation.md`: new Foundation Layer.
- `docs/decisions/ADR-015-java-25-spring-boot-4.md`: full decision record
  for the Java 25 / Spring Boot 4.1 migration; ADR-002 links to it.
- `README.md`, `CHANGELOG.md`, `context/architecture.md`,
  `context/progress-tracker.md`, `context/ui-context.md`: status, counts,
  ADR range and rules.
