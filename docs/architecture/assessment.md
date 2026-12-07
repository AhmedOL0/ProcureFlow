# Architecture assessment (Stage A, 2026-10-11)

Read-only assessment of the actual repository at `feature/frontend-operations`
(`0b025f5`). No code changed. Backend `./mvnw -B verify` re-run for this
assessment: 123 integration tests + 24 unit `@Test`s + 4 ArchUnit rules,
0 failures, JaCoCo floors met. Claims below re-verified against current
sources, not prior reports.

## 1. Current architecture and module boundaries (Verified)

Twelve business modules under `com.procureflow.<module>/` with
`{domain,application,infrastructure,api}` layers, plus
`shared/{kernel,multitenancy,web}`: identity, organization, supplier,
procurement, approval, budget, purchaseorder, invoice, notification,
audit, analytics, ai. Single deployable jar; Flyway V1–V15; Testcontainers
suites per class. Frontend `src/app/{core,features,layout,shared}` with lazy
routes — already the structure §7 of the mission sketches, so no
reorganization is proposed.

A full import-level edge scan of `backend/src/main` (every `import
com.procureflow.<module>.<layer>` qualified by source layer) shows:

- **Zero `api → infrastructure` edges** and **zero `application →
  foreign infrastructure` edges.** No controller or service reaches into
  another module's repositories. The 4 ArchUnit rules
  (`ArchitectureRulesTest.java:20-43`) hold in practice, not just in CI.
- **All `application → application` edges are port interfaces**
  (`SupplierLookup`, `SupplierOrderUsage`, `BudgetReservationPort`,
  `RequestDecisionPort`, `OrderSourcePort`, `InvoiceOrderPort`,
  `*StatsPort`, `TenantProvisioning`, `UserLookup`) consumed with
  id-references via `getReference` — verified at both ends, including
  `AnalyticsService.java:3-7` importing only `*StatsPort`s.
- **Controllers are thin.** Spot-checked `ApprovalController.decide`
  (`approval/api/ApprovalController.java:53-64`): derives one boolean from
  the principal, delegates to `approvals.decide(...)`, maps to a record
  DTO. No business branching in the web layer observed.
- **Domain is Spring-free** (ArchUnit-enforced); entities carry genuine
  invariants (e.g. `PurchaseRequest.editable()`, contact-primary rules,
  immutable decisions); money paths lock rows (`SELECT FOR UPDATE` in 4
  repositories) inside explicit `@Transactional` use cases with two-thread
  race tests.

## 2. Strengths to preserve

1. Port-based module contact with id-references — do not "simplify" into direct entity sharing.
2. Tenant-check-before-permission with 404s + ~13 cross-tenant negative tests.
3. Decision/budget/order/invoice atomicity: `ApprovalService.decide` flips
   status, reserves budget, notifies and writes the audit outbox row in one
   orchestrated unit; the relay delivers to the trail after commit so
   observer failure never rolls back business work (ADR-014).
4. Idempotent request creation (`REQUIRES_NEW` isolated insert + unique key + replay).
5. Append-only Flyway with `ddl-auto=validate` everywhere; per-class Testcontainers with digest-pinned Postgres.
6. Frontend: typed OpenAPI-generated contracts, Signals + RxJS split, all four data states per screen, backend-authoritative authz.

## 3. Dependency violations and coupling (verified)

- **One logical cycle: supplier ⇆ purchaseorder.** `SupplierService.java:5`
  imports `purchaseorder.application.SupplierOrderUsage` (delete guard), while
  purchaseorder imports `SupplierLookup` from supplier. Both directions are
  port interfaces, so there is no build cycle and no transaction spanning —
  but the modules are not strictly layered. Risk: low. Action: none required;
  optional direction fix is to move `SupplierOrderUsage` into supplier (Stage E
  candidate, not a defect).
- **Cross-domain entity references** (`User↔Tenant`, `PurchaseRequest→Supplier`,
  `PurchaseRequestItem→Supplier`, `Membership→User`) exist solely for
  `getReference` id-association — the documented pattern, ArchUnit-clean.
  No lazy traversal across modules observed (OSIV off, `@EntityGraph` where
  controllers read across associations). No action.
- **Infrastructure cross-wiring** is limited to `SecurityConfig` and
  `TenantFilter` (auth chain construction) — legitimate composition root.
  No action.
- `shared` has zero business-logic leakage observed (kernel: `DomainEvent`,
  `TenantContext`; web: envelope/handler). The "dumping ground" risk has
  not materialized. No action.

## 4. Duplicated logic / competing sources of truth (verified)

- **Throttle ledgers are near-duplicates**: `password_reset_throttle` (V13)
  and `auth_throttle` (V14) share shape, repository idiom, and
  record-count-prune logic in two services. Verified duplication, small
  blast radius. Proposal: extract one `ThrottleLedger` port + `check()`
  policy object reused by both (Stage C pilot adjacent, S effort).
  Acceptance: `AccountIT` + `AuthFlowIT` throttle tests green, one table
  per flow or one shared table with namespaced buckets — decision with
  trade-offs documented in the pilot.
