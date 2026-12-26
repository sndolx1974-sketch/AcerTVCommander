# SmartTVPilot

**Make your TV work better. Understand every change. Stay in control.**

SmartTVPilot is a phone companion for Android TV and Google TV owners. It aims to make TV health checks, safe optimisation, app management and everyday control understandable without requiring technical knowledge.

SmartTVPilot is being developed as a community-driven project. Ideas, device reports, careful testing, documentation improvements and reviewed code contributions are welcome.

> SmartTVPilot is a distinct product identity and experience. It is not a TVPilot rebrand. The TP-0.1.0 branch is the isolated development track for this product.

## What it aims to do

- **Improve My TV** — guided assessment, clear findings and prioritised recommendations.
- **Storage** — understand internal storage use and explore safe ways to free space.
- **Apps** — find, launch and manage supported TV apps with clear safeguards.
- **TV Health** — memory, swap, device, network and connectivity diagnostics.
- **Remote** — practical controls for a connected TV.
- **ADB Command Centre** — run reviewed shell commands through the app's TV connection, with output available to the user.
- **Help** — plain-language setup, connection and recovery guidance.

These are product areas, not a claim that every capability is complete on every device. Features must be labelled as available, device-dependent, planned or unavailable until their code paths and device behaviour are verified.

## Stimulus TV launcher

SmartTVPilot bundles **Stimulus 0.2.0**, an independently implemented Android
TV launcher inspired by useful ideas from CleanYourTV and Plume. Stimulus has
its own application code, visual identity, and launcher registration; it does
not require Plume or the CleanYourTV source tree to run.

The current standalone foundation includes TV-remote navigation, installed-app
discovery, app launching, a recently opened row, a favourites dock (long-press
an app tile to add or remove it), and a streaming-app shortcut row. The
Continue Watching row launches supported streaming apps so their own playback
history can resume inside those apps. Android TV does not provide a universal
public API for one launcher to read every other app's playback position or
catalogue, so Stimulus does not claim cross-app content-level resume.

Stimulus registers as a selectable Android HOME activity. The TV owner chooses
whether to make it the default launcher through Android's own launcher
selection flow. This branch keeps the TV package ID `com.smarttvpilot.tv`,
versionCode 4, and versionName 0.2.0. The SmartTVPilot phone app continues to
bundle the launcher APK.

Feature inspiration is credited in
[`tv-launcher/THIRD_PARTY_NOTICES.md`](tv-launcher/THIRD_PARTY_NOTICES.md).
The standalone implementation does not currently bundle upstream CleanYourTV
source, Outfit font files, or Fluent Emoji artwork.

## Community-led development

There are many Android TV and Google TV brands, firmware versions and hardware configurations. Community testing can help build a reliable compatibility picture instead of assuming that one TV behaves like every other TV.

You can help by:

- Reporting your TV brand, exact model, Android/Google TV version and firmware version.
- Sharing reproducible bugs, diagnostic output with personal information removed, and what you expected to happen.
- Suggesting features and explaining the problem they would solve.
- Testing fixes on real hardware and reporting both successes and failures.
- Improving setup guides, translations, troubleshooting steps and device profiles.
- Submitting focused pull requests after reading the contribution and safety guidance.

**Start here:** [Report a bug](https://github.com/sndolx1974-sketch/AcerTVCommander/issues/new?template=bug_report.yml) · [Suggest an idea](https://github.com/sndolx1974-sketch/AcerTVCommander/issues/new?template=feature_request.yml) · [Report device compatibility](https://github.com/sndolx1974-sketch/AcerTVCommander/issues/new?template=device_compatibility.yml) · [Read CONTRIBUTING.md](CONTRIBUTING.md) · [View the roadmap](ROADMAP.md)

Please search existing issues before opening a duplicate. Be respectful and constructive; disagreement about implementation is welcome, personal attacks are not.

## Safety comes first

TV maintenance commands can behave differently across manufacturers and firmware versions. SmartTVPilot follows these principles:

- Prefer read-only diagnostics before proposing changes.
- No root requirement and no root-only promises.
- Never blindly bulk-disable or remove system packages.
- Never clear app data under a cache-cleaning label.
- No silent force-stop, uninstall, disable or reboot.
- Explain the purpose, impact and reversibility of changes before asking for confirmation.
- Require individual confirmation for risky actions; do not bundle destructive commands.
- Stop and reassess if a command returns an unexpected result.
- Verify outcomes where possible; do not equate lower RAM usage with guaranteed speed gains.

Unknown packages and device-specific behaviour must be treated as unknown until verified. See [the safety policy](docs/TVPILOT_SAFETY_POLICY.md).

## Connection and privacy

SmartTVPilot connects to the TV over the local network using Android Debug Bridge (ADB). Secure Wireless Debugging pairing requires the pairing code displayed by the TV and TV-side approval. A legacy network ADB fallback may be available on some devices; it is unencrypted and must only be used on a trusted private network. **Never expose ADB debugging services to the public internet.**

Diagnostics are intended to remain local to the phone and TV. Do not post pairing codes, IP addresses, serial numbers, account details, passwords or unredacted logs in public issues. Any future feature that sends data elsewhere must clearly disclose that behaviour.

## Compatibility and testing

Compatibility depends on TV model, Android version, firmware, network configuration and available debugging services. A successful connection does not guarantee that every management command is supported.

When reporting a test, include the exact model and firmware where possible, the app version/build, the steps taken, the result, and whether the test was performed on a physical TV or emulator. Mark untested behaviour as **not tested** rather than assuming it works.

Community reports are evidence, not universal guarantees. Device-specific capabilities must be checked before actions are offered.

## Development status

- **Project:** TP-0.1.0
- **Development branch:** `project/smarttvpilot-restart-build58`
- **Application ID:** `com.smarttvpilot.app`
- **Version:** 0.1.0 (development)

This repository is under active development. Builds and individual features may still need hardware validation. A successful CI build does not by itself mean the APK has been fully tested on a physical TV. Check the [Actions page](https://github.com/sndolx1974-sketch/AcerTVCommander/actions) for build history and the Releases page for any published release.

## Credits and ownership

Created and owned by **Sandeep Chandiok**.

Developed with technical assistance from ChatGPT, an AI assistant by OpenAI. ChatGPT is not an owner, account holder or legal partner of this project.

## Optional project support

If you find the project useful and wish to support its development, you may do so voluntarily using the QR code below. Support is entirely optional, does not unlock features, and is not required to install, use, report issues or contribute.

![Optional SmartTVPilot project support QR code](assets/project-support-qr.png)

---

*SmartTVPilot is community-assisted software. Always review a proposed action and understand its effect on your own device before proceeding.*
