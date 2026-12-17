# Test Data Plan: ProcureFlow v0.1.0 Release Candidate

| Field | Value |
|---|---|
| **Status** | APPROVED |
| **Version** | 1.0 |
| **Date** | 2026-12-16 |
| **Owner** | ProcureFlow maintainer (solo project owner) |
| **Source cases / test map** | [test-cases.md](test-cases.md), version 1.0 dated 2026-12-16, approved |
| **Related scope / risk matrix** | [qa-project-context.md](qa-project-context.md) and [risk-matrix.md](risk-matrix.md), version 1.0 dated 2026-12-16, approved |

All test data in ProcureFlow is synthetic. The repository contains no real personal data, production credentials, live provider keys, real payment cards or copied customer records. Test-only literals such as the fixed JWT secret in `application-test.yml` exist solely inside test resources and are never valid in a deployed profile.

## 1. Data Requirements Map

| Test / Case ID | Requirement / Risk | Data Needed | Source | Sensitivity | Factory / Fixture / Seed | Reset / Cleanup | Environment | Owner | Verification |
|---|---|---|---|---|---|---|---|---|---|
| TC-001 | REQ-1, INV-1 / R-3 | One tenant and verified user, login password, refresh chain | HTTP registration helper with random slug | Internal synthetic, test-only credential literal | `AuthFlowIT` register helper, `ada@slug.test`, `correct-horse-123` | Per-class PostgreSQL container disposed after class | CI and local integration | ProcureFlow maintainer | Local backend verify passed |
| TC-002 | REQ-4 / R-2 | Admin, first approver, worker, workflow with two steps, submitted request, delegation row | HTTP fixture helpers plus `JdbcTemplate` timestamp update | Internal synthetic | `ApprovalIT` `provision`, `join`, `createWorkflow`, `addStep`, `submitted` helpers | Per-class container disposal; no shared rows between tests | CI and local integration | ProcureFlow maintainer | Local backend verify passed; expired delegation test deterministic |
| TC-003 | INV-4 / R-1 | Authenticated token, malformed JSON, non-UUID path literal | HTTP fixture plus static malformed literals | Internal synthetic | `InvalidPathVariableIT` and `RestExceptionHandlerTest` | Per-class container disposal; invalid requests create no rows | CI and local integration | ProcureFlow maintainer | Local backend verify passed |
| TC-004 | REQ-2, INV-3 / R-1 | Two tenants, owner and admin per tenant, draft and submitted request, export filters | HTTP helpers with random slugs and unique emails | Internal synthetic | `TenantIsolationIT`, `AuthorizationMatrixIT`, `DocumentExportIT` | Per-class container disposal; tenant slugs random | CI and local integration | ProcureFlow maintainer | Local backend verify passed |
| TC-005 | REQ-3, INV-2 / R-2 | Tenant admin, random idempotency key, request title literal | `ProcurementIT` `create` helper | Internal synthetic | Random `key-UUID` per test | Container disposal; row count asserted equals one within test | CI and local integration | ProcureFlow maintainer | Local backend verify passed |
| TC-006 | REQ-4, INV-2 / R-2 | Approved request, admin token, two latch-synchronized threads | `OrderIT` fixture helpers and concurrency helper | Internal synthetic | Latches and fresh request per test | Container disposal; order and request counts read inside test | CI and local integration | ProcureFlow maintainer | Local backend verify passed |
| TC-007 | REQ-4, INV-2 / R-2 | Posted order, received quantities, invoice with total 1000 minor units, random client references | `InvoiceIT` fixture helpers | Internal synthetic financial values | 600 minor unit payments and random references | Container disposal; payment row count and balance asserted | CI and local integration | ProcureFlow maintainer | Local backend verify passed |
| TC-008 | REQ-5 / R-9 | Malformed CSV and xlsx files, EICAR antivirus signature file, supplier with formula-like name, over-cap export fixture | Static test resource fixtures and HTTP helpers | Internal synthetic, no real malware | Fixture files under test resources plus `SupplierImportIT`, `InfectedImportIT`, `DocumentExportIT` helpers | Per-class PostgreSQL and ClamAV containers disposed; rejected rows absent | CI and local integration | ProcureFlow maintainer | Local backend verify passed; ClamAV startup observed about 12 seconds |
| TC-009 | REQ-6 / R-5 | Outbox trigger mutation, failing audit sink injection, tenant and actor | `AuditOutboxIT` transactional helper and fault injection | Internal synthetic | Synthetic supplier or audit event per test | Per-class container disposal; rolled-back and committed cases isolated | CI and local integration | ProcureFlow maintainer | Local backend verify passed |
| TC-010 | REQ-7 / R-4 | Tenant and user with quota limit 1, AI enabled and disabled profiles | `AiIT`, `AiQuotaIT`, `ConditionalBeansIT` fixtures | Internal synthetic, provider stubbed | Two concurrent requests per test | Per-class container disposal; usage ledger count asserted | CI and local integration | ProcureFlow maintainer | Local backend verify passed |
| TC-011 | REQ-8 / R-7 | Stubbed page payloads for 22 routes, light and dark themes, French locale, mobile viewport 390x844 | Playwright route stub helpers in `frontend/e2e` | Internal synthetic UI data | Helper builders for users, suppliers, requests, analytics and copilot responses | Fresh browser context per test; no persistent server data | CI and local browser | ProcureFlow maintainer | Local Playwright 121 passed |
| TC-012 | REQ-9 / R-8 | Stubbed analytics multi-currency data and chart drill selection | Playwright route stub helper | Internal synthetic | Deterministic exchange labels and currency rows | Fresh browser context per test; trace retained on failure | CI and local browser | ProcureFlow maintainer | Local Playwright 121 passed with retries 0 |
| TC-013 | REQ-10 / R-6 | Synthetic tenant, prior and candidate image digests, verified backup archive, TLS edge config | Target hardware stack and release runbook | Synthetic data only; no production customer data | Release rehearsal fixture to be provisioned with staging | Target stack restored or torn down after rehearsal; no test data in production | Staging and target hardware | ProcureFlow maintainer | UNVERIFIED today; no staging environment exists |