- **No duplicated business rules** found across modules (budget math,
  match logic, and totals each live in exactly one service). No action.

## 5. Security, tenant-isolation, transaction risks (verified)

Covered in depth by `docs/enterprise-readiness/02-security-and-tenant-isolation.md`;
architecture-relevant entries:

- Scheduler sweep is tenant-unscoped at the workflow lookup (fixed this
  cycle with a scoped finder + regression test; the sweep query itself is
  intentionally global and indexed).
- Reads on suppliers/departments/requests rest on convention + service
  scoping rather than authority strings — no per-route authority matrix
  test exists. Proposed ArchUnit-adjacent gate (Stage D).
- No audit outbox gap remains: the 2026-12 review replaced `AFTER_COMMIT`
  + catch-and-log with a transactional outbox. A committed change always
  leaves an obligation; the relay retries and alerts instead of dropping
  the audit row silently. Notification delivery stays best-effort
  (ADR-010).
- Notifications have exactly two producers and share the mail-provider
  switch: log-only by default, SMTP when `MAIL_PROVIDER=smtp`.

## 6. Missing architectural tests

1. Per-route `@PreAuthorize` presence/coverage matrix (controllers gain
   endpoints faster than reviewers check them). Proposed: ArchUnit rule
   (public controller methods must carry authorization or be allowlisted)
   + an IT matrix asserting 401/403/404 per role on key routes.
2. Port-direction rule: forbid `application → foreign domain entities`
   except `getReference` call sites (allowlist), and forbid any new
   `application → foreign infrastructure` edge (currently zero — lock it
   in while it holds).
3. Conditional-bean boot guard: the `GroqAiProvider` two-constructor crash
   (this cycle) proved the suite never boots conditional beans. Proposed:
   a slice test that instantiates each `@ConditionalOnProperty` bean, or a
   documented manual boot check in the release checklist.
4. Query-count assertions for the four N+1 fan-outs (budget sums, invoice
   lines, approval steps, analytics aggregation) to freeze current behavior
   before bulk-fetch rewrites.

## 7. Refactoring plan — executed 2026-10-11 (all stages green)

- **Stage B — boundary definition:** ratified as proposed. Port-direction
  rule adopted; supplier⇆purchaseorder cycle left as-is (port-to-port,
  documented in §3); throttle unification approved; outbox deferred in
  2026-10 and adopted in 2026-12 after the code review.
- **Stage C — done** (`9069db8`): throttle ledgers unified behind one
  policy over `auth_throttle` (V16 drops `password_reset_throttle`);
  `ArchitectureGatesTest` locks both new rules (foreign-infrastructure
  ban, per-handler authorization with AuthController allowlist). Full
  `verify` green.
- **Stage D — done** (`146b98f`): `AuthorizationMatrixIT` pins 403/200/401
  across 10 routes × member/admin/anonymous (it caught a wrong assumption:
  MEMBER holds `analytics:read` by design); 12 implicit read endpoints now
  carry explicit `isAuthenticated()` (behavior-preserving); ADR-010
  records the outbox deferral with revisit triggers; ADR-014 adopts it for
  audit in 2026-12.
- **Stage E — done in part** (`d4bdb3d`): budget sums collapsed to one
  GROUP BY for reserve + listing (BudgetIT 10 + ApprovalIT 17 green,
  incl. the concurrent-hold race). Deferred with rationale: invoice/order/
  analytics fan-outs, pagination envelopes, and the optional
  `SupplierOrderUsage` move — each needs its own contract/load evidence
  and is tracked in `docs/enterprise-readiness/07`.
- **Stage F — done** (`fbe2483`): axe-core gate on 5 pages (it caught a
  real critical: `mat-chip-option` requires listbox parent — 6 filter rows
  fixed), Playwright matrix chromium+firefox (48/48), CI installs both.
  Deferred: api-types regenerate-and-diff automation (no backend in
  frontend-ci; manual gate stays), `valueChanges` hygiene (12-file churn,
  no leaked-behavior evidence).
- **Stage G — done:** full `verify` 126 IT + unit/arch green with coverage
  floors; frontend build + 28 Vitest + 48 e2e green; container rebuilt and
  live-probed (throttle 429, profile 200); AI-enabled boot re-verified
  after the constructor crash fix.

## 8. What is explicitly out of scope

Microservices, Kafka/RabbitMQ traffic, Kubernetes, per-tenant schemas,
read-model/CQRS split, rich-domain rewrites of CRUD modules, and any new
ports/adapters/events without a demonstrated coordination problem. The
simplest architecture that protects the rules above is the current one,
plus the six tests/rules in §6 and the throttle unification in §7-C.
