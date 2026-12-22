# TVPilot APK archive

This folder is reserved for verified TVPilot APK downloads and their retention record.

## Retention policy

Keep only:
- The latest successful build for the current development version.
- The most recent known-good APK for rollback.
- One additional earlier known-good APK only when it provides a distinct recovery point.

Do not add APKs from failed builds. Keep GitHub Actions run records and logs for build diagnostics.

## Current retained build references

- **0.6.3 — Build #97**: latest successful build, built from the latest legacy TCP diagnostics commit.
  https://github.com/sndolx1974-sketch/AcerTVCommander/actions/runs/51021184854
- **0.6.1 — Build #89**: known-good backup.
  https://github.com/sndolx1974-sketch/AcerTVCommander/actions/runs/51014120612
- **0.6.0 — Build #79**: earlier rollback point.
  https://github.com/sndolx1974-sketch/AcerTVCommander/actions/runs/51005496001

Build success does not by itself mean device-tested or approved for release. Before distributing an APK, verify its package ID, version code, signing certificate, and upgrade compatibility.

> APK binaries are retained as GitHub Actions artifacts rather than committed into this source folder. The GitHub Actions artifact cleanup must be performed separately; this repository integration can list and download artifacts but does not expose artifact deletion.
