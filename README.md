# ProcureFlow

Multi-tenant procurement and supplier management, built as one Spring Boot API and one Angular app.

A buying team uses ProcureFlow to raise a request, get it approved against a real budget, order from a supplier, receive the goods, and match the invoice before payment. The AI copilot explains spend and drafts requests from plain text. One backend serves many tenants, and tenant data never crosses the boundary.

> Status: **v0.1.0 release candidate, unsigned (tagged 29 November 2026).**
> Main now runs on Java 25 LTS and Spring Boot 4.2.1 and carries the
> post-tag hardening recorded in `CHANGELOG.md`. That is maintenance,
> not release signing: no newer candidate or tag exists and the v0.1.0
> checklist remains unsigned. The Angular frontend
> covers every main screen (dashboard, workspace, procurement,
> fulfillment, budgets, analytics, copilot, admin) against the real API;
> the backend carries 250 integration tests plus 187 unit/ArchUnit tests,
> and the frontend carries 85 Vitest tests plus 121 Playwright runs
> (counts below). JaCoCo floors (line 0.70 / branch 0.40) are enforced in
> CI. Screenshots below were captured from the seeded demo workspace in
> December 2026; e2e runs use deterministic API doubles. See
> `docs/demo.md` to click through it yourself,
> `docs/audit/remediation-report.md` for the audit-to-fix record, and
> `docs/operations/demo-archive.md` for the tag, archive and checksum.

## Business problem

Mid-size companies buy through email threads and spreadsheets: approvals are
untraceable, budgets are checked after the money is spent, and supplier
performance lives in people's heads. ProcureFlow makes every step explicit
and auditable: request → budget reservation → approval → order → invoice,
with AI assistance where judgment is needed.

## About this project

This is a portfolio project, not a company. I built it to work through the
parts of B2B procurement that are easy to skip in a demo: reserving budget
before approval, refusing self-approval, matching an invoice to its receipt
and order, keeping tenant data isolated, making money mutations idempotent,
and writing an audit trail that survives a failed relay.

The tests, ADRs and remediation report are there so you can check the claims
instead of taking the README's word for it.

## Target users

Six seeded roles cover the personas (see `docs/architecture/security.md`
for the permission matrix):

- **Requesters** (`MEMBER`): raise purchase requests and track them.
- **Approvers / managers** (`APPROVER`): decide with budget context.
- **Procurement officers** (`OFFICER`): suppliers, orders, invoices.
- **Finance** (`FINANCE`): budgets, invoices, spend analytics.
- **Auditors** (`AUDITOR`): read-only trail and views.
- **Tenant admins** (`TENANT_ADMIN`): users, departments, roles, lanes.

## Screens (seeded demo workspace)

| | |
|---|---|
| Procurement overview: KPIs, financial pulse, approval flow, queue | ![dashboard](docs/screens/01-dashboard.png) |
| Supplier directory with scorecards and filters | ![suppliers](docs/screens/02-suppliers.png) |
| Purchase requests with lifecycle states | ![requests](docs/screens/03-requests.png) |
| Approval inbox with verdicts | ![approvals](docs/screens/04-approvals.png) |
| Budgets & spend with reservations | ![budgets](docs/screens/05-budgets.png) |
| Analytics & reports over server aggregates | ![analytics](docs/screens/06-analytics.png) |
| Users & roles administration | ![users](docs/screens/07-users.png) |
| Approval lanes, steps and delegations | ![workflows](docs/screens/08-workflows.png) |
| ProcureAI copilot with cited answers | ![copilot](docs/screens/09-copilot.png) |
| Sign-in with the brand panel | ![login](docs/screens/36-login-brand.png) |

## Architecture

Modular Spring Boot monolith (Java 25 LTS) + Angular SPA, PostgreSQL.
Business domains own their code vertically
(`domain / application / infrastructure / api`); ArchUnit tests enforce the
boundaries in CI. Twelve modules: identity, organization, supplier,
procurement, approval, budget, purchaseorder, invoice, notification, audit,
analytics, ai.

