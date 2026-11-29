# Demo archive and PFE deliverables

The archive is reproducible from a tagged commit; no binary is committed
to git.

## Contents

- Source at tag `v0.1.0` (git archive).
- `docs/screens/` captures (EN, plus FR login/dashboard where present).
- `docs/audit/remediation-report.md`.
- `docs/operations/release-runbook.md` and `release-checklist.md`.
- This file and `docs/demo.md` (5-minute script).
- The demo video file, added at packaging time and never committed.

## Build the archive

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

Record the tag, date, archive SHA-256 and restore result here for each
release. At v0.1.0 the archive is built from commit `v0.1.0` after the
release tag is pushed; the SHA-256 is filled in at packaging time.
