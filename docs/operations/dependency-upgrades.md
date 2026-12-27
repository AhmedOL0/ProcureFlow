# Dependency upgrade policy

Dependabot opens weekly pull requests for Maven, npm, GitHub Actions and
Docker. Patch and minor updates are welcome when the gates are green.
Major versions are blocked in `.github/dependabot.yml` and land only as a
planned migration with its own PR.

## Why majors are blocked

- **Angular 21 -> 22.** Angular CLI 22 requires Node >= 24.15 and all
  `@angular/*` packages must move together. This machine pins Node 24.14
  and Angular 21; upgrading only CDK, router, material or platform-browser
  produces peer-dependency and compiler failures. Plan Node plus CLI plus
  core plus Material as one change, then regenerate the lockfile and rerun
  Vitest/Playwright before merging.
- **Spring Boot 3.5 -> 4.1 (completed December 2026).** Boot 4 brings
  Spring Framework 7, Security 7, Hibernate 7, Jackson 3, JUnit 6 and
  Testcontainers 2. The migration moved the code, tests and build
  together; future Boot 4.x minors are normal updates. Boot 3.5 reached
  the end of open-source support on 30 June 2026.
- **Flyway.** `flyway-core` is managed by Spring Boot; the
  `flyway-database-postgresql` module must match that exact version, so
  Dependabot ignores it entirely. It moves with the Boot upgrade.
- **Runtime images.** Node, Temurin, Maven and nginx majors are ignored
  until the matching language/CLI versions are tested. Digest and minor
  updates remain visible, except the backend Maven image: its tag also
  selects a JDK (3.10 + Temurin 27 was proposed), so it is ignored and
  updated manually with the Java toolchain.
- **Maven wrapper versus builder image.** The wrapper is 3.10.3. The
  backend builder image is `maven:3.10-eclipse-temurin-25`, which carries
  Maven 3.10.2 today. The image build uses the bundled Maven and never
  runs the wrapper; bump the pinned digest when the 3.10.3 image is
  published.
- **GitHub Actions majors.** Action majors may change inputs or Node
  runtime; they land with a workflow review.

## Grouped updates

Dependabot groups the Angular packages because their peer versions are
exact, not ranges:

- `@angular/core`, `common`, `compiler`, `compiler-cli`, `forms`,
  `platform-browser`, `router` and `animations` move as one
  `angular-framework` update. A single-package patch fails `npm ci` with
  `ERESOLVE` because `forms` and `router` pin the matching
  `platform-browser` and `core` versions.
- `@angular/cdk` and `@angular/material` move as `angular-material`.
- `@angular/build` and `@angular/cli` move as `angular-toolchain`, on
  their own release line.

## How to take a major upgrade

1. Open a dedicated branch, not the Dependabot PR.
2. Update the runtime/toolchain first (Node, JDK, Maven, CLI).
3. Move every package in the family together and regenerate the lockfile.
4. Run the full local gate and the infrastructure CI image builds.
5. Update this file and the README pins in the same PR.

## Current pins

| Area | Pin | Reason |
|---|---|---|
| Node | 24.x | Angular 21 CLI and CI |
| Angular | 21.x | Node/CLI alignment |
| Java | 25 LTS | Spring Boot 4.2 line |
| Maven | 3.10.3 wrapper / 3.10.2 builder | wrapper downloads 3.10.3; builder image carries 3.10.2 until its digest moves |
| Spring Boot | 4.2.1 | current line on main since the Dependabot bump (2026-12-27); ADR-015 records the original 4.1 decision |
| Jackson | 3.1.x | Boot 4 default; Jackson 2 defaults kept during the transition |
| Testcontainers | 2.0.x | Boot 4 BOM and the `testcontainers-*` artifacts |
| JUnit | 6.0.x | Boot 4 BOM |
| PostgreSQL | 16 | Flyway chain and Testcontainers |
| MongoDB | 8.0 | derived extraction history |