- `docs/architecture/overview.md`: system context and principles
- `docs/architecture/modular-monolith.md`: module rules and dependency policy
- `docs/architecture/multi-tenancy.md`: tenant isolation strategy
- `docs/architecture/security.md`: authN/authZ design (incl. role matrix)
- `docs/decisions/`: ADRs (001 modular monolith through 014 transactional audit outbox)
- `docs/README.md`: the full documentation map (architecture, API, security, testing, operations, audit)

The shape is deliberate. A modular monolith keeps one deployable and one
transaction boundary while ArchUnit enforces the module edges.
Microservices would add network failure modes and distributed transactions
without a measured need. Refresh tokens travel in the response body because
the SPA has no BFF or cookie-issuing edge; ADR-013 records the accepted risk
and the deferred cookie variant. Analytics are computed server-side, so the
UI never totals money it did not fetch in full. The AI layer is a port with
validated, cited outputs, not a chat box that bypasses the domain.

## Technology stack

| Layer | Choice |
|---|---|
| Frontend | Angular 21, TypeScript, Signals, RxJS, Reactive Forms, Vitest, Playwright |
| Backend | Java 25 LTS, Spring Boot 4.2.1, Security 7, Hibernate 7, Flyway 12, Jackson 3, ArchUnit |
| Data | PostgreSQL 16 (Flyway V1-V23, no `ddl-auto=create` in prod), MongoDB 8 (AI extraction history only, derived + TTL) |
| AI | Groq (`openai/gpt-oss-120b`) behind an `AiProvider` port (backend only; needs `GROQ_API_KEY` + `AI_ENABLED=true`) |
| Mail | Brevo SMTP behind `MailPort` and `NotificationTransport` (log sink by default; needs `MAIL_*` + `MAIL_PROVIDER=smtp`) |
| Infra | Docker Compose, GitHub Actions, Prometheus + Grafana, Terraform skeleton |

## Local development

Prerequisites: JDK 25 LTS with `JAVA_HOME` set (the standard Maven wrapper
requires it), Node 24, Docker.

```bash
cp .env.example .env   # then fill in POSTGRES_PASSWORD, JWT_SECRET (≥64 chars), ...
docker compose up -d postgres mongo
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev   # needs the .env vars EXPORTED in this shell
cd frontend && npm install && npm start   # http://localhost:4200
```

Notes that bite newcomers (full list in `AGENTS.md`): `./mvnw spring-boot:run`
does **not** read `.env`: export the vars first, or boot with
`SPRING_DATASOURCE_PASSWORD=... JWT_SECRET=...`; port 8080 is commonly taken
(local Apache), so run manual backends on `:8081`
(`-Dspring-boot.run.jvmArguments=-Dserver.port=8081`) or set `BACKEND_PORT`
. Compose itself defaults to `:8080`. The `gen:api` script targets `:8081`;
`spring-boot:run` serves recompiled classes: run `compile` first when
in doubt.

API docs need the backend up with docs enabled (dev profile):
`http://localhost:8081/swagger-ui.html` (dev), disabled by default
elsewhere. Live OpenAPI at `/v3/api-docs`.

The dev profile allows the local SPA origins for CORS; production allows
nothing unless `CORS_ALLOWED_ORIGINS` is set.

## API surface

All routes live under `/api/v1/...` with a consistent problem envelope
(`docs/api/README.md` is the contract; live OpenAPI at `/v3/api-docs`).
Angular types are generated from the live contract: boot the backend on
`:8081`, then `cd frontend && npm run gen:api`, checked in at
`src/lib/api-types.gen.ts`.

