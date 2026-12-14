# Project Orientation (Foundation Layer)

- **Project / repository:** ProcureFlow, `C:\Users\AHMED\Desktop\Projects\ProcureFlow`
- **Last verified:** 2026-12-14
- **Maintainers / co-authors:** project owner and the OpenCode session agent
- **How this file is maintained:** update with any architecture, stack,
  convention or vocabulary change. The six files in `context/` remain the
  session entry point; this file is the engineering-craft orientation layer
  and points to them rather than replacing them.

## 1. Architecture & Folder Map

ProcureFlow is a multi-tenant B2B procure-to-pay system: purchase requests,
budget reservation, approval lanes, purchase orders, goods receipts, invoices,
suppliers, audit and analytics. One Spring Boot deployable serves every
tenant; one Angular SPA consumes `/api/v1`. PostgreSQL is the system of
record, MongoDB stores derived AI extraction history only.

| Area / module | Responsibility | Owns data? | Key paths | Notes |
|---|---|---|---|---|
| `identity` | Users, tenants, roles, authorities, JWT, refresh rotation, password reset, email verification | Yes: users, tenants, roles, refresh/reset/invite tokens | `backend/src/main/java/com/procureflow/identity/` | JWT-only; no server sessions |
| `organization` | Tenant context, departments, memberships, workspace settings | Yes: departments, memberships | `backend/src/main/java/com/procureflow/organization/` | Tenant filter populates `TenantContext` |
| `supplier` | Supplier directory, contacts, categories, scorecards, imports | Yes: suppliers and supplier data | `backend/src/main/java/com/procureflow/supplier/` | Tenant-scoped; import is all-or-nothing |
| `procurement` | Purchase requests, request items, draft lifecycle, exports | Yes: requests, items | `backend/src/main/java/com/procureflow/procurement/` | Draft visibility is requester plus tenant admins |
| `approval` | Approval lanes, steps, decisions, delegation, escalation | Yes: lanes, steps, decisions, delegations | `backend/src/main/java/com/procureflow/approval/` | Four-eyes rule; budget impact checked before commit |
| `budget` | Budget pots, periods, reservations, holds, ledger | Yes: budgets, reservations, holds | `backend/src/main/java/com/procureflow/budget/` | Money mutations lock rows |
| `purchaseorder` | Orders, order lines, receipts, supplier usage | Yes: orders, lines, receipts | `backend/src/main/java/com/procureflow/purchaseorder/` | `clientReference` replay per tenant |
| `invoice` | Invoices, match lines, payments | Yes: invoices, match, payments | `backend/src/main/java/com/procureflow/invoice/` | Three-way match; payment reference replay |
| `notification` | In-app inbox and mail transport | Yes: notifications | `backend/src/main/java/com/procureflow/notification/` | Mail provider `log` or `smtp` |
| `audit` | Append-only audit trail through an outbox relay | Yes: `audit_outbox`, `audit_events` | `backend/src/main/java/com/procureflow/audit/` | Producers write the outbox only |
| `analytics` | Server-computed spend, supplier and approval aggregates | No owned tables; reads module data through ports | `backend/src/main/java/com/procureflow/analytics/` | No client-side money aggregation |
| `ai` | AI provider port, prompts, metering, extraction history | MongoDB extraction history | `backend/src/main/java/com/procureflow/ai/` | Groq behind `AiProvider`; keys backend only |
| `shared` | ApiError envelope, tenant context, kernel, antiviral scanner | No business data | `backend/src/main/java/com/procureflow/shared/` | Must not depend on business modules |

Frontend: `frontend/src/app/{core,shared,layout,features}` with lazy feature
routes, standalone components, signals and Reactive Forms. API contract types
are generated into `frontend/src/lib/api-types.gen.ts`. Docs live in `docs/`,
session context in `context/`, and delivery evidence in `docs/audit/`.

## 2. Stack & Version Constraints

| Concern | Choice / version | Constraint or reason | Verified in |
|---|---|---|---|
| Language/runtime | Java 25 LTS | Stability-first LTS; not Java 27 | `backend/pom.xml`, `backend/Dockerfile` |
| Framework | Spring Boot 4.1.3 | Mature 4.x line; Framework 7, Security 7, Hibernate 7, Jackson 3 | `backend/pom.xml` |
| Frontend | Angular 21.2, TypeScript strict, Signals | Angular CLI 22 needs Node >=24.15; this machine has 24.14 | `frontend/package.json` |
| Data stores | PostgreSQL 16; MongoDB 8 | PostgreSQL is the system of record; Mongo is derived + TTL | `docker-compose.yml`, `application.yml` |
| Migrations | Flyway 12.4, `ddl-auto=validate` | Append-only V1-V23; never restart older code on a newer schema | `backend/src/main/resources/db/migration/` |
| Tests | JUnit 6, Testcontainers 2, Vitest 4, Playwright 1.65 | Real PostgreSQL in ITs; deterministic doubles in E2E | `backend/pom.xml`, `frontend/package.json` |
| Build/test/lint | `./mvnw -B verify`; `npm run build && npm test && npm run test:e2e` | CI parity; Docker required for ITs | `.github/workflows/` |