## 2. Factories, Fixtures & Builders

| Asset | Type | Purpose / Entities | Defaults / Overrides | Deterministic Controls | Owner / Path |
|---|---|---|---|---|---|
| `AbstractIntegrationTest` | Base fixture | Boots Spring Boot on random port with TestRestTemplate and test profile | Subclasses add their own static `@ServiceConnection` container | Random port, ephemeral containers | ProcureFlow maintainer, `backend/src/test/java/com/procureflow/AbstractIntegrationTest.java` |
| `register`, `join`, `provision` helpers in IT classes | HTTP fixtures | Create tenants, users and roles through real endpoints | Unique slug suffix and synthetic `.test` email | Random UUID slug per call | ProcureFlow maintainer, `backend/src/test/java/com/procureflow/*IT.java` |
| `JdbcTemplate` test queries | Direct SQL fixture helpers | Backdate delegation windows, verify row counts and persisted state | Explicit WHERE by test row id | Fixed timestamps derived from `Instant.now` minus offsets | ProcureFlow maintainer, integration tests |
| Static upload and export fixtures | Static fixtures | Malformed CSV and xlsx, EICAR test file, formula-name supplier | Immutable test resources | Versioned literal files | ProcureFlow maintainer, `backend/src/test/resources/` and IT classes |
| Playwright route stubs | Route interceptors | Deterministic users, suppliers, requests, budgets, invoices, analytics and copilot responses | Per-test overrides through helper parameters | Same response for every call, reduced motion for chart tests | ProcureFlow maintainer, `frontend/e2e/` |
| `application-test.yml` | Test profile configuration | Fixed 64-character-or-more test JWT secret, no external provider keys | Test-only secret clearly distinct from deployment placeholders | Static file in test resources only | ProcureFlow maintainer, `backend/src/test/resources/application-test.yml` |
| Demo seed | Application seeder with contract IT | Synthetic tenants, users, requests, orders, invoices, notifications and audit rows for manual walkthrough | Fixed demo accounts on `.test` style addresses | `DemoSeederIT` pins user, order, invoice, notification and audit counts | ProcureFlow maintainer, `backend/src/main/java/com/procureflow/` demo seeder and `DemoSeederIT` |

**Decision rules:** Dynamic entities are created per test through HTTP fixtures or helpers with unique identifiers. Immutable inputs such as malformed files, EICAR file and malicious-looking supplier names are static fixtures. Complex relationships are built through the public API so business rules and migrations are exercised. No factory bypasses the API to insert core business aggregates except for deliberate timestamp backdating or persistence assertions.

## 3. PII, Secrets & Anonymization

- **Sensitive data classification:** All test identities are internal synthetic values. Test emails use random slugs on reserved `.test` domains. Test passwords such as `correct-horse-123` and `EICAR` strings are declared public test literals, not secrets. No real personal data, customer names, addresses, payment cards, bank accounts, health data or production logs are present.
- **No real PII or secrets:** No production or customer dataset is copied. Demo and integration data is generated. The test JWT secret is a fixed literal only in test resources and cannot boot a production profile because production requires environment-provided secrets of at least 64 characters and rejects documented placeholder values.
- **Anonymization method if production-like data is ever required:** A future staging dataset must be generated synthetically or irreversibly anonymized with direct identifiers removed, quasi-identifiers assessed and no back-mapping stored. No such dataset exists today.
- **Secret handling:** Provider keys for Brevo and Groq are not present in the repository or test environment. Any future live proof must pass credentials through environment variables or a secret store, never commit them, redact them from logs and reports, and rotate them if exposed.

