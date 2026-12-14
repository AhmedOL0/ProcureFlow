# ProcureFlow — Architecture

Deep reference: `docs/architecture/` (overview, modular-monolith,
multi-tenancy, security) and `docs/decisions/ADR-001..015`.

## System structure

```
ProcureFlow/
├── backend/     Spring Boot 4.1 (Java 25), modular monolith, /api/v1
├── frontend/    Angular 21 SPA (Signals, lazy features), port 4200
├── infrastructure/  docker compose, monitoring, terraform skeleton
├── docs/        architecture, ADRs, api, testing, security, diagrams, PM
├── .github/workflows/  backend-ci, frontend-ci, security
└── context/     this Six-File system
```

## Backend modules and boundaries

Twelve modules under `com.procureflow.<module>/{domain,application,
infrastructure,api}`: identity, organization, supplier, procurement,
approval, budget, purchaseorder, invoice, notification, audit, analytics,
ai — plus `shared/{kernel,multitenancy,web}`.

Dependency policy (ArchUnit-enforced in CI):
1. `api` → `application`/`domain` only. Never `infrastructure`.
2. `application` → own `infrastructure` repos + cross-module ports only.
3. `domain` → `shared.kernel` only. No Spring imports.
4. Cross-module contact via application ports exchanging ids/DTOs; entity
   association across modules by id (`getReference`), never by loading
   foreign aggregates. `Membership → User` is the reference example.
5. `shared` never depends on a business module. `analytics` is read-only.
   `notification`/`audit` consume domain events; nothing calls them
   synchronously for business work. Audit writes an outbox row inside the
   producer's transaction; a relay owns delivery to the trail.

## Storage and messaging

- PostgreSQL 16 is the only source of truth. UUID PKs, `timestamptz`,
  Flyway `V<n>` migrations (append-only), `ddl-auto=validate` everywhere.
  Boot 4 needs `spring-boot-starter-flyway` plus the separate
  `flyway-database-postgresql` artifact.
- No broker, no cache tier: domain events stay in-process Spring events
  (ADR-010), throttles are DB-backed. Redis/RabbitMQ were removed
  2026-10-14 — zero code ever touched either; reintroduce only with a
  measured hot path (cache) or a second deployable consumer (broker).
- MongoDB 8 holds AI extraction history only (derived, versioned, 90-day
  TTL); PG stays authoritative for tenants, money, approvals and audit.
- Money-moving code locks rows (`SELECT ... FOR UPDATE`) inside one
  transaction and carries a concurrency test. No distributed transactions.
- The audit outbox is the one deliberate exception to in-process event
  fan-out: the row is written with the business change, then relayed in
  its own transaction with immediate after-commit delivery, exponential
  backoff, and Prometheus alerts on failures or backlog age.

## Security invariants

- JWT access (15 min, HS512, ≥64-char secret refused at boot) + opaque
  single-use refresh tokens (SHA-256 at rest, reuse revokes the chain).
- Four-eyes approvals: the requester can never decide their own request,
  regardless of role, delegation or workflow assignment.
- RBAC permission codes as authorities; `@PreAuthorize` on endpoints;
  tenant check before permission check; cross-tenant reads answer 404,
  never 403.
- `TenantContext` is set post-authorization and always cleared in
  `finally` (leaked tenants across pooled threads = data incident).
- BCrypt-12 passwords. Secrets via env only (`.env` git-ignored).

## AI invariants

- Angular never calls Groq and never holds keys. Flow: Angular → Spring
  Boot → `ai` module (prompts, validation, auth, usage metering) → Groq.
- `GroqAiProvider` is live (`openai/gpt-oss-120b`); the module stays safe
  without credentials (`AI_ENABLED=false` → 503 per use case).

## Observability

Actuator exposes `health/info/prometheus`; Prometheus scrape + Grafana
provisioning live in `infrastructure/monitoring/`. Domain counters
(requests, approvals) and AI usage metrics arrive with their features.
