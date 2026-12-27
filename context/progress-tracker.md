# ProcureFlow — Progress Tracker

Live state of the project. Update after every meaningful change.

## Current phase

**v0.1.0 release candidate tagged; post-tag hardening complete on main.** The backend now runs on Java 25 LTS and Spring Boot 4.2.1. The tag is annotated as a release candidate and the release checklist is unsigned; no newer candidate is being prepared. Main carries the December hardening recorded in `CHANGELOG.md`. Epics 18 and 19
close the release package: CI builds both images
and validates compose, Terraform, Checkstyle/Spotless and Prettier;
Alertmanager, Postgres and node exporters with backup/WAL/disk rules and
runbooks; 30-day Loki retention and bounded container logs; authenticated
GnuPG dumps, off-host rclone copy, WAL pruning and timed restore/rollback
evidence; Dependabot, digest pins, SPDX SBOM and Trivy configuration
scan; release runbook, checklist, audit report, FR captures, portfolio
brief and demo archive. Gates: 85 Vitest, 121 Playwright runs, build 0;
backend 248 IT + 150 unit/ArchUnit; compose prod/dev, Terraform validate,
promtool 13 rules, amtool, Loki config, GPG roundtrip/tamper rejection,
edge healthcheck and image tag rollback all green.

All Jira epics and tickets are closed as of 2026-11-29; no open issue
remains. The portfolio/CV publication and the live demo recording are
accepted as external presentation tasks, not delivery blockers.

## Completed

### Local polish pass (2026-12-27)

- Structural tenant gate in `ArchitectureGatesTest`: tenant-owned
  repository reads must name the tenant in the derived path or `@Query`
  (explicit documented exceptions only). Removed the dead unscoped
  `SupplierContactRepository.findAllBySupplier_Id` (verified unused).
- New unit/branch tests: `DelegationServiceTest` (9),
  `TenantServiceTest` (8), `DepartmentServiceTest` (13). New properties:
  `MoneyTextPropertiesTest` round-trip (2), `PasswordPolicyPropertiesTest`
  length/byte invariants (3).
- `ForwardedHeadersIT`: prod-profile boot proves `X-Forwarded-For`
  resolves into the throttle bucket (429 trip + cross-IP account bucket)
  and forwarded proto keeps auth intact. Edge/WAF deployment proof stays
  external (R-3).
- Dashboard freshness: "Updated {when}" line (EN+FR) set on each
  successful reload via the existing `timeAgo` util.
- Gates observed: full local `verify` BUILD SUCCESS in 12:07
  (187 unit/ArchUnit + 250 integration, Checkstyle 0, Spotless clean,
  JaCoCo 92.4% line / 75.1% branch); frontend build + 85 Vitest green.
- Docs truth-up: Spring Boot 4.2.1 / springdoc 3.3.1 in present-tense
  docs, counts refreshed to 187/250 (643 automated). Dated snapshots
  (ADR-015, pass reports, tracker log entries) keep their numbers.
  Release verdict unchanged NO-GO (R-6 external evidence).

### jjwt CVE patch (2026-12-27)

- `jjwt.version` 0.12.6 → 0.12.7 in `backend/pom.xml` (+ `AGENTS.md`
  dependency line). CVE-2026-142242 (HIGH, `jjwt-impl`, unbounded JWE
  decompression) was published after the 2026-12-21 green run and made
  `trivy-fs` red on every open PR. No patched jjwt release exists
  (affected <= 0.13.0, the latest release; GHSA-j78m-9g88-c867), so
  0.12.7 alone did not clear the scan. The upstream mitigation (clear
  the parser compression registry) was applied in `JwtServiceImpl`
  (`zip().clear()`, only available in 0.12.7+) with a regression test,
  and `.trivyignore` pins the single CVE with its justification and
  removal condition. The codebase signs/verifies JWS only.
- Gates observed: full unit suite 150 tests BUILD SUCCESS; targeted
  `verify -Dit.test=AuthFlowIT,AccountIT,FlywayUpgradeIT` BUILD SUCCESS
  (41 auth ITs incl. refresh races); `JwtServiceTest` 10 tests incl. the
  compression-header rejection. Full 248-class IT suite not re-run.

### Count sweep (2026-12-19)

- Every present-tense count updated to the post-residual suite (150
  backend unit/ArchUnit, 250 integration tests in 31 classes, 235 unit
  total, 604 automated tests): README, testing strategy, QA artifact
  counts (test strategy, automation plan, self-critique, project
  context), release-readiness evidence rows (with a dated amendment note;
  verdict unchanged), release checklist, enterprise-readiness note and
  `docs/audit/case-study-facts.md` (now committed; 382 non-Dependabot
  commits at `29efd6a`).
- Dated run records keep their numbers where they describe a specific
  past run: pass reports, ADR-007/015 decision snapshots, the
  architecture assessment, dated tracker entries below, and dated
  evidence rows (for example the 2026-12-17 full-verify row in the test
  data plan). Coverage percentages remain the 2026-12-17 full-run
  figures; no full verify was re-run for this sweep (docs only).

### Local residual closure (2026-12-19)

- `InvoiceServiceTest`: 22 branch-focused unit tests (validation order,
  duplicate-line aggregation and over-invoice guards, total overflow,
  match views, payment replay and overpay). Root-caused one wrong
  expectation during the pass: duplicate fragments sum in a `long`, so the
  correct oracle is `OVER_INVOICED`, not a quantity overflow.
- jqwik 1.10.2 added as a test dependency; `MoneyParsePropertiesTest`
  adds 5 properties (dot/comma/grouped round-trips, over-precision
  rejection, arbitrary-input exception contract). `.jqwik-database` is
  gitignored.
- `FlywayUpgradeIT`: a database populated at V22 (the v0.1.0 tag head)
  upgrades to V23 with exactly one migration executed and its tenant row
  intact. No Spring context; own static container per IT-class rule.
- Gates observed: full unit suite 150 tests BUILD SUCCESS; targeted
  `verify -Dtest=InvoiceServiceTest,MoneyParsePropertiesTest,MoneyParseTest
  -Dit.test=FlywayUpgradeIT` BUILD SUCCESS (Checkstyle, Spotless, JaCoCo
  gates included). Full 248-class IT suite was not re-run; no production
  code changed.
- Counts now 150 backend unit/ArchUnit and 250 integration tests;
  present-tense docs updated (portfolio brief, testing strategy,
  self-critique current counts, risk-matrix R-2). Dated run records keep
  their 123/247 counts; `docs/audit/case-study-facts.md` (uncommitted)
  still needs the same bump when committed.
- Release verdict unchanged NO-GO: R-6 needs target-hardware
  rollback/restore, staging smoke, live Brevo and Groq proof and a fresh
  k6 run; the manual screen-reader pass still needs a human. No external
  claim was added.

### Senior-theme evidence pass (2026-12-19)

- Surfaced the existing concurrency proof in
  `docs/portfolio/portfolio-brief.md`: 18 two-thread race tests across 12
  IT classes (approval verdict, budget hold, order create versus cancel,
  receipts, payments, refresh reuse, AI quota, uniqueness, idempotency)
  with named examples. No new test was written because the evidence
  already exists; the gap was exposure, not coverage.
- Added a verified failure-modes table to the same brief (AI provider,
  AI quota, mail, audit outbox, database) and
  `docs/decisions/ADR-016-audit-outbox-dead-letter.md` recording the
  dead-letter decision: no automatic drop, retry forever with a one-hour
  backoff cap, manual resolution through the monitoring runbook.
- Corrected the brief's stale counts (123 unit/ArchUnit, 121 Playwright,
  PIT 99%) and its verification date.
- Redis is not part of the stack (removed 2026-10-14 when no code used
  it), so no graceful-degradation claim was added.

### QA findings attack: F-6 envelope, F-7 flake and mutation (2026-12-17)

- F-6 fixed: shared `assertErrorEnvelope` in `AbstractIntegrationTest`
  (exact code, non-blank message and traceId, no exception text) applied
  across `AuthorizationMatrixIT` and `TenantIsolationIT`, pinning the
  resource-specific `USER_NOT_FOUND` and `DEPARTMENT_NOT_FOUND` codes;
  `RestExceptionHandlerTest` expanded from 1 to 10 tests (every handler
  and constraint mapping); new `WorkflowServiceTest` (10) and
  `ContactServiceTest` (8) unit tests.
