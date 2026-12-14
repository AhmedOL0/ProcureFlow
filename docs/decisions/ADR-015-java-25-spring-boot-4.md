# ADR-015: Java 25 LTS and Spring Boot 4.1 stack migration

- **Status:** Accepted (2026-12-13)
- **Date:** 2026-12-14
- **Decision owner:** project owner
- **Related:** ADR-002 (Angular + Spring Boot architecture), PR #115
  (migration), `backend/pom.xml`, `docs/operations/dependency-upgrades.md`

## Context

ADR-002 chose an Angular SPA over a Spring Boot REST API and was updated on
2026-12-13 to record the move to Java 25 LTS and Spring Boot 4.1. The move
affects the whole platform generation, not a single dependency: Spring
Framework 7, Security 7, Hibernate 7, Jackson 3, Jakarta EE 11, JUnit 6 and
Testcontainers 2 all arrive together. A recorded decision is needed so the
next upgrade does not drift toward the newest non-LTS release.

### Drivers

| Driver | Metric / target | Condition / window | Priority | Source / owner |
|---|---|---|---|---|
| Runtime support window | At least 12 months of vendor support remaining | Release candidate + 12 months | P1 | OpenJDK and Spring support policy |
| Upgrade risk | 0 failing backend, contract or frontend gates | Migration window | P1 | Repo gates |
| Contract stability | 0 changed OpenAPI operations and 0% schema diff | Migration window | P2 | `docs/api/README.md` |
| Operational cost | 1 backend deployable and 0 new runtime services | Production shape | P2 | `context/architecture.md` |

### Assumptions and constraints

- Java 27 is not LTS and has a shorter support window; stability-first wins.
- Spring Boot 4.1 is the mature 4.x line; 4.2 is newer but not the baseline.
- The Angular 21 client contract must remain unchanged.
- Jackson 3 keeps `spring.jackson.use-jackson2-defaults=true` until DTO and
  audit payload tests are asserted under Jackson 3 defaults.

## Decision

We will run the backend on Java 25 LTS and Spring Boot 4.1.x (4.1.3 today),
with Spring Framework 7, Security 7, Hibernate 7, Jackson 3, Flyway 12.4,
Testcontainers 2 and JUnit 6. The Angular 21 client and `/api/v1` contract
stay unchanged. We will revisit Java 27 and Spring Boot 4.2 only through the
dependency-upgrade policy, not by drifting.

## Alternatives Considered

### Option A - Java 25 LTS with Spring Boot 4.1 (chosen)

- **Summary:** Move to the current LTS and the mature Boot 4.1 patch line.
- **Pros:** Long support window, stable patch history, Java 25 language and
  runtime improvements, Boot 4 platform support.
- **Cons / costs:** One migration across Jackson, Security, test support,
  Flyway and Mongo properties; Jackson 2 defaults stay as a temporary bridge.
- **Driver impact / reason chosen:** Best support window with the lowest
  medium-term risk.

### Option B - Stay on Java 21 with Spring Boot 3.5 (rejected)

- **Summary:** No migration; keep the older generation.
- **Pros:** No migration work.
- **Cons / costs:** Spring Boot 3.5 open-source support ended in June 2026;
  the platform loses security patches and the next upgrade grows larger.
- **Driver impact / reason rejected:** Fails the support-window driver.

### Option C - Java 27 with Spring Boot 4.2 (rejected)

- **Summary:** Take the newest runtime and newest Boot minor.
- **Pros:** Newest features.
- **Cons / costs:** Java 27 is non-LTS with a short support window; 4.2 is
  newer with a shorter patch history for this codebase.
- **Driver impact / reason rejected:** Conflicts with the stability-first
  constraint and the project's major-upgrade policy.

## Consequences

### Positive

- The backend is on a supported LTS runtime and a supported Boot line.
- The API contract and Angular client stay stable; contract regeneration
  produced no diff.
- The build, Docker images, tests and architecture rules all run on Java 25.

### Negative / costs

- The migration touched imports, test annotations, Testcontainers packages,
  Flyway auto-configuration and Mongo properties.
- Jackson 2 defaults remain enabled as a transition bridge.
- The Docker builder image uses Maven 3.10.2 while the wrapper is 3.10.3;
  the skew is documented in the dependency policy until a matching image
  exists.

### Neutral / follow-ups

- Revisit Jackson 2 defaults after DTO and audit payload tests are asserted
  under Jackson 3 defaults.
- Keep major upgrades blocked in Dependabot; merge only green patch/minor
  updates.
- The frontend remains Angular 21; zoneless Angular is a later migration.

## Compliance / Verification

- `backend/pom.xml` pins Java 25 and Spring Boot 4.1.3; `backend/Dockerfile`
  uses `maven:3.10-eclipse-temurin-25` and a Temurin 25 runtime.
- `cd backend && ./mvnw -B verify`: 247 integration tests and 90
  unit/ArchUnit tests, JaCoCo floors, Checkstyle and Spotless.
- `cd frontend && npm run build && npm test && npm run test:e2e`: 85 Vitest
  and 117 Playwright runs.
- Contract regeneration produced no diff; the backend Docker image builds.
- `docs/operations/dependency-upgrades.md` records the pinned versions and
  the major-upgrade policy.

## Revisit Trigger

- Spring Boot 4.1 reaches end of open-source support or a security advisory
  requires a newer line, whichever comes first.
- Spring Boot 4.2 becomes the supported baseline and passes the full local
  gate.
- Java 25 LTS approaches its end of support, or Java 27 becomes LTS.
- Jackson 2 defaults block a needed Jackson 3 behavior.
