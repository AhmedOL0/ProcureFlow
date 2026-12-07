param(
    [string]$Tag = "v$((Get-Content VERSION -Raw).Trim())",
    [string]$OutDir = "dist"
)

$ErrorActionPreference = "Stop"
$version = (Get-Content VERSION -Raw).Trim()
$target = Join-Path $OutDir "procureflow-$Tag"
New-Item -ItemType Directory -Force $target | Out-Null

git archive --format=zip --output (Join-Path $target "source.zip") $Tag
if ($LASTEXITCODE -ne 0) { throw "git archive failed for $Tag" }

Copy-Item docs/screens (Join-Path $target "screens") -Recurse
Copy-Item docs/audit/remediation-report.md $target
Copy-Item docs/operations/release-runbook.md $target
Copy-Item docs/operations/release-checklist.md $target
Copy-Item docs/operations/demo-rehearsal.md $target
Copy-Item docs/demo.md $target
if (Test-Path "CHANGELOG.md") { Copy-Item CHANGELOG.md $target }
Copy-Item VERSION $target
if (Test-Path "demo-video.mp4") { Copy-Item demo-video.mp4 $target }

$hash = (Get-FileHash (Join-Path $target "source.zip") -Algorithm SHA256).Hash
"$hash  source.zip" | Out-File (Join-Path $target "source.zip.sha256") -Encoding ascii

$zip = Join-Path $OutDir "procureflow-$Tag.zip"
if (Test-Path $zip) { Remove-Item $zip -Force }
Compress-Archive -Path (Join-Path $target "*") -DestinationPath $zip
Write-Host "archive: $zip"
Write-Host "source sha256: $hash"