- F-7 fixed: 30-day CI flake rate measured from GitHub Actions history
  at 0.0% (0 of 546 groups, 2026-11-16 to 2026-12-16; all failures
  explained true positives); targeted PIT `mutation` Maven profile added
  over money, password, JWT and AI helpers, raised from 82% to 99%
  killed (100 of 101, one equivalent MoneyParse survivor) with boundary
  tests; automated 200% zoom reflow and WCAG text-spacing Playwright
  checks added (`frontend/e2e/reflow.spec.ts`, 4 runs).
- Gates: backend `./mvnw -B verify` BUILD SUCCESS in 09:32 (247 IT + 123
  unit/ArchUnit, Checkstyle 0, Spotless clean, JaCoCo 91.85% line /
  73.30% branch); frontend build clean at 436.26 kB raw, 85 Vitest, 121
  Playwright passed in 3.3 minutes with zero retries, production npm
  audit 0 vulnerabilities; PIT BUILD SUCCESS at 99% killed.
- Release readiness stays NO-GO for the same operational reasons
  (rollback on target hardware, staging smoke, live Brevo and Groq proof,
  fresh k6). Manual screen-reader pass remains unverified.

### QA-craft audit and remediation pass (2026-12-16)

- Created the `docs/qa/` artifact set: project context, risk matrix, test
  strategy, test cases, automation plan, test data plan, self-critique and
  the v0.1.0 release readiness report; all validated by the qa-craft
  structural checker.
- Removed the last wall-clock sleep in `ApprovalIT` with a JDBC delegation
  backdate, replaced fixed Playwright timeouts with reduced-motion chart
  drills and Web Animations waits, and set Playwright retries to 0 with
  trace retained on failure.
- Corrected `docs/testing/strategy.md` and `ADR-007` to match the real
  stack: `TestRestTemplate`, no MockMvc or RestAssured, pure TypeScript
  Vitest without Testing Library or TestBed.
- Gates: backend `./mvnw -B verify` BUILD SUCCESS in 11:00 (247 IT + 90
  unit/ArchUnit, Checkstyle 0, Spotless clean, JaCoCo 90.63% line /
  70.72% branch); frontend build clean at 436.26 kB raw, 85 Vitest, 117
  Playwright passed in 3.5 minutes with zero retries, targeted repeat 9 of
  9 passed, production npm audit 0 vulnerabilities.
- Release readiness is NO-GO: rollback and restore on target hardware,
  staging smoke, live Brevo and Groq proof and fresh k6 evidence remain
  unverified; CI 30-day flake history and manual accessibility passes are
  unverified or unknown. Automated quality verdict is CLEAN.
- Pass report: `docs/audit/qa-craft-pass-2026-12-16.md`.

### Skill-guided maturity pass (2026-12-14)

- Used the local `design-craft` and `engineering-craft` skills as an audit and
  remediation pass across the shipped surfaces.
- Fixed chart non-text contrast (light steps now 3.77:1 minimum; dark 3.55:1),
  raised essential UI labels to 13px, capped page descriptions at 36rem,
  brought custom targets to 44-48px, and added settings dirty/save states.
- Tokenized focus, measure, tracking, motion and optical gaps; kept component
  geometry literals as documented exemptions. The full-stylesheet audit
  script is not usable as a gate because it flags Material-generated tokens.
- Added `docs/engineering/project-orientation.md` (Foundation Layer),
  `docs/decisions/ADR-015-java-25-spring-boot-4.md` (stack decision record)
  and `docs/audit/skill-pass-2026-12-14.md` (findings, gate verdicts,
  unverified limits). Orientation and ADR validators pass.
- Gates: 85 Vitest, 117 Playwright, build 436 kB, Prettier, axe; backend
  `./mvnw -B verify` green in 12:24 (247 IT + 90 unit/ArchUnit).
- Residual follow-ups: first-use empty-table filters, dashboard freshness
  timestamp, manual screen-reader/200% zoom pass, external Brevo/Groq proof,
  restore drill and demo video.

### Analytics maturity pass (2026-12-14)

- Single-currency spend leads with one hero row: Ordered is the primary
  metric, with Requested, Invoiced and Paid as supporting cards. Mixed
  currencies replace the cards with a per-currency summary table instead of
  eight equal cards or repeated heroes.
- Recent months are chips instead of loose text buttons. Period, all-time,
  export and recent months share one control bar; category and supplier
  filters sit inline with their card titles. AI usage by feature now renders
  a real meter per row instead of a label-only list.
- Gates: frontend 85 Vitest + 117 Playwright, production build clean,
  Prettier clean, axe clean in light, dark, EN and FR.

### Mature visual pass (2026-12-14)

- Typography: sentence case for KPI labels, section titles, flow labels,
  analytics facts, dialog legends and the AI disclosure. Uppercase is now
  reserved for table headers, status badges and rail section labels.
- Accent restraint: the primary KPI card is white with an emerald number
  tile; audit notes, AI disclosures and stat pills use neutral surfaces.
  Mixed currencies and unverified email use amber warning notices; error red
  is reserved for actual failures.
- Dossiers: request detail pairs justification/decision/lane with
  budget/history and keeps items full width; supplier detail pairs contacts
  with categories and keeps scorecards full width; settings pairs profile and
  password. `.pf-columns` now stacks at ≤1199px.
- Controls: the copilot mode switcher is a plain toolbar, history rows are a
  separated list rather than nested cards, create forms after lists get a top
  rule, paginators get a footer rule, and stacked audit chip groups share one
  separator.
- Gates: frontend 85 Vitest + 117 Playwright, production build clean,
  Prettier clean, axe clean in light, dark, EN and FR.

### UI hierarchy and palette pass (2026-12-14)

- One accent wins: emerald carries brand, charts and positive state; the
  teal, copper and decorative info hues were removed. Amber and red remain
  semantic warnings/errors, and in-progress badges use slate.
- KPI cards no longer carry decorative icon tiles. Each summary row leads
  with a full-width primary card whose number sits in a surface tile; up to
  three supporting cards share the next row. The same pattern is used on
  the dashboard, workspace, suppliers, budgets and order detail.
- Cards and panels use the 16px container radius and stay flat; the single
  float shadow is reserved for menus, dialogs, selects, autocomplete and the
  auth card. Page margins tightened to 12/16/24px and two-panel pages use an
  asymmetric 1.55fr/1fr lead column.
- Charts moved to a six-step emerald scale (ordered/invoiced/paid and donut
  slices), the active rail pill lost its inset bar, and the undefined
  `--pf-primary` hover token was corrected.
- Gates: frontend 85 Vitest + 116 Playwright, production build clean,
  Prettier clean; axe checks stay green in light, dark, EN and FR.

### Clean-code and architecture hygiene (2026-12-13)

- Frontend: removed unused icon exports, unused exported types and the
  duplicate theme E2E stubs; enabled `noUnusedLocals` and
  `noUnusedParameters`, and fixed the spec index-signature type errors.
- Backend: replaced the deprecated Jackson `isTextual`/`asText` aliases;
  the source now compiles without deprecation warnings.
- Docs and design: refreshed the architecture diagram (no Redis/RabbitMQ),
  marked ADR-008 as superseded in part by the Hetzner/ADR-011 target, and
  cleaned the `.env.example` copy.
- Gates: backend 247 IT + 90 unit/ArchUnit, 90.6% line / 70.7% branch,
  Checkstyle and Spotless clean; frontend 85 Vitest + 116 Playwright,
  build clean; strict unused checks and Prettier clean.
- Landed as PR #118 on main (`c385916`); all main workflows green.

### Java 25 LTS and Spring Boot 4.1 migration (2026-12-13)

- Backend moved to Java 25 LTS and Spring Boot 4.2.1 (Spring Framework 7,
  Security 7, Hibernate 7, Jackson 3, Flyway 12, Testcontainers 2,
  JUnit 6, springdoc 3.3.1).
- Code changes: Jackson 3 imports and exception types, Testcontainers 2
  artifacts and per-module packages, `spring-boot-starter-flyway`,
  `spring-boot-resttestclient` plus `@AutoConfigureTestRestTemplate`,
  Boot 4 Mongo properties (`spring.mongodb.uri`) and in-memory multipart
  handling so the host antivirus cannot quarantine the EICAR probe before
  the scanner sees it. Jackson 3 keeps Jackson 2 defaults during the
  transition.
- Build changes: Java 25 in the Maven compiler, CI and Dockerfile;
  Temurin 25 builder and runtime images; Spotless 3.12.0 with
  palantir-java-format 2.103.0.
