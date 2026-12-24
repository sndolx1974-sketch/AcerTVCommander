# SmartTVPilot build artifacts

APK binaries are published as GitHub Actions artifacts, not committed to the source repository.

## Current build policy

- Keep the latest successful SmartTVPilot CI artifact for testing.
- Retain CI artifacts for **14 days** to avoid accumulating obsolete APKs.
- After a build is verified on real hardware, preserve a known-good release separately when a formal release is published.
- Do not treat a successful CI build as proof of runtime compatibility.

## Verification before distribution

Check installation, app launch, package ID, version, signing certificate, upgrade compatibility, phone-to-TV pairing, and core diagnostics/actions on supported hardware.

## Repository hygiene

Generated APKs, AABs, Gradle outputs, signing material, and local build files are excluded by the root `.gitignore`. Never commit generated APK binaries or signing credentials.
