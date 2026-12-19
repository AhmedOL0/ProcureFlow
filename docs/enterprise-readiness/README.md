# Enterprise readiness baseline

> **Historical baseline, not current state.** This folder is the Stage A
> audit from 2026-10-10/11, before the remediation work. Findings such as
> open registration, missing throttles, unbounded lists and missing
> account controls were fixed later. Read
> [`../audit/remediation-report.md`](../audit/remediation-report.md) for
> the finding-to-fix record and the [repository README](../../README.md)
> for current capabilities and counts.

| Document | Scope |
|---|---|
| [`00-executive-summary.md`](00-executive-summary.md) | Verdict, strongest capabilities and the original gap list. |
| [`01-feature-completeness-matrix.md`](01-feature-completeness-matrix.md) | Feature-by-feature status with risk and priority. |
| [`02-security-and-tenant-isolation.md`](02-security-and-tenant-isolation.md) | Original security and isolation review. |
| [`03-architecture-and-data-integrity.md`](03-architecture-and-data-integrity.md) | Module boundaries, money paths and data integrity. |
| [`04-ux-and-frontend-quality.md`](04-ux-and-frontend-quality.md) | Frontend states, accessibility and journeys. |
| [`05-testing-and-quality-engineering.md`](05-testing-and-quality-engineering.md) | Test pyramid and coverage at audit time. |
| [`06-devops-and-operational-readiness.md`](06-devops-and-operational-readiness.md) | CI, topology, observability and backups. |
| [`07-enterprise-feature-roadmap.md`](07-enterprise-feature-roadmap.md) | Features deferred beyond the portfolio scope. |
| [`08-release-readiness-checklist.md`](08-release-readiness-checklist.md) | Demo, test-environment and first-tenant gates. |

The audit numbers (115 integration tests, 19 Playwright journeys, no
throttling) describe the October baseline. Current main carries 248
integration tests, 150 unit/ArchUnit tests, 85 Vitest tests and 121
Playwright runs. Do not quote the baseline as the shipped state.
