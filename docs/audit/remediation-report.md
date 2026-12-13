# Audit remediation report

Date: 2026-11-29. Scope: the full repository at the `v0.1.0` reference
release, including backend, frontend, infrastructure and documentation.
This report contains no secrets or tenant data.

## How to read it

Every finding is mapped to the Jira epic and tickets, the pull request
that fixed it, and the gate that prevents regression. Severity is the
audit's original scale: P0 blocks release, P1 is a serious correctness or
security gap, P2 is a quality or operational gap.

## Delivered phases

| Phase | Findings | Jira | PR | Status |
|---|---|---|---|---|
| P0 backend correctness | error envelope gaps, unsafe limits, tenant and auth edge cases | epic 14 / SCRUM-61 to 70 | #46 | merged |
| P0 frontend and production shape | session handling, CSP, non-root images, production compose | epic 14 / SCRUM-71 to 80 | #47 | merged |
| P1 API | 405/415/409 handlers, DTO bounds, currency and export safety | epic 15 / SCRUM-81 to 86 | #48 | merged |
| P1 frontend | money units, action errors, destructive confirmations, i18n | epic 15 / SCRUM-85 and 86 | #49 | merged |
| Resilience and performance | remote calls outside transactions, atomic AI quota, N+1 reads, throttles, DB timeouts | epic 16 / SCRUM-87 to 92 | #50 | merged |
| UX stability | request currency, inline failures, dialog units, destructive flows, plural and role labels | epic 17 / SCRUM-93 to 96 | #51 | merged |
| Accessibility and performance | 22-page axe sweep, mobile overflow, route focus, keyboard chart drills, Intl cache, OnPush, deferred ECharts | epic 17 / SCRUM-97 and 98 | #52 | merged |
| Final UX | admin guard, list totals, supplier batch summaries, approval decision batch, Copilot state, returnUrl, runtime config, pickers beyond 100 | epic 17 / SCRUM-119 to 124, 132, 133 | #53 | merged |
| Correctness P2 | order/cancel lock, delegation scope, payment/receipt idempotency, key scope, audit mutations, uniqueness 409, draft privacy, throttle index, refresh transport | epic 20 / SCRUM-110 to 118 | #54 | merged |
| Operations and documentation | CI Docker/CI hardening, Alertmanager, retention, backups/PITR, Dependabot/SBOM, release runbook, docs and portfolio | epics 18 and 19 | #55 | merged |

## Findings and fixes

### P0 - release blockers

- **Unhandled HTTP faults and stack traces.** Malformed JSON, missing
  headers, method/media mismatches and path-type mismatches now answer the
  shared `ApiError` envelope (400/405/415) with `traceId`; no stack trace
  reaches a client. Evidence: `InvalidPathVariableIT`,
  `RestExceptionHandlerTest`.
- **Tenant isolation edge cases.** Cross-tenant reads and writes answer
  404 before permission checks; membership and invite paths are covered.
  Evidence: `TenantIsolationIT`, `AuthorizationMatrixIT`.
- **Production images and headers.** Backend and frontend images run
  non-root, the frontend serves CSP/nosniff/frame-deny, and the
  production-shape overlay publishes only the TLS edge. Evidence:
  `frontend/nginx.conf`, `infrastructure/prod/`, `security.yml`.

### P1 - correctness, security and API contract

- **Request money in mixed currencies.** The contract exposes the request
  currency and every screen formats with it; mixed-currency aggregates
  are split, never merged. Evidence: `SupplierIT`, frontend e2e currency
  journeys.
- **Error surface.** Action failures no longer replace loaded data; 409s
  render inline with a retry path. Evidence: `actionFailure` pattern and
  e2e journeys.
- **API limits and exports.** DTOs mirror column limits, money caps and
  page size bounds; xlsx exports guard formula injection and row count.
  Evidence: `DocumentExportIT`, `RestExceptionHandlerTest`.
- **Idempotency and concurrency.** Request creation replays on one key;
  duplicate decisions, over-receipts and overpayments are rejected under
  real two-thread races. Evidence: `ProcurementIT`, `OrderIT`,
  `InvoiceIT`, `ApprovalIT`.

### P2 - resilience, UX, accessibility and operations

- **Remote work inside transactions.** AI/SMTP calls moved outside the
  transaction, the AI quota reserves atomically, and batch reads remove
  N+1 paths. Evidence: `AiQuotaIT`, `SupplierIT`, `ApprovalIT`,
  `InvoiceIT`.
