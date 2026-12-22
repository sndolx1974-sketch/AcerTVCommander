# SmartTVPilot

**Make your TV work better. Understand every change. Stay in control.**

SmartTVPilot is a phone companion for Android TV and Google TV owners. It aims to make TV health checks, safe optimisation, app management and everyday control understandable without requiring technical knowledge.

> SmartTVPilot is a new product identity and experience. It is not a TVPilot rebrand. The TP-0.1.0 branch is the isolated development track for the new product.

## Product experience

- **Improve My TV** — guided assessment, clear findings and prioritised recommendations.
- **Storage** — understand internal storage use and explore safe ways to free space.
- **Apps** — find, launch and manage supported TV apps with clear safeguards.
- **TV Health** — memory, swap, device, network and connectivity diagnostics.
- **Remote** — practical controls for a connected TV.
- **Help** — plain-language setup, connection and recovery guidance.

These are product areas, not a claim that every capability is complete. Features will be labelled as available, device-dependent, planned or unavailable until their code paths and device behaviour are verified.

## Safety comes first

- Read-only checks before changes.
- No root requirement and no root-only promises.
- No blind bulk disabling or removal of system packages.
- Never clear app data under a cache-cleaning label.
- No silent force-stop, uninstall, disable or reboot.
- Individual confirmation and recovery guidance for risky actions.
- Show measured before-and-after results; never promise speed gains from lower RAM usage alone.

## Connection and privacy

SmartTVPilot connects to the TV over the local network using Android Debug Bridge (ADB). Secure Wireless Debugging pairing requires the pairing code displayed by the TV and TV-side approval. A legacy network ADB fallback may be available on some devices; it is unencrypted and must only be used on a trusted private network. Do not expose debugging services to the internet.

Diagnostics are intended to remain local to the phone and TV. The app must clearly disclose any future feature that sends data elsewhere.

## Compatibility

Compatibility depends on TV model, Android version, firmware, network configuration and available debugging services. A successful connection does not guarantee that every management command is supported. Device-specific capabilities must be checked before actions are offered.

## Development status

**Project:** TP-0.1.0  
**Branch:** `project/smarttvpilot-tp-0.1.0`  
**Application ID:** `com.smarttvpilot.app`  
**Version:** 0.1.0 (development)

The existing TVPilot implementation is being audited and selectively reused. A feature is not considered complete until it builds, has a reviewed success and failure path, and is tested on a supported TV or explicitly marked as awaiting hardware validation.

## Credits

Created and owned by **Sandeep Chandiok**.

Developed with technical assistance from ChatGPT, an AI assistant by OpenAI. ChatGPT is not an owner, account holder or legal partner of this project.

## Optional development support

Support is voluntary and never required to install, use or access features. Donations do not unlock functionality. Donation details will be published only after the new product identity and support materials are reviewed.
