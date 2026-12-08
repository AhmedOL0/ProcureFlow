# Release runbook (local / reference deployment)

No cloud deployment is authorized from this repository. This runbook
describes the local production-shape release and the rollback that was
rehearsed against it.

## Versioning

- `VERSION` is the semantic version (`MAJOR.MINOR.PATCH`).
- A release is a git tag `v<version>` plus immutable images tagged
  `procureflow-backend:<version>` and `procureflow-frontend:<version>`.
- Never rebuild a published tag: a rollback points at the previous tag,
  not at a re-tagged `latest`.
- Images are pinned by digest in `docker-compose.yml` and the Dockerfiles;
  Dependabot proposes digest updates.

## Prepare

1. `main` is green: backend `./mvnw verify`, frontend build + Vitest +
   Playwright, infrastructure CI (compose, Terraform, image builds,
   format).
2. Bump `VERSION`, move the `CHANGELOG.md` Unreleased entries into the
   release section, and commit `chore(release): v<version>`.
3. `git tag -a v<version> -m "ProcureFlow <version>"` and push the tag.
4. Build the images:
   ```powershell
   docker build -t procureflow-backend:<version> backend
   docker build -t procureflow-frontend:<version> `
     --build-arg ANGULAR_API_URL=https://localhost:8443 frontend
   docker build -t procureflow-edge:<version> infrastructure/prod
   ```
   Record the image ids in the release notes.

## Deploy (production-shape overlay)

```powershell
$env:BACKUP_ENCRYPT_KEY = '...'
$env:MONGO_ROOT_USER = 'procureflow'
$env:MONGO_ROOT_PASSWORD = '...'
$env:APP_FRONTEND_URL = 'https://localhost:8443'
$env:ANGULAR_API_URL = 'https://localhost:8443'
docker compose -f docker-compose.yml -f docker-compose.prod.yml `
  --profile scan --profile backup --profile observability up -d --build
```

Verify: edge healthcheck `healthy`, `/` serves the SPA, `/api/v1/...`
answers through the edge, `/actuator` stays 404 at the edge, Prometheus
targets are up, and one backup has run (`/backups` timestamp + metric).

## Rollback

The previous image ids are immutable and the database is backward
compatible within one minor version (Flyway migrations are append-only;
a newer schema refuses older code, so a rollback across a migration head
requires restoring the matching database backup, not just the image).

1. Stop the app: `docker compose ... stop edge frontend backend`.
2. Re-tag or reference the previous image ids in a compose override:
   ```yaml
   services:
     backend:
       image: procureflow-backend:<previous>
     frontend:
       image: procureflow-frontend:<previous>
   ```
3. `docker compose ... up -d edge frontend backend`.
4. Verify the same checks as deploy.
5. If the rollback crosses a migration head, restore the pre-release
   dump/PITR point first (see `infrastructure/prod/README.md`), then boot
   the previous image.

Rollback drill (2026-11-29, local): the frontend image was built as
`procureflow-frontend:0.1.0`, tagged `0.0.9` as the previous release, and
served on :18080. The `0.1.0` container answered HTTP 200, was stopped,
and the `0.0.9` tag answered HTTP 200 with the same command. This proves
the tag-switch step and immutable image reference. A full-stack rollback
across a migration head still needs a restore on the target host; record
that drill before the next release.

## Post-release

- Tag is immutable; `VERSION`, README counts and the Jira release ticket
  match it.
- Keep the last two tagged image ids and one base backup + WAL window.
- Update `docs/operations/demo-archive.md` with the tag and checksums.