## 4. Seed & Environment Isolation

| Environment | Seed / Setup | Mutable vs Reference Data | Isolation | Accounts / Sandbox | Secrets Source | Cleanup / Retention |
|---|---|---|---|---|---|---|
| Local | Integration fixtures or `dev` profile demo seed | Reference migrations read-only; mutable rows per test class or dev database | Per-class PostgreSQL 16 container for tests; local compose database for dev walkthrough | Synthetic `.test` accounts | Local `.env` with placeholders replaced, never committed | Container disposal for tests; `down -v` for dev reset |
| CI / ephemeral | Fresh Testcontainers per IT class; no persistent seed beyond container lifecycle | All data ephemeral | Per-class container isolation, fresh Angular server and browser context per test | Synthetic only | GitHub Actions secrets for any future provider job, currently none needed | Ephemeral teardown after each class or job |
| Staging or preview | Not provisioned today; future idempotent synthetic seed with upsert on stable keys | Synthetic only | Dedicated test accounts and namespace; no destructive shared operations | Synthetic and marked | Secret store, not repository | Retention schedule and cleanup after rehearsal |
| Production | None deployed; future read-only synthetic smoke account only | Live tenant data | No CRUD or destructive load tests | Marked synthetic read-only account only | Production secret store | No test data retained after smoke |

**Idempotent seeds:** The demo seed is covered by `DemoSeederIT`, which runs the real seed and pins counts. Future staging seeds should upsert on stable natural keys and verify equal counts on a second run rather than delete-and-insert reset.

## 5. Reset / Cleanup Strategy

| Suite / Test Type | Strategy | When Cleanup Runs | Baseline / Verification | Owner |
|---|---|---|---|---|
| Backend unit and ArchUnit | No persistent state; in-memory objects only | Not applicable | No database or filesystem side effects | ProcureFlow maintainer |
| Backend integration and API | Fresh PostgreSQL container per test class; unique tenant slugs per test; assertions clean up or scope by tenant | Container disposal after class; rejected requests asserted absent | Row counts asserted inside state-change tests; no cross-class shared state | ProcureFlow maintainer |
| ClamAV and import tests | Fresh containers per class and unique tenant; rejected imports leave no rows | Container disposal after class | Supplier count asserted unchanged on rejection | ProcureFlow maintainer |
| Frontend Vitest | Pure functions and stubs in Node environment | Per test | No browser storage or network persistence | ProcureFlow maintainer |
| Playwright E2E | Fresh browser context per test; route stubs only, no live backend database | Context close after each test | No persisted server state; tests pass in parallel and repeated runs | ProcureFlow maintainer |
| Append-only audit and outbox | Scoped queries by tenant and unique event in fresh container | Container disposal | Tests assert own rows and counts, never assume a globally empty table | ProcureFlow maintainer |

## 6. Verification Evidence

| Check | Procedure / Command | Expected | Observed Result |
|---|---|---|---|
| Seed idempotency and contract | `DemoSeederIT` inside backend verify | Seed counts pinned and match expected | Passed inside local backend verify on 2026-12-16 |
| Data safety scan | Search test sources and fixtures for real domains, secrets, card patterns and provider keys | Only reserved `.test` domains, synthetic literals and test-only JWT secret | Clean repository evidence recorded in pass report; no production data found |
| Isolation and parallelism | Backend verify with per-class Testcontainers; Playwright CI mode with 2 workers and zero retries | All tests pass without cross-class state or ordering dependency | Backend verify passed on 2026-12-17, BUILD SUCCESS in 09:32 with 123 unit/ArchUnit and 247 integration tests in 30 classes; Playwright 121 passed with 2 workers |
| Reset baseline | State-change integration tests assert row counts and unchanged state; fresh containers per class | No orphan rows or cross-class leakage | Assertions exist in `ProcurementIT`, `OrderIT`, `InvoiceIT`, `ApprovalIT`, `AuditOutboxIT` and passed in local verify |
| Sensitive data review | Review of test fixtures, stubs, screenshots and logs | No real PII, secrets or customer data | No violations observed; manual screen-reader or live provider checks remain out of scope |

## 7. Approval

| Field | Value |
|---|---|
| **Approval requested for** | Test data plan, fixtures and reset and isolation strategy (G4 support) |
| **Status** | APPROVED |
| **Approved by** | ProcureFlow maintainer (solo project owner) |
| **Approval date** | 2026-12-16 |
| **Version approved** | 1.0 at 7c9627e plus QA pass changes |
| **Scope of approval** | Synthetic data rules, fixtures, isolation and cleanup approach for the v0.1.0 release candidate |
