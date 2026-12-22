# TVPilot APK archive

This folder is reserved for verified TVPilot APK downloads.

## Retention policy

Keep only:
- The latest successful build for the current development version.
- The most recent known-good APK for rollback.
- One additional earlier known-good APK only when it provides a distinct recovery point.

Do not add APKs from failed builds. Keep GitHub Actions run records for build diagnostics.

## Current verified build references

- **0.6.1 — Build #89**: successful GitHub Actions run; latest successful development build.
  https://github.com/sndolx1974-sketch/AcerTVCommander/actions/runs/51014120612
- **0.6.0 — Build #79**: successful rollback candidate.
  https://github.com/sndolx1974-sketch/AcerTVCommander/actions/runs/51005496001
- **0.6.0 — Build #78**: earlier successful backup.
  https://github.com/sndolx1974-sketch/AcerTVCommander/actions/runs/51003091313

Build success does not by itself mean device-tested or approved for release. Before distributing an APK, verify its package ID, version code, signing certificate, and upgrade compatibility.

> APK binaries are currently retained as GitHub Actions artifacts. This README establishes the archive location and retention policy; it does not copy binary APK files into this folder.