| Group | Endpoints | Highlights |
|---|---|---|
| Auth | `/auth`, `/users`, `/users/me` | JWT + rotating refresh, self + helpdesk + email-link password flows, tenant provisioning |
| Organization | `/tenants/current`, `/departments`, `/memberships` | Tenant-scoped workspaces and roles |
| Suppliers | `/suppliers`, `/supplier-contacts`, `/supplier-categories` | CRUD, single-primary contacts, scorecards |
| Procurement | `/purchase-requests`, `/purchase-request-items` | Idempotent create (`Idempotency-Key`), draft lifecycle |
| Approvals | `/approvals/...` | Immutable decisions, delegations, amount lanes, escalation |
| Budgets | `/budgets` | Monthly pots, in-transaction reservation, 409 overspend |
| Orders | `/purchase-orders` | From approved requests only, snapshot lines, receipt |
| Invoices | `/invoices` | 3-way match, UNPAID → PARTIAL → PAID |
| Notifications | `/notifications` | Event-driven personal inbox |
| Audit | `/audit-events` | Transactional outbox relay, append-only trail with secret redaction, admin read |
| Analytics | `/analytics/...` | Spend, supplier and approval KPIs (read-only) |
| AI copilot | `/ai/...` | KPI-cited chat, spend explanations, request extraction, extraction history, quotation comparison (metered, `ai:use`) |
| Frontend | `/login`, `/register`, `/forgot-password`, `/reset-password`, `/dashboard`, `/workspace`, `/suppliers`, `/requests`, `/requests/mine`, `/approvals`, `/orders`, `/invoices`, `/budgets`, `/analytics`, `/copilot`, `/notifications`, `/settings`, `/admin`, `/admin/users`, `/admin/departments`, `/admin/workflows`, `/admin/audit` | Session shell + every workflow screen, all API-backed |

Contract details worth knowing: directory listings return `Paged` envelopes
(`page/size` with `{ content, page, size, totalElements, totalPages }`,
size 1-100). Admin lists that can grow are capped at the write boundary:
100 open invites, 100 active delegations, 50 approval lanes, 20 steps per
lane. Creation endpoints require `Idempotency-Key`, scoped to tenant and
requester. Payments and receipts carry a per-tenant `clientReference` and
replay instead of double-booking. A foreign `DRAFT` request answers 404 to
anyone but its requester and tenant admins. There is no `/api/v2`, and error
responses include a `timestamp`.

## Testing strategy

Full picture in `docs/testing/strategy.md`. These are the gates I run before
pushing:

- Backend: `cd backend && ./mvnw verify`: 250 integration tests
  (Testcontainers over real PostgreSQL 16, plus MongoDB for extraction
  history) plus 187 unit/ArchUnit tests: auth,
  tenant isolation, suppliers (incl. xlsx/csv import + antivirus scan), procurement, approvals (incl. decision
  races), budgets (incl. reservation race), orders, invoices,
  notifications, audit, analytics (incl. aggregation bounds), copilot + extraction history, documents (PDF/xlsx export),
  account (incl. token races),
  roles, metrics, demo seed. JaCoCo floors (line 0.70 / branch 0.40) fail the build
  on regression.
- Frontend unit: `cd frontend && npm test` (Vitest, 85 tests)
- Frontend E2E: `cd frontend && npx playwright install chromium firefox && npm run test:e2e`
  (121 runs: 43 functional tests × chromium + firefox, 22 axe page sweeps on
  chromium, 9 mobile 390x844 overflow checks, 4 reflow and text-spacing runs; the functional suite covers
  request-to-approval, unsaved-draft guard, budget, order, invoice, admin,
  analytics chart drills, copilot success/failure and history, notifications,
  settings and session expiry)
- API types: regenerate after any API change and commit the result.

## AI architecture

Angular never calls Groq. Flow: Angular → Spring Boot → `ai` module
(prompts, validation, auth, usage metering) → Groq API. The `GroqAiProvider`
is live (`openai/gpt-oss-120b`, 503 per use case while `AI_ENABLED=false`);
prompts are versioned (`Prompts.VERSION`, metered per call), outputs are
validated, and prompts carry KPI aggregates only. No user identities or
secrets. Use cases: KPI-cited chat, spend explanations, request extraction,
quotation comparison, plus a per-tenant usage endpoint. Answers render as
text with citations and model tags; the UI cancels in-flight calls and
never presents model output as verified fact.

Limits: AI has a monthly per-tenant token cap (default 1M,
`AI_MONTHLY_TOKEN_CAP`) with one retry on provider 429/5xx. Login, register
and refresh are throttled per account/IP. Email-link reset needs SMTP
credentials or it stays in log-mode.

## Security

