# Release checklist

Sign once per release. A checked box means the command ran on the release
commit, not that it usually passes.

## Code and tests

- [ ] Backend runs on JDK 25 (`java -version`) with the Spring Boot 4.1.3
  parent.
- [ ] `main` is green on GitHub Actions: backend, frontend, contract,
  infrastructure, security.
- [ ] `cd backend && ./mvnw -B verify` green locally (248 IT + 150
  unit/ArchUnit).
- [ ] `cd frontend && npm run build && npm test` green (85 Vitest).
- [ ] `cd frontend && npm run test:e2e` green (121 Playwright runs).
- [ ] `docker compose config --quiet` and the prod overlay config green.
- [ ] `terraform fmt -check -recursive && terraform validate` green.

## Data and security

- [ ] Migration head matches `VERSION` notes; `ddl-auto=validate` boot on
  a fresh database.
- [ ] No secret, token, password or real tenant data in the diff, logs,
  screenshots or release notes.
- [ ] `.env.example` boots with placeholders replaced; JWT secret >= 64
  chars.
- [ ] Backup ran and a restore was verified on scratch data; WAL prune
  window is longer than the oldest base.
- [ ] Dependabot, Trivy and npm audit have no open blocking finding, or
  each exception is written down.

## Release

- [ ] `VERSION` bumped, `CHANGELOG.md` updated, tag `v<version>` created.
- [ ] README status, `CHANGELOG.md` and the tag agree (release candidate
  versus released).
- [ ] Images built, tagged and their ids recorded.
- [ ] Deploy verified through the edge: SPA, `/api/v1`, `/actuator` 404.
- [ ] Rollback command and previous image ids are in the release note.
- [ ] Jira release ticket and epic links updated.
- [ ] Demo archive built (see `docs/operations/demo-archive.md`).

Signed: ____________________  Date: __________
