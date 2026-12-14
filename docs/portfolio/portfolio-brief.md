# Portfolio and CV brief

Verified against `main` on 2026-12-13. The `v0.1.0` tag remains the
release candidate; main carries the post-tag hardening and the Java 25 /
Spring Boot 4.1 migration. Update the numbers with the release note and
CI evidence, never from memory.

## One-line pitch

ProcureFlow is a multi-tenant procure-to-pay SaaS: Angular 21 SPA,
Spring Boot 4.1 / Java 25 LTS modular monolith, PostgreSQL, MongoDB for
derived AI history, and a Groq copilot behind a validated provider port.

## What is real

- Full flow: request -> approval -> budget reservation -> order -> goods
  receipt -> invoice -> payment, with a 15-minute JWT and rotating
  refresh tokens.
- 247 integration tests on real PostgreSQL 16 via Testcontainers, 90
  unit/ArchUnit tests, 85 Vitest tests, 117 Playwright runs (functional,
  axe on Chromium, mobile 390x844).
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

## Links

- Code: https://github.com/AhmedOL0/ProcureFlow
- Demo script: `docs/demo.md`
- Audit report: `docs/audit/remediation-report.md`
- Release runbook: `docs/operations/release-runbook.md`

## CV lines

- Designed and shipped a multi-tenant B2B procurement platform on Java
  25 LTS / Spring Boot 4.1 and Angular 21, with 247 integration tests and
  real-database concurrency coverage.
- Hardened correctness: request-order race locking, per-step delegation,
  idempotent payments/receipts, tenant-scoped idempotency keys and
  actionable uniqueness conflicts.
- Built the operational baseline: Docker/Terraform validation in CI,
  digest-pinned images, Dependabot/SBOM/Trivy gates, Alertmanager rules,
  authenticated backups with WAL/PITR runbooks.