JWT access + rotating refresh tokens (theft revokes the chain), password
changes and resets revoke every session, RBAC with fine-grained
permissions (6 default roles), tenant isolation enforced server-side
(cross-tenant reads 404), BCrypt password hashing, HSTS + frame-deny +
nosniff headers. Secrets come from env vars only (see
`docs/security/secrets.md`). Details: `docs/architecture/security.md`,
ADR-009 (password reset).

## Observability

Actuator exposes `health`, `info` and `prometheus`. The opt-in
observability profile scrapes the backend, Postgres archiver and
node-exporter into Prometheus, routes alerts through Alertmanager and
serves Prometheus + Loki in Grafana. Rules cover overspend spikes, 5xx
rate, AI failures/usage, missed dumps/base backups, WAL archive failures
and disk pressure, each with a runbook in
`infrastructure/monitoring/README.md`. Loki keeps 30 days; containers
keep 10 MB x 3 log files.
Domain counters (`procureflow.decisions`, `procureflow.budget.*`,
`procureflow.invoices*`, `procureflow.ai.calls`) ship from the services;
AI token usage is metered per tenant in `ai_usage`. Failures carry
`traceId` in the error envelope; no secrets, tokens or prompts in logs.

## CI/CD

`.github/workflows/`: `backend-ci.yml` (JDK 25 verify + JaCoCo artifact),
`frontend-ci.yml` (build + Vitest + Playwright + changed-file Prettier),
`contract-ci.yml` (generated API types match the live contract),
`infrastructure-ci.yml` (Docker image builds, compose, Terraform,
Checkstyle/Spotless, Prettier), `security.yml` (Trivy filesystem and
configuration scans, SPDX SBOM, npm audit). All workflows use read-only
tokens, timeouts and stale-run cancellation. Dependabot watches Maven,
npm, Actions and Docker; major updates stay blocked until a planned
migration (`docs/operations/dependency-upgrades.md`). Images are pinned by
digest and built from
`backend/Dockerfile` (non-root) and `frontend/Dockerfile` (nginx, gzip,
immutable caching). No cloud deployment is wired deliberately:
deployment needs explicit target authorization.

## Demo

`docs/demo.md` has the 5-minute click-through: the `demo` workspace with
one user per role (all password `ProcureFlow-2026!`, synthetic data only),
what to try per persona, and the reset procedure.

## Project management

`docs/project-management/` has the epics, backlog and sprint plan through
v0.1.0. `docs/portfolio/portfolio-brief.md` is the verified source for the
public portfolio and CV entry.

## Known limitations

- Email delivery blocked live at Brevo auth (credentials wired, `525
  Unauthorized IP`: source IP allowlisting pending); reset flow is
  proven with mocks + log-mode, not an inbox receipt. The notification
  transport now shares the same switch: `MAIL_PROVIDER=smtp` sends both
  account mail and notification mail; `log` (the default) skips delivery.
- All-time analytics aggregates order lines and invoice payments DB-side
  and reads header-only projections; no full order or invoice entity set
  is loaded on the aggregate path.
- Directory listings are paged server-side; secondary admin lists are
  capped at the write boundary (see the contract details above). No
  `/api/v2`. Login, register, refresh, reset and AI usage are
  rate-limited/capped (see above).
- Frontend bundle ~436 kB initial raw / ~116 kB transfer across lazy
  chunks (largest feature chunk 530 kB: ECharts, deferred on the
  dashboard). The k6 script exists; no throughput number is published
  until a real manual run.
- The local production-shape overlay is a reference topology, not a
  hosted service. Backups need a real off-host rclone target and a
  rehearsed restore on the target hardware before promising an RPO.

## Operations

- `docs/operations/release-runbook.md`: versioning, deploy, rollback.
- `docs/operations/release-checklist.md`: the release gate.
- `CHANGELOG.md`: unreleased changes and the `v0.1.0` release-candidate scope.
- `docs/operations/demo-archive.md`: v0.1.0 tag, archive and SHA-256.
- `docs/operations/dependency-upgrades.md`: pinned versions and the
  major-upgrade policy.
- `infrastructure/prod/README.md`: production-shape topology, backup and
  PITR drills.
- `docs/audit/remediation-report.md`: every audit finding and its fix.

## License

Proprietary portfolio project. All rights reserved. See `LICENSE`.
