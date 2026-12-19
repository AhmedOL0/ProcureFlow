# ProcureFlow documentation map

Start with the repository [README](../README.md) for the product summary,
status and local setup. This page indexes the deeper documentation and
says which documents are current and which are historical records.

## Product and delivery

| Document | What it covers |
|---|---|
| [`demo.md`](demo.md) | Five-minute walkthrough over the seeded demo workspace, plus the reset and rotation procedure. |
| [`../CHANGELOG.md`](../CHANGELOG.md) | Unreleased hardening and the `v0.1.0` release-candidate scope. |
| [`project-management/`](project-management/) | Epics, initial backlog and the phased sprint plan. |
| [`portfolio/portfolio-brief.md`](portfolio/portfolio-brief.md) | Verified pitch, talking points and CV lines. |
| [`audit/case-study-facts.md`](audit/case-study-facts.md) | Every public claim paired with its repository or CI evidence. |

## Architecture and design

| Document | What it covers |
|---|---|
| [`architecture/overview.md`](architecture/overview.md) | System context, principles and module map. |
| [`engineering/project-orientation.md`](engineering/project-orientation.md) | Foundation Layer: module map, stack, conventions, domain vocabulary and anti-patterns. |
| [`architecture/modular-monolith.md`](architecture/modular-monolith.md) | Module boundaries and the ArchUnit rules. |
| [`architecture/multi-tenancy.md`](architecture/multi-tenancy.md) | Tenant isolation strategy and the 404 rule. |
| [`architecture/security.md`](architecture/security.md) | Authentication, authorisation and the role matrix. |
| [`architecture/polyglot-mongodb.md`](architecture/polyglot-mongodb.md) | Why MongoDB exists and what it stores. |
| [`decisions/`](decisions/) | ADR-001 through ADR-016, including the transactional audit outbox, its dead-letter policy and the Java 25 / Spring Boot 4.1 migration. |
| [`diagrams/architecture.mmd`](diagrams/architecture.mmd) | Mermaid source for the deployment and module diagram. |

## Contracts and security

| Document | What it covers |
|---|---|
| [`api/README.md`](api/README.md) | The HTTP contract, error envelope and pagination rules. |
| [`security/secrets.md`](security/secrets.md) | Secret inventory, rotation and the no-secret-in-git rule. |
| [`../infrastructure/monitoring/README.md`](../infrastructure/monitoring/README.md) | Prometheus, Grafana, Loki and alert runbooks. |
| [`../infrastructure/prod/README.md`](../infrastructure/prod/README.md) | Production-shape topology, backups and PITR drills. |

## Quality

| Document | What it covers |
|---|---|
| [`testing/strategy.md`](testing/strategy.md) | Test pyramid, gates and the current suite sizes. |
| [`qa/qa-project-context.md`](qa/qa-project-context.md) | QA context: product journeys, stack, environments, quality goals, risks and unknowns. |
| [`qa/risk-matrix.md`](qa/risk-matrix.md) | Approved risk matrix, failure-mode analysis and risk-to-coverage allocation. |
| [`qa/test-strategy.md`](qa/test-strategy.md) | Approved risk-based test strategy, KPI table and tool rationale. |
| [`qa/test-cases.md`](qa/test-cases.md) | Requirements decomposition, structured cases, historical-bug completion and Stage 4 review. |
| [`qa/automation-plan.md`](qa/automation-plan.md) | Automation selection, CI stages, assertion and determinism plan. |
| [`qa/test-data-plan.md`](qa/test-data-plan.md) | Synthetic data rules, fixtures, isolation and cleanup approach. |
| [`qa/self-critique.md`](qa/self-critique.md) | QA quality gate critique with anti-pattern audit and quantitative checks. |
| [`qa/release-readiness-v0.1.0.md`](qa/release-readiness-v0.1.0.md) | Release readiness evidence, critical smoke, known issues and NO-GO decision record. |
| [`audit/remediation-report.md`](audit/remediation-report.md) | Every audit finding, its fix and the regression gate. |
| [`audit/skill-pass-2026-12-14.md`](audit/skill-pass-2026-12-14.md) | Design-craft and engineering-craft pass: findings, fixes, gate verdicts and unverified limits. |
| [`audit/qa-craft-pass-2026-12-16.md`](audit/qa-craft-pass-2026-12-16.md) | QA-craft audit and remediation pass: findings, fixes, gates G0 to G6 and honest release limits. |
| [`enterprise-readiness/`](enterprise-readiness/) | Stage A baseline from October 2026. Historical: read the remediation report for current state. |

## Operations and release

| Document | What it covers |
|---|---|
| [`operations/release-runbook.md`](operations/release-runbook.md) | Versioning, deploy and rollback. |
| [`operations/release-checklist.md`](operations/release-checklist.md) | The unsigned release gate. |
| [`operations/dependency-upgrades.md`](operations/dependency-upgrades.md) | Pinned versions and the planned-migration policy. |
| [`operations/demo-archive.md`](operations/demo-archive.md) | Tag, archive contents and the SHA-256 record. |
| [`operations/demo-rehearsal.md`](operations/demo-rehearsal.md) | The manual demo rehearsal checklist. |

## Visual assets

`docs/screens/` holds the captures used by the README and the demo script.
The EN captures are produced by `frontend/scripts/capture-docs.mjs`
against the seeded demo workspace; the French captures are produced by
`frontend/scripts/capture-fr.mjs` against deterministic API doubles.
Screenshots are documentation, not a substitute for running the stack.

## Status language

The project is a **release candidate**, not a production release. The
`v0.1.0` tag is annotated as a release candidate and the release
checklist is unsigned. Current main has completed post-tag hardening and
the Java 25 LTS / Spring Boot 4.1 migration, but it is not a new release
candidate and not a signed release. Documentation must keep that
distinction.
