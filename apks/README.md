# TVPilot APK archive

APK binaries are stored as GitHub Actions artifacts, not committed into this source repository.

## Current build

- **TVPilot v0.6.5 — Build #113**: latest successful CI build (compile/package success; runtime navigation remains unverified).
  https://github.com/sndolx1974-sketch/AcerTVCommander/actions/runs/51033372741

## Retention guidance

Retain the latest successful build and, once verified on a real phone and TV, one known-good rollback build. Older and superseded build artifacts should be removed from GitHub Actions when artifact-deletion access is available.

Do not distribute an APK solely because CI passed. Verify installation, Settings/About navigation, package ID, version code, signing certificate, upgrade compatibility, and the core TV connection/diagnostic flows.

## Repository hygiene

Generated APKs, AABs, Gradle outputs, signing material, and local build files are excluded by the root `.gitignore`. Do not commit APK binaries into this repository.
