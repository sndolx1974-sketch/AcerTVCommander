# Project TP-0.1.0 — SmartTVPilot

**Project codename:** TP-0.1.0  
**Product name:** SmartTVPilot  
**Status:** Foundation / product definition  
**Working branch:** `project/smarttvpilot-tp-0.1.0`

## Vision

Build one polished Android phone companion that brings together the most useful capabilities found across Android TV and Google TV optimisation, app-management, diagnostics, launcher-help and remote-control tools.

SmartTVPilot is intended to make capable tools approachable: users should see the action and the result first, with technical explanations available when they want them.

## Product principles

1. **Outcome first:** minimise setup, choices and reading before a useful result.
2. **Safe by default:** run read-only checks first; never silently disable, uninstall, force-stop or reboot.
3. **Device-aware:** detect Android version, manufacturer, model and available capabilities before offering actions.
4. **Reversible where possible:** explain side effects and provide restore guidance or backup before changes.
5. **Honest results:** report measured before/after values; never promise a speed improvement based only on lower RAM use.
6. **Local-first and privacy-conscious:** keep diagnostics and ADB activity on the local network; explain any data leaving the device.
7. **Incremental delivery:** preserve known-good builds and integrate features in small, testable stages.

## Proposed product areas

- **Quick Optimise:** one-tap read-only assessment, prioritised findings and user-approved safe actions.
- **Clean & Storage:** cache trimming, storage analysis and space-management guidance.
- **App Manager:** inspect, launch, force-stop, disable/enable or uninstall only where supported and with explicit safeguards.
- **TV Health:** RAM, swap, storage, device, network, Bluetooth and service diagnostics.
- **TV Remote:** practical everyday controls.
- **Launcher & Recovery:** launcher guidance, troubleshooting and carefully scoped backup/restore support.
- **Advanced Tools:** ADB command library and expert tools, separated from everyday actions.

These are product goals, not claims that every capability is implemented today. Each feature must be marked as implemented, device-dependent, planned or unavailable until verified.

## TP-0.1.0 first milestone

1. Audit the current TVPilot code and identify reusable, verified functionality.
2. Define the home-screen information hierarchy and Quick Optimise flow.
3. Create a clean dashboard prototype using existing project dependencies where practical.
4. Keep current working branches and release artifacts untouched.
5. Build and review the new branch before proposing any merge.

## Quick Optimise behaviour

1. Connect to the TV with explicit TV-side authorization.
2. Run read-only checks and detect which capabilities are actually available.
3. Present a short health summary and the single highest-value safe recommendation.
4. Let the user inspect the reason and expected effect.
5. Require confirmation for any change.
6. Re-check the TV and show measured results, including when no measurable improvement occurred.

## Safety boundaries

- No root requirement or root-only promise.
- No blind bulk disabling or removal of system packages.
- No automatic force-stop of the foreground app, launcher or system-critical packages.
- Never clear app data under a cache-cleaning label.
- Legacy unencrypted network ADB, if retained, must be clearly distinguished from secure Wireless Debugging TLS and carry a strong trusted-network warning.
- Destructive or difficult-to-reverse actions require individual confirmation and a recovery explanation.
- Device-specific operations must be capability-checked and tested before being exposed as supported.

## Baseline and repository discipline

This project branch starts from the existing `security/release-readiness` branch so the prior TVPilot work remains available as a reference. Do not rewrite or delete existing branches, tags, release artifacts or the default branch as part of TP-0.1.0.

The existing application is a phone companion for Android TV / Google TV. Its current implementation includes ADB pairing/connection, remote controls, RAM/swap and storage diagnostics, app listing/launching, guarded force-stop, cache trimming and guidance. These capabilities must be re-audited and tested before being represented as SmartTVPilot release features.

## Release gate

A feature is not complete merely because code exists. Completion requires a successful build, a review of the actual code path, a clear failure state, and testing on a real supported TV or an explicitly documented reason why hardware testing is pending.