- Gates: backend 247 IT + 90 unit/ArchUnit, 90.7% line / 70.7% branch,
  JaCoCo floors met, Checkstyle and Spotless clean; frontend 85 Vitest +
  116 Playwright, build clean; contract regeneration produced no diff;
  backend image builds.
- Landed as PR #115 on main (`ee4ed20`); all main workflows green.

### Dependency batch (2026-12-13)

- Merged Dependabot #110-#113: Angular CLI/build 21.2.32, Maven wrapper
  3.10.3, and refreshed Node and nginx image digests. Main CI is green for
  backend, frontend, contract, infrastructure and security.
- The standard wrapper now requires `JAVA_HOME` on Windows; README and
  AGENTS document it. The backend builder image stays on Maven 3.9.11
  until a 3.10.3 Temurin 21 tag exists, recorded in the dependency policy.

### Documentation consistency and current screenshots (2026-12-08)

- Added `docs/README.md` as the documentation map and marked
  `docs/enterprise-readiness/` as the historical Stage A baseline, with a
  pointer to the remediation report.
- Corrected stale evidence: `docs/portfolio/portfolio-brief.md` and
  `docs/audit/case-study-facts.md` now carry 247 IT + 90 unit/ArchUnit,
  85 Vitest + 116 Playwright and 90.7% line / 70.8% branch. Fixed the
  entity count to 35 JPA entities and the ADR range to 001-014.
- Refreshed README/demo screenshots from the seeded demo workspace with
  `frontend/scripts/capture-docs.mjs`, which asserts each page heading
  before writing the file.
- Recorded the v0.1.0 archive as the 2026-11-29 tagged snapshot, not a
  container for post-tag work, and added the changelog to its contents.
- Fixed the demo doc contradiction: `DemoSeeder` is dev-only in
  production, while `DemoSeederIT` runs it under test + dev to pin counts.

### Demo seed contract and changelog (2026-12-08)

- Added `DemoSeederIT`: it boots the dev profile against a fresh
  Testcontainers PostgreSQL, runs the real seed, and asserts 6 users, 5
  suppliers, 7 budgets, 13 requests, 5 orders in every state, 3 invoices
  in every state, 2 lanes/3 steps, 2 invites, 1 delegation, at least 20
  notifications and at least 40 audit rows. A seed regression now fails CI
  instead of surfacing only in a manual demo.
- Added `CHANGELOG.md` with an Unreleased section for the December fixes
  and the `v0.1.0` release-candidate scope, linked from the README.
- Gates: backend 247 IT + 90 unit/ArchUnit, frontend 85 Vitest + 116
  Playwright, production build.

### Dashboard responsiveness, icon language and fresh demo seed (2026-12-07)

- Fixed `.pf-page` to `box-sizing: border-box`; the 1280px max width now
  includes the gutter, so the page no longer overflows the content pane at
  1280/1440. KPI grids switch to 2 columns below 1600 viewport width and
  stay 4 columns only when four money figures fit.
- Replaced the generic nav/KPI glyphs with a semantic product set (Gauge,
  FilePenLine/FileStack, BadgeCheck, Handshake, PackageCheck, ReceiptText,
  WalletCards, ChartNoAxesCombined, MessagesSquare, Building2, UsersRound,
  Network, Workflow, ScrollText) at one 1.75 optical stroke. Sidebar rows
  gain section rules and a left active cue; KPI icons sit in a restrained
  32px control tile.
- Material buttons now use the 6px control radius from the design spec
  instead of the default full pill; export/import actions carry download
  and upload icons, and analytics consolidates three export buttons into
  one Export menu.
- Expanded `DemoSeeder`: 13 requests, 5 orders (draft/sent/received), 3
  invoices (paid/partial/unpaid), 2 approval lanes (one multi-step), 2
  invites, an active delegation, addressed notifications and 2 AI
  extraction drafts. Supplier/department seed actions now carry the admin
  actor and are audited instead of being skipped.
- Verified the seed end to end on fresh PostgreSQL + MongoDB containers:
  6 users, 5 suppliers, 2 lanes/3 steps, 13 requests, 5 orders, 3 invoices,
  2 payments, 2 invites, 1 delegation, 24 notifications, 45 audit rows and
  2 extraction records; the run completed without an error.
- Updated the demo walkthrough and reset procedure (notifications,
  delegations, outbox, Mongo extraction history).
- Removed the duplicate page scroll: the rail pins its brand, tenant and
  account footer and scrolls only the nav list; the content pane is the
  single page-height scroll surface. Replaced OS scrollbars with emerald
  tokens (4px inset content thumb, 4px rail thumb, dark-mode twin) and added
  a short emerald rule to each rail section label.

### Residual review findings closed (2026-12-07)

- **Audit outbox:** sensitive actions write `audit_outbox` in the same
  transaction as the business change (ADR-014). `AuditOutboxRelay` delivers
  in its own transaction, tries immediately after commit, retries failures
  with exponential backoff (max one hour), and exposes relayed/failed
  counters plus an oldest-row age gauge. Two Prometheus rules and a runbook
  entry alert on failures or a backlog older than 15 minutes. Rollback and
  retry behavior are covered by `AuditOutboxIT`; `AuditIT` still passes
  unchanged.
- **Notification SMTP:** `NotificationTransport` now has a real Brevo
  adapter selected by `app.mail.provider=smtp`; the log sink remains the
  default via `matchIfMissing`. Addresses resolve through tenant-scoped
  `UserLookup`, so a member of another workspace cannot be mailed. Covered
  by `SmtpNotificationTransportTest` and the production-shape
  `ConditionalBeansIT`.
- **Analytics projections:** all-time order and invoice aggregates now use
  header-only projections plus tenant-scoped grouped sums. No order or
  invoice entity set loads on the totals path.
- **Unified error copy:** the API error catalog moved into the shared
  `en`/`fr` i18n files under `error.*`, and every page that rendered
  `problem.message` now routes through `userMessageFor`. Unknown codes
  still keep the server's specific text.
- **Secondary list caps:** open invites and active delegations are capped
  at 100 per workspace, approval lanes at 50, and steps at 20 per lane;
  expired rows are purged at creation and reads are bounded. Covered by
  `WorkspaceCapsIT`.
- **Proactive token refresh:** `isAccessFresh` and `accessExpiresInMs` now
  drive `accessNeedsRefresh`, which the interceptor uses to rotate a token
  inside a 60-second skew. A failed proactive refresh falls through to the
  original token and the existing 401 path, so a network blip does not sign
  the user out. Covered by Vitest.
- **Mark-read recovery:** a failed mark-read reloads the current page and
  keeps the active read filter instead of leaving a false local state.

Gates for this pass: backend 245 IT + 90 unit/ArchUnit, frontend 85
Vitest + 116 Playwright, production build, Spotless, Checkstyle, Prometheus
rule checks, compose, Terraform, Trivy, SBOM and contract CI.

### Full code review cleanup (2026-12-07)

- Removed dead structure and copy: 20 stale `.gitkeep` files, four empty
  feature folders, an empty `core/http` folder, empty shared directives and
  pipes folders, the unused `.pf-ai-banner` CSS block, eight unused i18n
  keys, the duplicate `humanizeRole` helper, the no-date stats overloads and
  the test-only `ApprovalService.escalateOverdue`.
- Fixed a real secret-validation gap: `.env.example` shipped a 73-character
  JWT placeholder that passed the old length-only gate. Startup now rejects
  both documented placeholders, with a regression test.
- Fixed the auth-token base64url decoder to restore `=` padding, matching
  the authority decoder in `AuthService`.
- Fixed a tenant-boundary race in the header inbox: stale responses from the
  previous session are discarded through a generation guard.
- Changed approval state reads from a `FOR UPDATE` row lock to a tenant-scoped
  read-only snapshot.
- Removed the notification mail log body (approval comments) and aligned the
  admin route guards with the backend authorities.
- Hardened the production edge to overwrite `X-Forwarded-For` with the TCP
  peer so the per-IP auth bucket cannot be rotated by a client header.
- Corrected the analytics and auth comments to match the code.

Residual findings from this pass (best-effort audit writes, the log-only
notification mail transport, order/invoice header scans on the all-time
analytics path, and the duplicated error-copy catalog) were closed in the
next pass recorded above.

### Visual coherence and AI restraint (2026-12-07)

- Removed the duplicate ProcureAI promo card from the rail. The copilot is
  an ordinary Intelligence entry with a message icon, not a sparkle badge
  competing with the procure-to-pay workflow.
