# Release readiness review

This document records checks against the current source branch and must be updated with evidence before a public release.

## Repository hygiene
- [x] Added a baseline .gitignore for Android build output, local configuration and signing material.
- [x] Added a security reporting policy.
- [ ] Scan every branch and the complete Git history for credentials, signing material and private data.
- [ ] Confirm no generated APKs, local.properties, ADB keys or signing files are tracked.
- [ ] Review repository ZIP archives and their contents.

## Application security
- [x] Manifest reviewed: backup is disabled and cleartext traffic is disabled.
- [ ] Review and decide whether legacy unencrypted TCP ADB should remain available.
- [ ] Review arbitrary custom shell command execution and confirmation UX.
- [ ] Verify pairing codes are never persisted and ADB keys remain private to app storage.
- [ ] Review all mutating commands against the Green/Amber/Red safety policy.
- [ ] Test pairing, reconnection, disconnect and failure handling on supported TVs.

## Build and distribution
- [x] Existing workflow declares read-only contents/actions permissions.
- [ ] Pin third-party GitHub Actions to verified full commit SHAs.
- [ ] Run a clean build from this branch and inspect the resulting APK.
- [ ] Verify package ID, version, signing certificate and in-place update compatibility.
- [ ] Verify the final APK artifact exists and install/test it on a real phone and TV.
- [ ] Keep only intended release APKs in the distribution location.

## Product requirements
- [x] Wireless debugging instructions explain IP address, pairing port, pairing code and separate connection port.
- [x] The app contains a legacy network ADB option for compatible TV firmware; this is not physical USB ADB and is unencrypted.
- [ ] Test the legacy mode only on a trusted network and document device/firmware compatibility.
- [ ] Confirm the dashboard against the approved design and test on a phone.
- [ ] Obtain the owner's genuine donation QR/payment details, verify them, integrate the QR and test scanning.
- [ ] Update README and release notes with the final verified feature set.

## Publication gate
- [ ] All security findings resolved or explicitly accepted by the owner.
- [ ] All release tests passed with evidence.
- [ ] Owner confirms the final public-release commit and visibility change.

A checked box means the source or repository state was inspected. It does not imply a successful real-device test unless the item explicitly says so.
