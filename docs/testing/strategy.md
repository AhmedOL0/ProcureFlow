# Testing strategy

## Pyramid

- **Unit** (JUnit 6 + Mockito, Vitest on frontend): pure business rules,
  validators, pricing math, mappers. Fast, no Spring, no browser.
- **Integration** (Testcontainers + PostgreSQL): repositories against the
  real migration chain; every tenant-scoped query gets a cross-tenant
  negative case; money-moving code gets a concurrency test
  (two threads, one row, `FOR UPDATE`).
- **Architecture** (ArchUnit, runs on every build): module boundary rules
  from `docs/architecture/modular-monolith.md`.
- **API** (Spring `@SpringBootTest` + MockMvc/RestAssured-style checks):
  status codes, envelopes, auth rejection paths, idempotency replays.
- **Frontend component** (Vitest + Testing Library, Phase 3+): behavior of
  smart components with mocked services.
- **E2E** (Playwright): critical journeys only (login, request-to-approval
  happy path, smoke of every route). No exhaustive UI permutations.

## Gates

- `backend-ci`: `mvn verify` (90 unit/ArchUnit + 247 integration +
  Checkstyle + Spotless + JaCoCo). Coverage is gatekept at line 0.70 /
  branch 0.40; per-module floors remain future work.
- `frontend-ci`: `npm run build`, `npm test` (85), `playwright test`
  (117 runs), plus Prettier on changed files.
- `contract-ci`: generated `api-types.gen.ts` matches the live contract on
  backend and frontend changes.
- `infrastructure-ci`: compose (dev + prod), Terraform fmt/validate,
  Docker image builds, Checkstyle/Spotless, Prettier.
- `security`: Trivy filesystem + configuration, SPDX SBOM, npm audit.
- Flaky tests are quarantined the same day they flake; a red main branch
  blocks all merges until green.

## Current state

`application-test.yml` lives in `src/test/resources` so test-only secrets
never enter the production jar. Testcontainers 2 boots the real PostgreSQL
16 migration chain (V1-V23) for every IT class; MongoDB is optional and
its absence is exercised by the default boot. `DemoSeederIT` activates the
test and dev profiles, runs the real demo seed against the container, and
pins user/order/invoice/notification/audit counts so the manual demo cannot
silently rot.