- Bridged Material selected chips and active indicators to the emerald
  selection tint instead of the default lavender azure.
- Raised the smallest uppercase label from 11px to 12px and removed the
  duplicate table-card rule.
- Dashboard KPI cards now read as two labeled sections, Workspace summary
  and Financial pulse, instead of eight undifferentiated cards.
- Verified: 80 Vitest, 116 Playwright, production build 0, axe and mobile
  overflow checks green.

### Angular patch alignment and Dependabot groups (2026-12-06)

- Angular framework packages moved together to 21.2.27. Split
  Dependabot PRs #90, #92, #93 and #94 failed `npm ci` with `ERESOLVE`
  because `@angular/forms` and `@angular/router` pin exact peer versions.
- Dependabot now groups `angular-framework`, `angular-material` and
  `angular-toolchain`, so future patch updates land as coherent sets.
- Closed the split PRs (#90, #92, #93, #94) and the Maven 3.10 +
  Temurin 27 toolchain jump (#89); merged Playwright 1.65.2 (#91) and
  Prettier 3.10.2 (#96); removed the empty root Docker entry (#97).
- Verified: `npm ci`, 80 Vitest tests and the production build pass;
  production dependency audit reports 0 vulnerabilities. Main is green
  with zero open PRs at `e56acc4`.

### Docker build reliability (2026-12-02)

- Backend image now builds with the Maven 3.9.11 bundled in the pinned
  `maven:3.9.11-eclipse-temurin-21` builder image. The wrapper remains
  for local development, but the image no longer downloads the Maven
  distribution from Maven Central during `docker build`, which failed
  with HTTP 429 before compilation.
- Verified: `docker build -t procureflow-backend:ci backend` exits 0;
  the runtime image runs as uid 100 and carries the boot jar.

### Release close-out and dependency policy (2026-11-29)

- `v0.1.0` tagged, archived and checksum-verified; archive record in
  `docs/operations/demo-archive.md`.
- Dependabot policy blocks all major Maven, npm, Docker and GitHub Actions
  updates until a planned migration, and ignores the Flyway Postgres module
  so it stays aligned with the Boot-managed core
  (`docs/operations/dependency-upgrades.md`).
- Safe patch/minor PRs merged (#65, #73, #76, #77, #78, #80, #82, #84,
  #86); unsafe majors closed. Main is green with zero open PRs.
- Jira board closed: zero open issues, including Epic 19, SCRUM-107 and
  SCRUM-108. README synced to the release state, archive, policy and
  portfolio brief.

### Correctness P2 (PR #54)
- Order creation reads the request through a pessimistic lock
  (`snapshotForUpdate`) and rechecks APPROVED; cancel locks the same row,
  so a race leaves one winner and never creates a draft order on a
  cancelled request.
- Delegation authorization is scoped to the delegator named by the
  current step, and the delegator must still hold `procurement:approve`
  at decision time; without a workflow the same permission check applies.
- `clientReference` on invoice payments and goods receipts is unique per
  tenant; a replay returns the current invoice/order without applying the
  amount or quantities twice, and reusing a reference on another document
  answers 409.
- `Idempotency-Key` is validated (not blank, at most 100 characters) and
  scoped to tenant + requester, so two members may use the same key.
- Audit rows cover helpdesk password reset, self password change, user
  creation, invite issue/revoke, supplier create/update/delete and
  department create/rename/delete; payloads carry no secrets.
- Uniqueness violations map to actionable 409 codes (`PERFORMANCE_EXISTS`,
  `CATEGORY_EXISTS`, `DEPARTMENT_EXISTS`, `TENANT_EXISTS`, ...), and a
  concurrent first registration can no longer silently join the winner's
  new workspace.
- Draft policy: a DRAFT request is readable only by its requester and
  tenant admins through list, get, PDF and xlsx; foreign drafts answer
  404. Documented in `docs/architecture/overview.md`.
- `ix_auth_throttle_requested_at` serves the throttle purge; AI usage
  already aggregates by feature/month in SQL.
- Refresh transport decided: body token in localStorage for the SPA and
  mobile, HttpOnly cookie deferred (ADR-013), security doc aligned.
- Gates: 80 Vitest, 116 Playwright runs (true payment round-trip now
  asserted), build 0; backend 236 IT + 87 unit/ArchUnit.


### Operations and documentation (PR #55)
- CI: image builds, dev/prod compose validation, Terraform fmt/validate,
  Checkstyle/Spotless, changed-file Prettier, contract job on frontend
  paths, read-only tokens, timeouts and stale-run cancellation.
- Monitoring: Alertmanager routes, Postgres and node exporters, 11 rules
  for money, AI, backup, PITR, WAL and disk, with one runbook per alert.
- Retention: Loki 30 days, Docker json logs 10 MB x 3, WAL prune sidecar
  with a bounded replay window.
- Backups: GnuPG AES-256 with MDC integrity, optional rclone off-host
  copy, restartable sidecar, textfile backup/PITR metrics, WAL prune.
- Edge: per-request DNS resolution, depends_on backend/frontend health,
  TLS healthcheck; backend starts with Mongo absent.
- Supply chain: digest-pinned images, Dependabot for Maven/npm/Actions/
  Docker, SPDX SBOM, Trivy configuration scan, Maven wrapper checksums.
- Repository: merged branches and dead assets removed, `.env.*` ignored,
  Terraform lock committed, test-only yml moved out of the production jar.
- Documentation: audit remediation report, release runbook/checklist,
  demo rehearsal and archive, portfolio brief, LICENSE, SECURITY,
  CODEOWNERS, PR/issue templates, EN/FR captures.
- Gates: 236 IT + 87 unit/ArchUnit; 80 Vitest; 116 Playwright; compose,
  Terraform, promtool/amtool, Loki, edge healthcheck, GPG roundtrip and
  image tag rollback verified.

### Audit final UX pass (PR #53)
- Admin navigation: `adminGuard` gates `/admin` routes on the authority
  codes in route data, and the settings admin block renders each link
  only for roles that can open it.
- List scopes: budget KPIs and the header count describe the loaded page,
  the footer keeps the filtered server total, supplier status/category
  filters and totals are server-side, and department rows carry a batched
  `memberCount` instead of scanning memberships in the browser.
- Supplier directory: `GET /suppliers/summaries?ids=` fills contact,
  categories and on-time average for the page in one read; the list uses
  `switchMap` so a newer search cancels the previous page and totals.
- Approval inbox: `GET /approvals/decisions/batch?requestIds=` replaces
  one decision read per decided row; foreign ids stay absent.
- Copilot: switching Chat/Explain/Extract clears the previous answer and
  draft, history reloads after a successful extraction, and `saveDraft`
  sends the extracted items.
- Auth: `returnUrl` passes `safeReturnPath` plus `navigateByUrl`, and a
  refresh failure keeps the current URL as the post-login target.
- Routing: request, order, invoice, budget and supplier detail pages
  subscribe to `paramMap`; analytics subscribes to `queryParamMap`.
- Runtime config: `RuntimeConfigService` loads `/assets/config.json`
  before bootstrap, the container entrypoint writes it from `API_URL`,
  and nginx serves the shell and config no-cache while hashed assets keep
  a long cache.
- Pickers: order requests/suppliers, invoice orders, request-item
  suppliers and workflow approvers search with debounce and load further
  server pages, so records beyond 100 stay reachable.
- Gates: 78 Vitest, 116 Playwright runs (43 functional tests on Chromium
  and Firefox, 22 axe pages on Chromium, 8 mobile checks), build 0;
  backend 217 IT + 87 unit/ArchUnit.

### Audit accessibility and performance (merged PR #52)
- Axe page sweep: 22 pages on Chromium, including login/register, every
  operations page, analytics, copilot, workspace and the admin surface.
- Firefox keeps the functional suite and the theme/language axe tests;
  its content process crashes under the full page-family axe sweep, so
  Chromium owns that gate.
- `mobile.spec.ts` at 390x844 asserts no document-level horizontal
  overflow on dashboard, requests, suppliers, approvals, orders, invoices,
  budgets and analytics.
- Shell focuses `#main-content` after the first NavigationEnd, so keyboard
  and screen-reader users land inside the new page.
- Spend and category charts expose visible month/category drill buttons;
  the canvas stays aria-hidden with the sr-only tables as the data
  alternative.
- Intl number, date and relative formatters are memoized by locale and
  options.
- All 28 feature components are OnPush; the dashboard chart block uses
  `@defer (on viewport)` and only exists when spend data is present.
- Gates: 78 Vitest, 102 Playwright runs, build 0.

### Audit UX stability (merged PR #51)
- `PurchaseRequestResponse.currency` derives from the single line
  currency; request lists, dossier, inbox, dashboard and budget context
  format with it.
- Detail and admin screens keep a separate `actionFailure` notice, so a
  409 on submit, cancel, pay, edit or revoke no longer replaces loaded
  data.
- Destructive request, order, invite, step and delegation actions confirm
  explicitly; the dialog focuses Cancel.
- Item price and invoice payment dialogs parse major units with dot or
  comma; the API still receives minor units.
- `roleLabel` localizes the six role codes; the mixed-currency pot count
  uses the catalog plural.
- The three Angular build warnings are cleared.

### Audit P2 resilience and performance (merged PR #50)
- `AiQuotaService` reserves with one conditional UPDATE, calls the
  provider outside the transaction and settles real usage; a failed call
  releases the reservation.
- `AfterCommit` defers reset, verification and invite mail; the
  notification listener commits its inbox row in a short transaction
  before the transport call.
- Per-IP budgets: 20/hour for forgot-password and resend-verification.
- `pageWithLines` and `pageWithMatch` batch page enrichment;
  `Supplier.categories` is `@BatchSize(100)`; AI usage aggregates in SQL.
- `escalateBatch` loads workflows and steps once per batch; the scheduler
  pages 100 rows per transaction.
- V21 `ai_quota`; Hikari 3 s checkout, 5 s connect, 30 s socket.

### Audit P1 frontend polish (merged PR #49)
- Charts read their axis labels in major units and the active currency
  (never a silent MAD); relative times use `Intl.RelativeTimeFormat` in
  the app locale; `formatInstant` follows the app date locale.
- Login network failures no longer masquerade as bad credentials;
  forgot-password uses the localized message; the three hardcoded
  landmarks became catalog keys.
- Budget, workflow and copilot major-amount inputs accept comma decimals;
  the notification store resets before a new shell fetches.
- Gates: build 0, 75 Vitest, 86 Playwright runs.

### Audit P1 API robustness (merged PR #48)
- Explicit 405, 415, 406, missing-part and `DataIntegrityViolation`
  handlers; `ApiError.traceId` matches `X-Request-Id` and the log MDC.
- Request DTOs mirror database column lengths and money caps; reset
  redemption has a per-IP `REQUIRES_NEW` budget.
- Budget best-fit filters by currency; import parses dot and comma
  decimals; PDF text is sanitized to WinAnsi; audit redaction recurses
  into nested maps and lists; readiness excludes Mongo.
- Gates: 210 IT + 80 unit/ArchUnit, coverage floors met.

### Audit P0 frontend and production shape (merged PR #47)
- Order page 2 works; order search and supplier category filters are
  signal-driven.
- ECharts HTML tooltips escape user labels.
- `mongodata` mounts `/data/db`; prod Mongo is authenticated and
  unpublished; observer ports are internal; prod services have distinct
  container names.
- Gates at merge: 74 Vitest, 86 Playwright runs, compose config valid.

### Audit P0 backend (merged PR #46)
- Invoice lines aggregate per order item before the over-invoice check;
  quantities and totals use exact arithmetic.
- Four-eyes approvals: the requester can never decide their own request,
  the UI hides the action, and the IT fixtures use a distinct MEMBER
  requester.
- `cancel` locks the request row and releases a reservation won by a
  concurrent approval.
- A cancelled sent order reopens its request to APPROVED; V20's partial
  unique index allows a replacement order while cancelled rows remain
  for the audit trail.
- Refresh rotation locks the token row, so a concurrent replay answers
  TOKEN_REUSED instead of minting a parallel chain.
- Gates: 203 IT + 75 unit/ArchUnit, coverage floors met, 73 Vitest,
  84 Playwright runs at merge.

### Dependency security and CI (merged PRs #42-#45)
- Runtime-only npm audit gate; Angular 21.2.30 and Vitest 4.1.12 with
  pinned vite/undici overrides; first-party actions off Node 20; Node
  24 in the frontend image; dev-audit report-only; Mongo `createIndex`;
  settings axe test disambiguated.

### Phase 21: French i18n (merged PR #41)
- Hand-rolled `LanguageService` (`pf-lang`, browser-seeded fr,
  `en.ts`/`fr.ts` typed parity 884 keys + placeholder-parity spec,
  `<html lang>` via APP_INITIALIZER); shell globe menu + persisted
  toggle; all 21 feature templates keyed (dashboard through copilot,
  incl. dialogs, charts with locale labels, route `breadcrumbKey`s,
  guard prompt); notices carry `{key, vars}`; error pipeline already
  locale-dynamic via module defaults; status/role codes +
  server-composed text stay English by design. Evidence 42/43. Gates:
  tsc 0, build 0, 73 Vitest, 42+42 e2e (new `language.spec.ts`:
  pre-paint lang, menu flip + persistence, axe-clean FR login +
  dashboard).

### Phase 20 — dark mode (merged PR #40)
- Stored preference (OS-seeded first visit) applied pre-paint via
  APP_INITIALIZER; shell toolbar toggle with persistence; full dark
  token twins + Material dark theme; charts re-render from CSS on flip;
  white-chip brand lockup; `pf-heading` split. Evidence 40/41. Gates:
  59 Vitest, 38+38 e2e. Dash purge across the app (N/A markers).

### Phase 19 — extraction follow-ups (merged PR #38)
- Create-from-extraction through `RequestDrafting` (guarded idempotent
  path, X-Replay mirrored, row linked) + copilot Recent-drafts shelf;
  probe debris dropped. Gates: 196 IT, 59 Vitest, 34+34 e2e.

### Phase 18 — AI extraction history on MongoDB (merged PR #37)
- Validated extract-request drafts as versioned tenant-scoped Mongo docs
  (model, prompt version, input, 90-day TTL, compound index); PG
  authoritative. Best-effort writes, loud 503 reads, indistinguishable
  404s. `GET /extractions` paged + `GET /{id}` behind `ai:use`.
  Gates: 192 IT, 54 Vitest, 33+33 e2e.

### Phase 17 — ops readiness (merged PR #34)
- k6 read-mix ruler, live Prometheus+Grafana+Loki pipeline, grouped
  analytics rows with exact-value locks, ClamAV enforced imports,
  Redis/RabbitMQ removal, shell budget calibration, donut lock, drilled
  prod reference (TLS, PITR zero-loss replay, encrypted restores,
  RTO ~100 s, validated-never-applied Hetzner target). Audit 73→79.

### Phase 16 — document import/export (merged PR #29)
- Supplier xlsx/csv import (all-or-nothing, row errors, 5 MB / 500 rows),
  printable order/invoice PDFs, filtered xlsx exports (orders, invoices,
  requests, suppliers), spend reports (PDF + 4-sheet xlsx).
  Formula-injection guard, `EXPORT_TOO_LARGE` past 5000 rows,
  `SUPPLIER_IMPORTED` / `DOCUMENT_EXPORTED` audit rows, Content-Disposition
  over CORS. Follow-ups landed in hardening: budget import, request PDF
  dossier, EXPORT_TOO_LARGE IT, import throttle, import-dialog axe gate.

### Hardening correctness (merged PR #30) + follow-ups (merged PR #31)
- Request-delete 500 fix (204 + IT), analytics bounds (DB-side all-time
  grouping + query gates ≤20/≤16, measured 13), mixed-currency refusal +
  dashboard splits (ADR-011 proposed), container healthchecks, request
  correlation (X-Request-Id + MDC), audit export, drill month, server
  unread totals. Gates at merge: 182 IT + 75 unit, 54 Vitest, 64 e2e.

### JSON logging profile (merged PR #32)
- `json` Spring profile (`application-json.yml` → `logback-json.xml`,
  logstash-encoder 8.0): one JSON object per line with `traceId`;
  live-verified on throwaway boots for both formats.

### Brand auth (merged PR #33)
- Real logo lockup (`public/brand/logo.png`, absolute paths) on all auth
  pages + rail brand; split-screen brand panel with grounded dash-free
  copy; P-mark favicon; demo.md 4-shot gallery + refreshed backbone
  screens (01/04/06); README counts synced. Gates: 54 Vitest, 33+33 e2e.

### Phase 13a — C1 invite-gated join + email verification (merged)
- V17 invites (single-use atomic redeem) + V18 email verification
  (24h TTL) + `users.verified` (grandfathered true); known-slug join
  without a live invite answers 403 `INVITE_REQUIRED`; forgot-password
  skips unverified addresses with the generic reply.
- `InviteIT` 6 + AccountIT verification tests; all IT `join()` helpers
  go through captured-mail invites. Frontend: register `inviteToken`,
  `/verify-email` route, settings banner + resend, admin invite console.
- Verified: backend 140 IT green, frontend build + e2e green.

### Phase 13b — C2 directory pagination (this change)
- Backend: `Paged<T>` envelopes (size 1..100) on requests (+`/mine`
  with `q`), suppliers, orders, invoices, budgets, departments, users,
  memberships; unbounded list methods removed; paging/search IT.
- Frontend: all directories + dialogs + dashboard + workspace on server
  paging; supplier KPIs via size-1 total reads; `api-types.gen.ts` regen.
- Hardening found by the migration: `enrichSuppliers` now isolates
  per-section failures (catchError + array guards, Vitest-locked) instead
  of failing the whole row.
- E2E doubles fixed for envelopes: `/suppliers?` disambiguation,
  `/categories` + `/invites` stubs, Users-region scoping.
- Verified: tsc 0, build 0, 29 Vitest, 48/48 Playwright (chromium+firefox).

### Phase 13c — C3 backup sidecar + restore drill (this change)
- Opt-in `db-backup` compose service (profile `backup`,
  postgres:16-alpine so `pg_dump` matches the server): one compressed
  custom-format dump per run into the `pgbackups` volume, pruned to
  `BACKUP_RETENTION` (default 7); one-shot or looping sidecar modes.
- Live drill 2026-10-11: one-shot dump (175901 bytes), canary row
  restored into `procureflow_restore` and selected back intact, scratch
  dropped; runbook in `infrastructure/docker/README.md` with the honest
  scope (local dev only — production needs managed PITR + tested SLO).
- Verified: `docker compose config --quiet` exit 0, drill commands run
  for real against the local stack.

### Phase 13d — C4 audit search + inbox unread filter (this change)
- Backend: `GET /audit-events?q=` searches action + entity type
  server-side (4 new branch queries, blanks normalize to unfiltered, no
  null params); `GET /notifications?unreadOnly=true` narrows server-side
  (derived `...AndReadFalse...` query, wrapper normalized to false).
- Frontend: trail free-text box debounces into server `q` (client-only
  narrowing removed); Unread chip reloads page 0 with `unreadOnly`;
  shell/workspace/badge reads stay unfiltered; `api-types.gen.ts` regen.
- Tests: `AuditIT.trailSearchesActionsAndTypesServerSide` (incl. blank-q
  unfiltered; literal space, not `%20` — RestTemplate double-encodes),
  `NotificationIT.unreadOnlyNarrowsServerSide`; inbox e2e stub honors
  the param.
- Verified: backend 143 IT green; tsc + build clean, 29 Vitest, 48/48
  Playwright; live probes on the C4 image (submit→unreadOnly 1→read→0,
  decide→q=REQUEST_DECIDED 1, q=purchase_request 1, miss 0).

### Phase 13g — rail, buttons and charts pass (this change)
- Workspace overlap fixed at the token level: `p.pf-muted` gains bottom
  rhythm (the zero margin kissed outline floating labels; same pattern
  guards settings/departments/users).
- Rail: curated icon picks (FileClock, Stamp, Network, ListChecks —
  kills the Suppliers/Departments Building2 duplicate), 40px rows,
  section rhythm and label-lg entries. Buttons: header actions go
  full-width on mobile.
- Charts without a dependency: shared `SpendChartComponent` (grouped
  ordered/invoiced/paid bars, gridlines, native tooltips, sr-only data
  table) and `DonutChartComponent` (ring + value legend) on pure-SVG +
  token fills; math unit-covered in `charts.spec.ts`. Dashboard trend is
  now spend-per-month + decision-rate stat; analytics pairs trajectory
  with the donut and on-time meters in the supplier table.
- Verified: tsc + build clean, 34 Vitest, 50/50 Playwright
  (chromium+firefox); evidence `docs/screens/` (01/06/10 refreshed +
  11-dashboard-mobile). Pre-existing shell-scss 4kB budget warning
  confirmed on the clean tree (5.58kB, not from this pass).

### Phase 13e — Brevo live wiring + demo seed (this change)
- Brevo: root cause of the 535 was the SMTP *username* (account email),
  not the key — login is `…@smtp-brevo.com` (SMTP & API → Connexion).
  `.env` now carries the smtp-brevo login, a fresh `xsmtpsib-…ztV382`
  key and the validated `ahmedouarrali12@gmail.com` sender
  (`docs/security/secrets.md` corrected). New error is `525 Unauthorized
  IP`: credentials accepted, source IP blocked — needs `160.179.6.115`
  allowlisted under SMTP & API → authorized IPs, then re-probe.
- `DemoSeeder` (dev profile only, ArchUnit-clean): 6 users, 3
  departments, 5 suppliers + scorecards, 7 pots, 12 requests (all
  states), 4 orders, 2 invoices, lane, backdated 2026-05..09. Seed via
  `MAIL_PROVIDER=log docker compose run --rm -e
  SPRING_PROFILES_ACTIVE=dev backend`; reset procedure in `docs/demo.md`
  (ordered deletes — plain tenant delete violates NO ACTION FKs).
- Verified: backend 143 IT green; live spend trajectory 4 periods, 5
  categories, 8.02M/2.66M/1.71M/1.30M req/ord/inv/paid.

### Phase 13f — auth UX pass (this change)
- Login overlap fixed: multi-line explanations moved out of `mat-hint`
  (fixed subscript overlay) into flow `.auth-note` captions; the alert
  region reserves two lines (no button jump); footer links wrap as units.
- Password visibility toggles on login + register (settings pattern);
  login guards the empty-slug resubmit loop with a field error.
- Register split into Create/Join chips (mat-chip-listbox, the
  notifications-filter pattern — mat-button-toggle-group rendered its
  checkmark and highlight on different segments, so it was replaced):
  per-mode titles, subtitles, fields, validators and submit labels;
  INVITE_REQUIRED/TENANT_NAME_REQUIRED auto-flip to the fixing mode.
- Shared `.auth-note/.auth-alert/.auth-actions` tokens in styles.scss;
  per-component duplications removed; forgot-password takes the same
  overlap fix. E2E uses exact password-label matching (toggle buttons
  carry "Show password") and option roles for the chips.
- Verified: tsc + build clean, 29 Vitest, 50/50 Playwright
  (chromium+firefox, incl. new register-mode axe scans); evidence in
  `docs/screens/auth-{login-error,register-create,register-join,login-mobile}.png`.

### Phase 13h — live ECharts with drills (this change)
- Static SVG charts replaced by ECharts 6.1 (tree-shaken core: bar+pie,
  grid/tooltip/title, canvas renderer; lazy chunks only, no new initial
  weight): entrance + update animations (off under reduced-motion),
  axis/item tooltips with exact money, series focus on hover.
- Click-to-drill: month bars narrow the analytics period, donut segments
  fill the category search, dashboard months open the trajectory.
  Drills resolve hits at the zrender level (pixel→index/angle math in
  tested utils) because ECharts-level 'click' forwarding proved
  unreliable in diagnosis — documented on both components.
- A11y preserved: aria-hidden canvases, live sr-only data table + value
  legend; no raw hex (palette resolved from CSS tokens at runtime).
- Verified: tsc + build clean, 35 Vitest, 52/52 Playwright
  (chromium+firefox, incl. a canvas drill journey); evidence refreshed.

### Phase 1 — Foundation (commit 2e2a26c)
- Repo skeleton, 12 module boundaries + layer contracts, ArchUnit gates.
- V1 schema (tenants/users/roles/permissions/departments/memberships).
- `AiProvider` port, `TenantContext`, `DomainEvent`; compose stack; 3 CI
  workflows; README; 7 ADRs; epics/backlog/sprint plan.
- Verified: backend `verify` green (2 ArchUnit), frontend build + 4 Vitest
  + 1 Playwright smoke green, compose config valid.

### Phase 2 — Identity & Organization (commits c596f51, 41ee1db)
- JWT (HS512, 15 min, ≥64-char secret enforced at boot) + opaque
  single-use refresh rotation with theft detection (reuse revokes chain).
- Registration that provisions-or-joins a workspace; login with
  multi-tenant disambiguation (`409 LOGIN_AMBIGUOUS`); logout; `/me`.
- RBAC: 17-permission catalog (V2 seed), per-tenant default roles
  (TENANT_ADMIN, APPROVER, FINANCE, OFFICER, AUDITOR, MEMBER),
  `@PreAuthorize` enforcement, tenant-before-permission. Provisioning is
  additive: older tenants gain new roles without losing grants.
- Tenants get/rename, department CRUD (delete refused when non-empty),
  membership add/remove — all tenant-scoped, cross-tenant reads/writes 404.
- `TenantFilter` populates/clears `TenantContext` post-authorization.
- Tests: 8× JwtServiceTest, 9× AuthFlowIT, 4× TenantIsolationIT —
  `mvn verify` 23/23 green (Testcontainers PG16, Flyway V1+V2 proven real).
- Remote `origin` set (github.com/AhmedOL0/ProcureFlow.git); `main` +
  13 `feature/*` branches pushed.

### Context system (this folder)
- Six files created; anti-slop code + design rules are merge gates.

### Phase 3 — Procurement core (merged to main)
- Suppliers: tenant-scoped CRUD with search, contacts (single-primary
  invariant), categories (assign/replace, in-use protection), monthly
  scorecards. OFFICER role added for operational writes.
- Purchase requests: draft lifecycle, idempotent create via
  `Idempotency-Key` (replay answers 200 + `X-Replay`), submit validation,
  cancel, item CRUD on drafts, supplier links validated per tenant.
- OpenAPI typegen proven end to end: live backend → `api-types.gen.ts`
  (26 endpoints), frontend build green with it.
- Tests: 7× SupplierIT, 7× ProcurementIT (incl. a real two-thread race on
  one idempotency key → exactly one row). Full suite 38/38 green.
- Remote: `feature/supplier-management` + `feature/procurement` pushed and
  merged with `--no-ff`; `main` green.

### Phase 4 - Money governance (merged)
- Approval slice 1: V5 (`approval_decisions` immutable + `approval_delegations`
  bounded/revocable); `RequestDecisionPort` locks the request `FOR UPDATE` and
  flips status in the same transaction — concurrent deciders serialize, one wins.
- Approval slice 2: V6 (lanes by amount range, ordered steps, per-request
  assignments with due dates); only the step approver or a delegate may decide;
  overdue steps escalate lazily on access + hourly scheduler backstop.
- Budget: V7 (pots per tenant month + holds); approving reserves the total in
  the same tx (pot rows locked id-ordered, overspend 409, currency checked);
  cancelling an approved request releases; no pot means no governance.
- Notifications: V8 (inbox rows); first real `DomainEvent` consumers —
  `PurchaseRequestSubmitted/Decided` publish from submit/decide, listener runs
  AFTER_COMMIT in a fresh tx (never rolls back business work); skeleton mail.
- Cancel now accepts APPROVED (releases the hold); request snapshot on the
  decision port carries requester + total + currency for reservations/notify.
- Tests: 16× ApprovalIT, 10× BudgetIT, 6× NotificationIT (matrices, races,
  expiry, cross-tenant throughout). Full gate 70/70 green (60 IT + 10 unit/arch).
- Typegen regenerated; frontend build + Vitest + Playwright green.

### Phase 5 - Payables (merged)
- Orders: V9 (`purchase_orders` with unique request link + mandatory
  supplier, `purchase_order_items` snapshotted with received tracking).
  Creation from APPROVED only; send flips the request ORDERED in the same
  tx; receipt accumulates per line to RECEIVED; supplier delete consults the
  explicit order reference guard (409).
- Invoicing: V10 (invoices with per-tenant unique numbers, lines by
  order-line id, payments). Booking locks the order row; cumulative
  invoiced per line never exceeds ordered (409); payments walk
  UNPAID → PARTIAL → PAID with overpay rejected; GET carries the
  ordered/received/invoiced match.
- Audit: V11 (`audit_events`, append-only). `AuditTrailLogged` events from
  decide, order transitions, invoice create/pay, budget create/delete;
  persisted AFTER_COMMIT in a fresh tx wrapped in catch-and-log — audit
  failure never fails business work. Reads are `audit:read` admin-only.
- Cancel now also accepts APPROVED requests (releases the budget hold).
- Tests: 8× OrderIT, 7× InvoiceIT, 5× AuditIT (approved-only, snapshot
  fidelity, races, 3-way match, payment walk, admin-only reads,
  cross-tenant throughout). Full gate 90/90 green (80 IT + 10 unit/arch).
- Typegen regenerated; frontend build + Vitest + Playwright green.

- Tests: 5× AnalyticsIT, 6× AiIT + 2 unit, 2× MetricsIT (+4 arch rules).
  Full gate 107/107 green (93 IT + 14 unit/arch) with floors holding.
- Typegen regenerated; frontend build + Vitest + Playwright green.

### Frontend auth (merged via #5)
- Angular Material v21 (decision recorded 2026-10-09) + animations.
- Login/register screens (reactive forms, ambiguous-tenant and conflict
  states), session dashboard (user/tenant/roles + sign-out).
- `AuthService` (signals, localStorage session, single-flight refresh),
  401 interceptor with one retry, guard with session restore.
- Tests: 4× Vitest (token helpers) + 4× Playwright (guard redirect,
  validation, backend-down error, register navigation). Build green.

### Phase 7 - Frontend foundation + suppliers slice (merged via #8)
- Design system from the stitch reference: navy/blue/teal/canvas tokens,
  Inter (self-hosted), status pills, dense tables, shared header/empty/
  error/confirm components, central Lucide catalog.
- Authenticated shell: navy rail (dashboard + suppliers only — no stubs),
  breadcrumbs, notification inbox entry (unread badge, mark-read), user menu,
  tenant footer; drawer overlays closed on handsets, tables scroll at 360px.
- Auth per contract: body-token refresh (no cookie transport exists —
  verified zero Set-Cookie in backend), JWT authorities drive `hasAuthority`
  hints, backend stays the enforcer.
- Suppliers vertical slice: server-filtered list (client sort/page — the
  contract returns full arrays), dossier with contacts (primary rule
  server-side), categories + inline catalog create, scorecards; write UI
  gated on `supplier:write`; 403/404/conflict states everywhere.
- Backend additions (required, minimal): env-gated CORS config (dev origin
  only) + OPTIONS permitAll for preflights; fixed dead dev fileReplacements.
- Tests: 17× Vitest, 6× Playwright in CI; live browser pass against real
  backend (login → list → dossier, mobile 360px, Stitch directory) with
  screenshots. Backend `verify` still 107/107 green after the CORS change.

### Phase 8 - Procurement workflows end to end (merged via #10)
- Requests: directory (server status filter + chips, client search/sort/page),
  dossier with items, lifecycle actions, approve/reject with comments,
  decision + lane + budget-context + history cards.
- Approval inbox: pending + recently decided with verdicts; no actions on
  decided rows.
- Orders: directory + fulfillment dossier (send/receive/close/cancel by
  status), create from approved requests, originating-request links.
- Invoices: directory + 3-way-match dossier, booking against sent orders,
  payments to PAID with overpay rejected.
- Admin: tenant rename, departments, memberships, users with roles at
  creation (no role-update endpoint exists — stated, not simulated).
- Audit: filterable read-only trail with expandable before/after payloads.
- Tests: 19× Vitest, 8× Playwright in CI; full procure-to-pay journey
  verified live in Chromium with screenshots (register → paid + admin/audit).
  Backend `verify` untouched and green (107/107).

## In progress

- Phase 12 review (this pass) on `feature/frontend-operations`.
- Phase 1 hardening attack (2026-10-11, commits 65cb7ff..798e434, all
  pushed): auth throttling (per-account 10/min + per-IP budgets, 429s,
  live-probed), scheduler tenant scoping (+ regression test, proven red),
  V14 auth_throttle ledger, V15 hot-path indexes + invoice-line FK,
  invoice/order race tests, suspend/reactivate + role-update endpoints
  (audited, self-change refused, refresh locked out) with AccountIT
  16→19, AI monthly token cap + provider retry/429 mapping (+7 tests).
  Full `./mvnw -B verify` green (123 IT + unit/arch, floors met);
  frontend build + 28 Vitest + 19 e2e green;   container rebuilt, throttle
  and profile live-probed. Two lessons: throttle records need
  REQUIRES_NEW (rollback erases them), and conditional beans escape the
  suite (Groq two-constructor crash caught only by container boot —
  fixed with @Autowired).
- Architecture stages B–G (2026-10-11, Stage A assessment committed
  first): throttle ledgers unified (V16 drops the reset table),
  `ArchitectureGatesTest` (foreign-infra ban + per-handler auth),
  `AuthorizationMatrixIT` (10 routes × member/admin/anonymous),
  budget GROUP BY rewrite (BudgetIT + ApprovalIT race green), axe gate
  on 5 pages (fixed a real critical chip-role violation), Firefox
  matrix, ADR-010 (outbox deferred with triggers). Full `verify` green
  (126 IT + unit/arch, floors met); frontend 48 e2e across both
  browsers. Commits 9069db8, 146b98f, d4bdb3d, fbe2483, all pushed.
- Deferred-item attack (2026-10-11): N+1 bulk-fetch rewrites (invoice
  booking/stats, order receive/stats, lane matching, categories,
  primary clearing — suites incl. races green), paged audit + inbox
  slice (shared Paged envelope, server MatPaginators, api-types
  regenerated, e2e doubles updated), takeUntilDestroyed on all 14
  form subscriptions, conditional-bean structural gate + AI-enabled
  boot slice (caught FakeAiProvider breaking AI-on wiring),
  backend-ci api-contract diff job. Full `verify` 129 IT green;
  frontend build + 28 Vitest + 48 e2e green; containers rebuilt,
  envelopes + throttle live-probed, notifications paginator
  screenshotted. One parallel-load login flake seen twice in
  full-matrix runs (never in isolation or CI-with-retries); a11y
  helper timeout widened to 15s.
- Enterprise readiness audit (read-only, 2026-10-10): 9-file package in
  `docs/enterprise-readiness/` (executive summary, feature matrix,
  security, architecture/data, UX, testing, DevOps, roadmap, release
  checklist). Verdict: strong honest MVP, not yet enterprise-complete;
  top gaps are login throttling, open slug join, no pagination, unwired
  ops/backup. Gates re-run green for the audit (115 IT + 16 unit/arch,
  28 Vitest, 19 e2e).
- Main has merged PR #12 (account) and PR #13 (hardening) on GitHub;
  this branch just integrated origin/main, so the account endpoints
  (GET/PATCH /users/me, change-password, forgot/reset) and the hardening
  pass are now in this line. Local `feature/account-management` and
  `feature/hardening-pass` branches are stale.
- Account management backend (merged to main as #12): profile edits,
  password changes, email-link reset via Brevo (16× AccountIT).
- Security hardening (merged to main as #13): HSTS + frame-deny,
  explicit inbox auth, audit redaction + unit test.
- Frontend line (`feature/frontend-operations`): design system, emerald
  re-theme, governance pages, workspace, copilot, account settings UI,
  Phase 10–11 work, plus the #12/#13 integration above.
- Design-system consolidation (committed 2ad157b on `feature/frontend-operations`,
  2026-10-10): every page migrated onto shared `pf-*` primitives in
  `styles.scss` (sr-only, loading, columns, card-head, panel, list, rows,
  row-link, muted, meter, head-row, stat-pill, form-row, notice, chips,
  count, table-scroll, dialog rhythm); 10 dead stylesheets deleted
  (admin-cards, workspace, order/invoice lists, budget detail, 5 dialog
  sheets); raw px/gap values mapped to tokens; approval inbox rebuilt on
  `pf-table-card`. Verified: `npm run build` + 28 Vitest + 19 Playwright
  green, screenshots dashboard/suppliers/users/390px in Temp.
- Path-var 400 fix (on `feature/frontend-operations`, 2026-10-10): visiting
  Account Settings fired `GET /api/v1/users/me` (PR #12 endpoint, not yet
  in this line) → matched `/users/{id}` → UUID conversion of `"me"` threw
  `MethodArgumentTypeMismatchException` → no handler → 500 + stack trace.
  Fixed with an explicit 400 (`INVALID_PATH_VARIABLE`) in
  `RestExceptionHandler` + `InvalidPathVariableIT` (red before: 500 on
  /users/me and /suppliers/not-a-uuid; green after). Obsolete as a
  Settings symptom now that #12 is integrated — kept as contract armor
  for every UUID route. Full `./mvnw -B verify` green (99 IT + 14
  unit/arch, coverage floors met); container rebuilt, live re-probe
  answered 400 with no stack in logs.

## Next up

1. Publish the portfolio/CV brief externally and record the five-minute
   live demo; the repository package and Jira are complete.
2. Live Groq and Brevo proof need real keys and a validated sender; the
   app behaves correctly while both are disabled (503 per AI use case,
   log-mode mail). Both mail paths share `MAIL_PROVIDER`.
3. Run the full-stack restore/rollback drill on target hardware; the local
   tag-switch and GPG drills are already green.
4. Zoneless Angular remains the target after the measured OnPush step;
   revisit once the zoneless test story is stable.
5. Rerun k6 against a live stack before publishing any throughput numbers;
   one local read-mix run exists (p95 20.5 ms, 0/2322 failures), but it
   predates the resilience changes and is not a capacity claim.
6. Recapture `docs/screens/` from the current UI; most committed captures
   predate the late-November and December visual passes.

## Known limitations (carried, not hidden)

- Email delivery is unverified live; the reset flow is proven via mocks +
  log-mode. Account and notification mail now share the SMTP adapter when
  `MAIL_PROVIDER=smtp`; the default `log` sink skips delivery.
- The audit trail is now a transactional outbox with retry and alerting;
  an undelivered row remains visible to operators rather than dropping.
- All-time analytics uses header-only projections and DB-side grouped
  sums; no order or invoice entity set loads on the aggregate path.
- Primary directories and inbox/audit are paged; secondary admin lists are
  capped at write time (100 invites/delegations, 50 lanes, 20 steps).
- Per-IP auth throttling relies on the trusted edge overwriting
  X-Forwarded-For and the backend staying unpublished; keep that invariant
  when changing topology. Per-account login limits remain independent.
- AI runs live only with a Groq key; disabled mode answers 503 per use case.
- Frontend initial bundle ~426 kB raw / ~114 kB transfer, with feature
  chunks lazy-loaded and the dashboard chart deferred.
- Dev-server discipline: kill by PORT (netstat→PID), never by cmdline
  substring; check `NG_EXIT`/`$LASTEXITCODE` immediately, never via a pipe.

## Architecture decisions (supplementing docs/decisions)

- Hibernate infers no JDBC type for null parameters: optional enum/string
  filters must branch to dedicated queries (never `IS NULL OR` with null
  params), and blanks normalize to `""` before `LIKE`.
- Idempotency races: the loser's transaction is poisoned, so creation is
  orchestrated outside a transaction (pre-check → isolated REQUIRES_NEW
  insert → reload-as-replay).

- Angular 21 (not 22): CLI 22 requires Node ≥24.15, machine has 24.14.
- Spring Boot 4.2.1 on Java 25 LTS; Flyway 12.4.0 with
  `spring-boot-starter-flyway` and the separate
  `flyway-database-postgresql` artifact.
- Standard Apache Maven Wrapper 3.3.4 (distribution 3.10.3); it needs
  `JAVA_HOME` on Windows.
- Testcontainers 2: each IT class owns its static container (inherited
  shared containers die between classes).
- `@ServiceConnection` over `jdbc:tc` URLs; failsafe runs `*IT`.
- Cross-module entity association by id (`getReference`), ports exchange
  primitives (rule recorded in `modular-monolith.md`).
- Domain events: publishers use `ApplicationEventPublisher`; notifications
  consume `@TransactionalEventListener(AFTER_COMMIT)` + `REQUIRES_NEW` so a
  mail/inbox failure never rolls back business work. Audit enqueues in the
  producer transaction and relays through the outbox (ADR-014).
- Budget governance is opt-in per period: a month with no pot holds nothing,
  so pre-budget approval tests keep passing unchanged.

## Open questions

- Component library: **decided 2026-10-09 — Angular Material v21** (tables,
  a11y, speed for the data-dense back office; themed to pass the anti-slop
  gates). Unblocks `frontend-auth` and all feature screens.
- Refresh transport: **decided 2026-11-29 - body token in localStorage**
  for the SPA and future mobile client; HttpOnly cookie deferred until a
  real edge or BFF exists (ADR-013).
- OAuth2/social login: out of scope until a customer asks.
- Cloud provider + state backend for Terraform (DevOps epic).
- Coverage floors: enforced (`pom.xml`: line 0.70 / branch 0.40 fail the build).