- **UX and accessibility.** 22 pages pass axe on Chromium; mobile
  390x844 has no document overflow; route focus lands in main; charts
  expose keyboard drills. Evidence: `a11y.spec.ts`, `mobile.spec.ts`,
  `journeys.spec.ts`.
- **Final UX gaps.** Admin routes are guarded, list counters follow the
  loaded page, supplier rows load in one batch, approval decisions load
  in one batch, Copilot state is per mode, returnUrl is same-origin,
  detail pages react to route params, and the API base is runtime config.
  Evidence: `ApprovalIT`, `SupplierIT`, `TenantIsolationIT`, e2e
  `journeys.spec.ts`.
- **Correctness P2.** See the phase-specific details below. Evidence:
  `OrderIT`, `ApprovalIT`, `InvoiceIT`, `ProcurementIT`, `AuditIT`,
  `UniquenessConflictIT`, `DocumentExportIT`.
- **Operations.** Alerts, retention, authenticated backups, WAL pruning,
  digest pins, Dependabot, SBOM, Trivy misconfiguration, CI hygiene,
  release runbook and governance files are in this repository. The
  production overlay remains a local reference; no cloud apply exists.

## Correctness P2 details

| Ticket | Finding | Fix | Regression gate |
|---|---|---|---|
| SCRUM-110 | order could be created while the request was being cancelled | request row locked + APPROVED rechecked | `OrderIT` race |
| SCRUM-111 | a delegate could decide any approver's step | delegation scoped to delegator + step, delegator permission rechecked | `ApprovalIT` negatives |
| SCRUM-112 | retried payment/receipt double-booked | per-tenant `clientReference`, replay + cross-document 409 | `InvoiceIT`, `OrderIT` |
| SCRUM-113 | blank/oversized keys and tenant-only scope | validation + tenant/requester scope | `ProcurementIT` |
| SCRUM-114 | credential/admin/master-data mutations left no audit row | audit events for reset, password, invite, user, supplier, department | `AuditIT` |
| SCRUM-115 | unique races surfaced as generic conflicts | constraint-to-code 409 mapping + strict first registration | `UniquenessConflictIT` |
| SCRUM-116 | drafts were workspace-visible | requester + tenant admins only across list/get/PDF/xlsx | `ProcurementIT`, `DocumentExportIT` |
| SCRUM-117 | throttle purge scanned the ledger | `requested_at` index; AI usage already SQL-aggregated | `UniquenessConflictIT` index check |
| SCRUM-118 | security doc described a different refresh transport | ADR-013 + doc/code alignment | documentation review |

## Final gates (2026-11-29)

- Backend: 236 integration tests + 87 unit/ArchUnit, JaCoCo floors.
- Frontend: 80 Vitest, 116 Playwright runs, production build 0 warnings.
- Infrastructure: compose config (dev + prod), Terraform fmt/validate,
  Docker image builds, Checkstyle/Spotless, Prettier on changed files,
  Trivy filesystem + configuration, SPDX SBOM.
- Jira: epics 15, 16, 17 and 20 closed with per-ticket evidence.

## Current state (2026-12-08)

The numbers above are the release-time record. Main has since added the
transactional audit outbox (ADR-014), the SMTP notification transport,
analytics projections, the demo seed contract test and the UI hardening.
The backend also moved to Java 25 LTS and Spring Boot 4.1.3 (Spring
Framework 7, Security 7, Hibernate 7, Jackson 3, Flyway 12,
Testcontainers 2, JUnit 6). Current gates:

- Backend: 247 integration tests + 90 unit/ArchUnit, 90.6% line / 70.7%
  branch, JaCoCo floors met.
- Frontend: 85 Vitest, 116 Playwright runs, production build clean.
- Demo: `DemoSeederIT` pins every seeded surface so the walkthrough cannot
  drift silently.
- Docs: README, changelog, portfolio brief, case-study facts and archive
  record use the same release-candidate language and test counts.

## Residual risks, stated

- No cloud deployment or live on-call receiver: Alertmanager is
  blackhole until a real integration is configured.
- Email delivery still depends on Brevo credentials and sender
  validation; the flow is proven in log/mock mode.
- The k6 script is not a published throughput claim; run it against a
  real stack before quoting numbers.
- The production overlay must be restored on target hardware before
  promising its RTO/RPO.
