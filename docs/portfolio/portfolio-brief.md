# Portfolio and CV brief

Verified against `main` at `f134bb7` on 2026-12-27 (counts), with the
2026-12-17 run record at `70d5e50` retained below. The `v0.1.0` tag remains the
release candidate; main carries the post-tag hardening and the Java 25 /
Spring Boot 4.2.1 migration. Update the numbers with the release note and
CI evidence, never from memory.

## One-line pitch

ProcureFlow is a multi-tenant procure-to-pay SaaS: Angular 21 SPA,
Spring Boot 4.2.1 / Java 25 LTS modular monolith, PostgreSQL, MongoDB for
derived AI history, and a Groq copilot behind a validated provider port.

## What is real

- Full flow: request -> approval -> budget reservation -> order -> goods
  receipt -> invoice -> payment, with a 15-minute JWT and rotating
  refresh tokens.
- 250 integration tests on real PostgreSQL 16 via Testcontainers, 187 unit/ArchUnit tests, 85 Vitest tests, 121 Playwright runs (functional,
  axe on Chromium, mobile 390x844, reflow and text spacing), a targeted
  PIT mutation run at 99% killed, and a populated-database upgrade test
  from the v0.1.0 tag schema (V22) to the current head (V23).
- Concurrency is proven, not asserted: 18 two-thread race tests across 12
  IT classes pin one-winner approval verdicts, a single budget hold,
  create-versus-cancel, over-receive and over-pay, refresh-token reuse, the
  last AI quota slot and duplicate uniqueness conflicts (for example
  `ApprovalIT.concurrentDecisionsYieldOneVerdict`,
  `BudgetIT.concurrentApprovalsOnLimitedBudgetYieldOneHold`,
  `OrderIT.createAndCancelRaceNeverCreatesAnOrderOnCancelledRequest`).
- Tenant isolation, four-eyes approval, idempotent money mutations,
  append-only audit trail through a transactional outbox, per-tenant AI
  quota.
- Demo seed coverage for every screen, pinned by `DemoSeederIT` so the
  walkthrough cannot rot silently.
- Operational shape: production compose overlay, TLS edge, WAL/PITR
  drill, authenticated encrypted dumps, Alertmanager rules and runbooks,
  digest-pinned images, Dependabot, SBOM, Trivy.

## Choices worth explaining in an interview

- Modular monolith with ArchUnit-enforced boundaries over premature
  microservices; cross-module contact through ports and ids.
- Server-side totals and money as integer minor units; the UI never
  aggregates what it did not fetch.
- Tenant check before permission check, so cross-tenant answers 404.
- Idempotency as a database constraint plus a replay path, not a cache.
- Draft privacy and audit redaction as product rules, not afterthoughts.
- Honest operations: no cloud apply, no fabricated RPO/RTO, no
  blackhole alerts presented as on-call coverage.

## Failure modes

What fails, what the user sees, what recovers it. Each row is backed by the
code or test named in the last column; nothing here is aspirational.

| What fails | What the user sees | What recovers it |
| --- | --- | --- |
| AI provider down, slow or erroring | Copilot shows an error state | 5 s connect and 30 s read timeouts, retry on retryable statuses, then a mapped provider error (`GroqAiProvider`, copilot failure journey in `journeys.spec.ts`) |
| AI disabled or monthly quota spent | 503 `AI_DISABLED` or 429 `AI_QUOTA_EXCEEDED` in the shared error envelope | Configuration, or the next quota period; the atomic reservation is proven by `AiQuotaIT` |
| Notification mail down | The in-app notification still arrives; mail is best effort after commit | `MAIL_PROVIDER=log` is the default; there is no mail retry queue by design (`NotificationListener`) |
| Audit outbox delivery fails | Nothing visible; the audit trail lags | Exponential backoff capped at 1 h, failure and oldest-age alerts, and a documented runbook; rows are never dropped automatically ([ADR-016](../decisions/ADR-016-audit-outbox-dead-letter.md)) |
| Database unreachable | Requests fail with the shared `INTERNAL_ERROR` envelope; health reports DOWN | Hikari 3 s connection timeout and 30 s socket timeout fail fast instead of pinning request threads |

Redis is not part of this stack (removed 2026-10-14 when no code used it), so
no cache degradation claim is made either way.

## Links

- Code: https://github.com/AhmedOL0/ProcureFlow
- Demo script: `docs/demo.md`
- Audit report: `docs/audit/remediation-report.md`
- Release runbook: `docs/operations/release-runbook.md`

## CV lines

- Designed and shipped a multi-tenant B2B procurement platform on Java
  25 LTS / Spring Boot 4.1 and Angular 21, with 250 integration tests and
  real-database concurrency coverage.
- Hardened correctness: request-order race locking, per-step delegation,
  idempotent payments/receipts, tenant-scoped idempotency keys and
  actionable uniqueness conflicts.
- Built the operational baseline: Docker/Terraform validation in CI,
  digest-pinned images, Dependabot/SBOM/Trivy gates, Alertmanager rules,
  authenticated backups with WAL/PITR runbooks.
