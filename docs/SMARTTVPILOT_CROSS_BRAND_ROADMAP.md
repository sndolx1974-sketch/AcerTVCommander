# SmartTVPilot — cross-brand product scope and feature audit

**Product goal:** help owners of slow, cluttered or poorly performing Android TV and Google TV devices across manufacturers. Acer R4G is a test device only, not the target market.

**Reference projects:** TROYPOINT TV Optimizer, CleanYourTV and TidyTV. Learn from their capabilities and engineering; do not copy code, lists, artwork or assets without reviewing source licences, attribution and provenance.

## Product principles

- Preserve SmartTVPilot's own identity and approachable, guided experience.
- Android TV and Google TV are the primary platforms. Fire TV is a separate compatibility target and must be labelled only after testing. Do not claim Samsung Tizen or LG webOS support without platform-specific implementations.
- Read first, explain second, change only with informed consent.
- Compatibility is determined by model, device codename, firmware fingerprint, Android version and observed capabilities—not brand name alone.
- Never treat a similar-model list as proof of exact-model testing.
- Protect launchers, setup, system UI, package installer, input methods, TV inputs, connectivity, Play services/store and other critical packages.
- Back up before changes; record intent before every write; verify the resulting TV state; support rollback and interrupted connections.
- Never label cache trimming as data clearing; never promise speed gains from lower RAM use alone.
- Features are not complete until success, failure, cancellation, disconnect and recovery paths are reviewed and relevant hardware tests are recorded.

## Current branch audit

Audit basis: source at `project/smarttvpilot-tp-0.1.0`, commit `7dad81fdfb4b312e642da87531433778c7017263`. This is a source inspection, not a hardware certification.

| Capability | Current status | Notes / next work |
|---|---|---|
| Secure wireless ADB pairing and legacy network ADB guidance | Partial | ADB connection exists; validate pairing/reconnect and make legacy unencrypted mode opt-in and clearly warned. USB debugging guidance is not equivalent to a native USB-host transport. |
| Cross-brand device identity | Partial | Reads model/manufacturer/device/fingerprint. Maintenance profile logic still singles out Acer R4G; replace with a general capability/profile model and exact/similar/unknown confidence. |
| TV health: RAM, storage, swap and device checks | Partial | Read-only readings exist; expand CPU, process pressure, uptime, network and repeatable before/after measurements; handle unavailable readings honestly. |
| Safe optimisation | Partial | Read-only inventory and animation-scale maintenance exist. Cache trim is a request, not proof of reclaimed storage. No broad debloat should be enabled without a verified model-aware policy. |
| App inventory and app controls | Partial | App inventory/review, launch and individually confirmed force-stop paths exist. No verified bulk disable/uninstall. Add labels, categories, package provenance, risk explanation and post-action state verification. |
| Model-aware app recommendations | Missing / early foundation | Local guidance engine exists, but no maintained cross-brand tested profile catalogue is integrated. Build provenance, test date, firmware scope and confidence into every profile. |
| Backup and change history | Partial | One phone-side SharedPreferences snapshot stores packages, enabled/disabled state, Home and animation scales. It is not a dated exportable backup, full settings backup or durable TV-side undo journal. |
| Recovery after disconnect | Partial | Connection/error handling exists, but a durable intent-before-write journal and reconnect-driven rollback workflow need implementation and tests. |
| TV launcher module | Integrated as source submodule; user flow incomplete | CleanYourTV launcher is pinned as a submodule and Gradle module. Confirm build outputs, licensing/asset notices, installation, discovery, TV-side confirmation, HOME verification and stock-launcher rollback. No launcher switch should be enabled by assumption. |
| Phone remote | Partial | Basic key-event remote controls exist. Add tested D-pad, keyboard/text entry, media controls, volume/power capability checks and connection feedback. |
| TV app launching | Implemented in part | Launchable apps are inventoried and can be opened; improve labels and error reporting. |
| File transfer / APK installation | Missing | Add safe transfer to user-accessible storage and explicit APK install confirmation; no silent sideloading. |
| Network diagnostics / speed test | Partial | Connection discovery exists; no complete measured network diagnostics or speed test. |
| Advanced ADB / automation | Partial | Custom ADB command path exists with confirmation. Add command risk classification, preview, allow/deny policy and audit trail. |
| Firmware-update rechecks | Missing | Add repeatable snapshots/diffs for packages, enabled states, Home and supported settings; do not auto-reapply old changes. |
| Guided help and recovery | Partial | Connection, launcher and troubleshooting guidance exists. Expand plain-language flows, device-specific recovery and capability explanations. |
| Fire TV compatibility | Unverified | Do not advertise as supported until a separate Fire OS test matrix and safe command policy exist. |
| Tizen / webOS | Out of scope for Android ADB implementation | Do not claim support without separate platform-specific apps and integration. |

## Implementation order for the next updates

### P0 — safety and correctness
1. Replace the Acer-only maintenance profile branch with cross-brand device identity and capability detection. Unknown devices remain read-only/conservative.
2. Build an explicit capability and compatibility result: exact tested, similar/unverified, unsupported or incomplete.
3. Expand backup to dated, exportable configuration snapshots; include device identity, packages and enabled states, Home, supported settings and measurement baseline. Exclude credentials, ADB private keys and account data. Clearly state that this is not a full device backup.
4. Add an append-only operation journal: intent persisted before writes, command/result, observed post-state, timestamps and rollback status.
5. Verify every write by querying the resulting TV state. Stop subsequent operations on mismatch, timeout or disconnect; provide a safe recovery path.

### P1 — optimisation and app intelligence
6. Create a reviewed, source-attributed model/firmware profile catalogue with protected packages and test evidence.
7. Add app labels, purpose, system/user classification, risk explanation and individual reversible controls. No default bulk disable/uninstall.
8. Expand health diagnostics and measured before/after reporting. Distinguish memory pressure, storage pressure and normal Android caching.
9. Add firmware-update drift detection and review-only recommendations.

### P2 — control and convenience
10. Complete remote controls and text entry.
11. Add file transfer and explicitly confirmed APK installation.
12. Add network diagnostics and a measured speed test.
13. Add safe advanced ADB/automation workflows with preview, risk classification and audit log.

### P3 — launcher and platform expansion
14. Complete the bundled TV launcher experience only after build, install, D-pad, Home-selection, reboot and rollback tests.
15. Test Fire TV separately before claiming support.
16. Keep Tizen/webOS outside the Android feature claims until separately engineered.

## Release acceptance

- Build and unit tests pass.
- Every operation has success, failure, cancel, timeout and disconnect handling.
- No destructive action is hidden behind a friendly label.
- Before/after state is measured and reported; command acceptance is not treated as proof.
- Backup export is readable and tested; restore never blindly overwrites newer user choices.
- Device profile claims include model/codename, firmware scope, test evidence and confidence.
- Hardware testing is recorded by exact device and firmware. Untested features remain visibly labelled as unverified.

## Reference projects

- TROYPOINT TV Optimizer — feature inspiration; review its current distribution and implementation before adapting.
- CleanYourTV — launcher and model-specific list inspiration; retain upstream attribution and review each asset/list licence.
- TidyTV — backup-first operations, protected packages, operation journal, verification, recovery and launcher handover inspiration; inspect source and licence before reuse.

This document defines direction and audit status. It does not claim that planned or partially implemented capabilities are already complete.