## 3. Coding Conventions & Naming

- Formatting/lint: Spotless + Checkstyle for Java, Prettier for frontend,
  strict TypeScript with `noUnusedLocals` and `noUnusedParameters`.
- Naming: modules use `domain / application / infrastructure / api` layers;
  ports end in `Port`, adapters describe the technology, controllers stay
  thin and map DTOs.
- Error handling: `ApiException` and the `ApiError` envelope
  (`code`, `message`, `details`, `traceId`); boundary validation with `@Valid`;
  no stack traces or secrets in responses.
- Tests: unit tests for pure logic and `*IT` classes for Spring + PostgreSQL;
  each IT declares its own `@ServiceConnection` container; frontend Vitest
  for pure TS, Playwright for the shell and critical journeys.
- Observability: Micrometer metrics, structured logs, audit outbox counters
  and backlog age; no bodies or secrets in mail logs.
- Version control: Conventional Commits, `main` always green, feature
  branches, PR with the local gate evidence.

## 4. Domain Vocabulary

| Term | Meaning in this context | Context / owner | Code mapping | Synonyms / terms to avoid |
|---|---|---|---|---|
| Tenant | One buying organization and its isolated data | `organization` | `Tenant`, `TenantContext` | Company when tenant isolation is meant |
| Requester | User who raises a purchase request | `procurement` | `requesterId` | Buyer when the role is MEMBER |
| Approval lane | Ordered steps and thresholds that decide a request | `approval` | `ApprovalLane`, `ApprovalStep` | Workflow when the lane is meant |
| Reservation | Budget amount held while a request is pending | `budget` | `BudgetReservation` | Hold when the reservation is meant |
| Hold | A budget reservation exposed in the budget ledger | `budget` | hold rows | Reservation when reading the ledger |
| Receipt | Goods actually received against an order line | `purchaseorder` | `GoodsReceipt` | Delivery when the receipt is meant |
| Match | Invoice line comparison against order and receipt | `invoice` | `InvoiceMatchLine` | Reconciliation as a generic term |
| Outbox | Producer-side table for audit events, relayed after commit | `audit` | `audit_outbox` | Queue or broker |
| Authority | Fine-grained permission code checked by the API | `identity` | `Authority` | Role when a permission is meant |

## 5. Known Anti-Patterns & Rationale

| Anti-pattern / trap | Why it hurts here | Instead do | Rule / ADR |
|---|---|---|---|
| Cross-module entity loading | Breaks module boundaries and OSIV assumptions | Contact through application ports with ids/DTOs | AGENTS architecture; ArchUnit |
| Writing `audit_events` directly | Loses the transactional outbox and relay retries | Write `audit_outbox` inside the producer transaction | AGENTS audit outbox; ADR-012 |
| Passing null query parameters | Hibernate cannot infer enum/string JDBC types | Branch to dedicated queries; normalize blanks | AGENTS gotcha 9 |
| Client-side money totals | Two clients can disagree and lose precision | Server aggregates and minor units | AGENTS money rules |
| Retrying a creation without an idempotency key | Duplicate requests, orders, payments or receipts | `Idempotency-Key` or `clientReference` replay | AGENTS idempotency |
| Generic equal KPI-card walls | Hides the decision the dashboard exists to support | Hero metric, supporting cards, asymmetric lead panel | `context/ui-context.md` |
| Raw colors or ad-hoc type sizes in components | Breaks theme and contrast guarantees | Tokens in `frontend/src/styles.scss` | `context/ui-context.md` |
| Dev servers killed by command-line substring | Leaves stale bundles serving old code | Kill by port, restart cleanly | AGENTS gotcha 22 |

## 6. Existing Decisions & Commands

- Architecture decisions: `docs/architecture/`, `docs/decisions/` (ADR-001 to
  ADR-015); current status in `context/progress-tracker.md`.
- Build command: `cd backend && ./mvnw -B verify` (needs Docker);
  `cd frontend && npm run build`.
- Test commands: focused backend `./mvnw -B -Dtest=<Class> test`;
  full backend as above; frontend `npm test`; E2E `npm run test:e2e`.
- Lint/type-check: Checkstyle/Spotless in Maven; `npx tsc --noEmit`,
  Prettier check, and the Playwright axe suite.
- Local run: `docker compose up -d postgres`; backend on `:8081` (port 8080
  is taken by local Apache); frontend `npm start` on `:4200`.

## 7. Open Questions / Unknowns

- [ ] Live Brevo reset/notification mail and Groq copilot proof need real
  credentials and a validated sender, owner: project owner.
- [ ] Restore/rollback drill on target hardware and a fresh k6 read-mix are
  not yet recorded, owner: project owner.
- [ ] Signed release checklist and final `VERSION`/tag decision for
  `v0.1.0`, owner: project owner.
- [ ] Five-minute demo video and FR live captures remain external
  presentation work, owner: project owner.
- [ ] Zoneless Angular remains a later migration once the test story is
  stable, owner: frontend.
