# Changelog

All notable changes to ProcureFlow are recorded here. The project is a
portfolio release candidate, not a hosted service.

## [Unreleased]

### Added

- Transactional audit outbox with immediate after-commit delivery, retry
  backoff, failure counters and backlog alerts.
- SMTP notification transport behind `MAIL_PROVIDER`; the log sink remains
  the default.
- Demo seed coverage for every screen: 6 users, 5 suppliers, 7 budgets,
  2 approval lanes, 13 requests, 5 orders in every state, 3 invoices in
  every state, 2 invites, a delegation, notifications and AI extraction
  history.
- `DemoSeederIT` boots the dev profile and asserts the seeded counts, so a
  broken demo seed fails CI.
- Documentation map at `docs/README.md`, plus
  `frontend/scripts/capture-docs.mjs` for reproducible README screenshots.
- QA artifacts under `docs/qa/`: project context, risk matrix, test
  strategy, test cases, automation plan, test data plan, self-critique
  and the v0.1.0 release readiness report.
- Targeted PIT mutation profile (`mutation` Maven profile) over the pure
  money, password, JWT and AI-validation helpers: 99% of 101 mutants
  killed after boundary tests were added for every survivor.
- Automated 200% zoom reflow and WCAG text-spacing Playwright checks
  (`frontend/e2e/reflow.spec.ts`) across login and nine authenticated
  page families.
- Backend test depth: 22 branch-focused `InvoiceService` unit tests,
  jqwik property tests for money parsing, and `FlywayUpgradeIT` proving a
  populated v0.1.0-schema (V22) database upgrades to the current head
  (V23). Suite then stood at 150 unit/ArchUnit and 248 integration tests
  (187/250 after the 2026-12-27 local-polish pass).

### Changed

- QA-craft pass: removed the last wall-clock sleep and fixed Playwright
  timeouts in favor of a JDBC delegation backdate, reduced-motion chart
  drills and Web Animations completion waits; Playwright now retries 0
  and retains traces on failure; corrected the testing strategy inventory
  and recorded an honest NO-GO release recommendation pending rollback,
  live provider and fresh performance evidence
  (`docs/audit/qa-craft-pass-2026-12-16.md`). Follow-up attack on the
  remaining low findings: permission-matrix and tenant-isolation
  negatives now assert the full error envelope, the exception handler
  and the workflow and contact services gained branch-focused unit
  tests, the 30-day CI flake rate was measured at 0.0% from GitHub
  Actions history, and a targeted PIT mutation gate was added.
- Skill-guided maturity pass: chart steps now clear 3:1 in both themes,
  essential UI labels are 13px, page descriptions use a 36rem measure,
  custom targets meet 44-48px, settings show dirty/saved state and disable
  no-op saves, and focus/measure/tracking/motion tokens replace optical
  literals. Added the engineering orientation, ADR-015 for the Java 25 /
  Spring Boot 4.1 migration, and the skill-pass audit report.
- Analytics maturity: single-currency spend leads with a hero row (Ordered
  primary, Requested/Invoiced/Paid supporting), mixed currencies use a
  per-currency summary table, period/export/recent controls share one bar,
  card filters sit inline, and AI usage by feature renders real meters.
- Mature visual pass: sentence-case labels, restrained accent surfaces,
  two-column detail dossiers for requests, suppliers and settings, a plain
  copilot mode bar, separated history rows, create-form and paginator rules,
  and amber warning semantics for mixed currencies and unverified email.
- UI hierarchy and palette pass: one emerald accent (teal, copper and
  decorative info hues removed), KPI cards lead with a full-width number
  tile instead of decorative icon tiles, 16px card surfaces with flat
  borders, shadows reserved for floating layers, tight 12/16/24px page
  margins, and an asymmetric lead column for two-panel pages.
- Clean-code pass: removed unused frontend icon and type exports,
  duplicate theme E2E stubs and deprecated Jackson aliases; enabled
  `noUnusedLocals`/`noUnusedParameters`; corrected the architecture
  diagram and ADR-008 status.
- Backend migrated to Java 25 LTS and Spring Boot 4.1.3, with Spring
  Framework 7, Security 7, Hibernate 7, Jackson 3, Flyway 12,
  Testcontainers 2 and JUnit 6. Jackson 3 keeps Jackson 2 defaults during
  the transition.
- Maven wrapper 3.10.3, Angular CLI/build 21.2.32, and refreshed Node and
  nginx image digests from the December Dependabot batch (#110-#113).
- README, portfolio brief and case-study facts carry the current
  247/123/85/121 test counts, 91.9% line / 73.3% branch coverage and
  refreshed December 2026 screenshots. The historical enterprise-readiness
  audit is marked as a baseline, not current state.
- Dashboard page rhythm is responsive at 1280/1440: `.pf-page` is
  `border-box`, the KPI grid uses 2 columns below 1600, and the trend card
  is deferred until it enters the viewport.
- Semantic navigation and KPI icons, 6px control radius, 16px action
  spacing, branded emerald scrollbars, pinned rail footer and section
  markers.
- All-time analytics reads header-only projections and grouped sums instead
  of loading order and invoice entities.
- API error copy is centralized in the shared `en`/`fr` i18n catalogs and
  routed through `userMessageFor`.

### Fixed

- JWT startup now rejects the documented placeholder secrets.
- Cross-tenant stale inbox responses are discarded by a generation guard.
- Approval state reads no longer take a row lock.
- Base64url padding is restored before token decoding.
- Notification mail logs the envelope only, never the body.
- The production edge overwrites `X-Forwarded-For` with the TCP peer.
- Mail health is disabled so a stale SMTP probe cannot mark the app DOWN.
- The demo seed now uses the admin actor for supplier and department seed
  actions and includes every order/invoice state.

## [0.1.0] - 2026-11-29

Release candidate. Tag `v0.1.0` is annotated as a release candidate; the
release checklist is unsigned. The archive and checksums are recorded in
`docs/operations/demo-archive.md`.

### Added

- Multi-tenant procure-to-pay flow: suppliers, purchase requests, approval
  lanes and delegations, monthly budgets and reservations, purchase orders
  and goods receipts, invoices, three-way matching and payments.
- JWT access tokens with rotating opaque refresh tokens, RBAC, tenant
  isolation, email verification, password reset, invites and auth
  throttling.
- Append-only audit trail with redaction; in-app notifications; analytics
  for spend, suppliers and approvals.
- AI copilot behind an `AiProvider` port (Groq `openai/gpt-oss-120b`),
  metered against a per-tenant token quota; deterministic disabled mode.
- Angular 21 SPA with Signals, Reactive Forms, Material 21, Vitest and
  Playwright coverage.
- PostgreSQL 16 + Flyway, MongoDB for derived AI history, Docker Compose,
  Prometheus/Grafana, backup and PITR scripts, Terraform skeleton, and
  GitHub Actions CI with Trivy, SBOM and contract checks.

### Security

- Tenant checks run before permission checks; foreign records answer 404.
- Money-moving paths lock rows and carry concurrency tests.
- Secrets stay in environment variables; the repository ships placeholders
  only.
