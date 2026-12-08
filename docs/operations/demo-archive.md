# Demo archive and PFE deliverables

The archive is reproducible from a tagged commit; no binary is committed
to git.

## Contents

- Source at tag `v0.1.0` (git archive).
- `docs/screens/` captures (EN, plus FR login/dashboard where present).
- `docs/audit/remediation-report.md`.
- `docs/operations/release-runbook.md` and `release-checklist.md`.
- This file, `docs/demo.md` and `CHANGELOG.md`.
- The demo video file, added at packaging time and never committed.

## Build the archive

Canonical command:

```powershell
powershell -File scripts/package-release.ps1
```

The script wraps the same steps:

```powershell
$tag = 'v0.1.0'
$out = "dist/procureflow-$tag"
New-Item -ItemType Directory -Force $out | Out-Null
git archive --format=zip --output "$out/source.zip" $tag
Copy-Item docs/screens -Destination "$out/screens" -Recurse
Copy-Item docs/audit/remediation-report.md "$out/"
Copy-Item docs/operations/release-runbook.md "$out/"
Copy-Item docs/operations/release-checklist.md "$out/"
Copy-Item docs/demo.md "$out/"
Copy-Item CHANGELOG.md "$out/"
# Add the recorded demo (not in git), then checksum:
Get-FileHash "$out/source.zip" -Algorithm SHA256 | Out-File "$out/source.zip.sha256"
Compress-Archive -Path "$out/*" -DestinationPath "dist/procureflow-$tag.zip"
```

## Restore check

1. Unzip into a clean directory.
2. `git init`, apply `source.zip`, or use the source zip directly.
3. Run `docker compose config --quiet` and `./mvnw -B verify` from the
   restored source.
4. Confirm the screenshots and report are present and dated.

## v0.1.0 record

- Tag: `v0.1.0` on merge commit `8c6cd11`, pushed 2026-11-29.
- Archive: `dist/procureflow-v0.1.0.zip`.
- `source.zip` SHA-256:
  `8F525962797603A23761F812E632301D6A22DBAB218CD9AF5C012EAF5DC83C31`.
- Restore check: expanded the archive, expanded `source.zip` (780 files),
  confirmed `backend/pom.xml`, `frontend/package.json`, FR screenshots and
  the remediation report, and `docker compose config --quiet` exited 0
  from the restored source.

This archive is the tagged release candidate from 2026-11-29. It predates
the December audit-outbox, notification, demo-seed and UI hardening on
main. Rebuild the archive only after a new tag and a signed release
checklist; do not represent the v0.1.0 archive as containing post-tag work.
