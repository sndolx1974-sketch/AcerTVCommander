# TVPilot — Your TV. Your control.

![TVPilot branding](assets/branding/tvpilot-thumbnail.svg)

TVPilot is a privacy-first Android companion for Android TV and Google TV. It helps owners understand, diagnose and safely troubleshoot their TVs through guided, user-performed steps. TVPilot does not claim to repair a TV automatically.

## What TVPilot is for

- Guided diagnosis for slow performance and low memory.
- App installation, storage and USB troubleshooting.
- Launcher, Bluetooth and connectivity checks.
- Read-only checks first, with plain-language explanations.
- Copyable commands and outputs that users can review with ChatGPT.
- No root required; no blind disabling of system apps.

## Current companion features

- Wireless Debugging connection over the local network.
- Read-only device, RAM, storage and Bluetooth diagnostics.
- Guided troubleshooting cards with safe checks.
- Remote controls as a secondary convenience.
- Custom app shortcuts.

## Credits

**Created and owned by Sandeep Chandiok.**

Developed with technical and development assistance from ChatGPT, an AI assistant by OpenAI. ChatGPT is not an owner, account holder or legal partner of this project.

## Security and limitations

The app uses `adb-kt` (Apache-2.0), a third-party ADB protocol library that has not been independently security-audited. Network access is used to connect to the TV over the local network. Do not expose Wireless Debugging to public networks.

The app must be built and tested on a real phone and TV before being treated as production-ready. Wireless Debugging pairing uses a temporary pairing port and six-digit code; the separate connection port is used for later connections. The app does not reuse Bugjaeger's private ADB keys.

## TV setup

1. Keep the phone and TV on the same Wi-Fi network.
2. Enable Developer options and Wireless debugging on the TV.
3. Choose Pair device with pairing code and enter the TV IP, pairing port and six-digit code in TVPilot.
4. Return to the Wireless debugging screen and enter the separate connection port.
5. Tap Connect.

If Wireless debugging is unavailable, some TV firmware may expose legacy network ADB when USB debugging is enabled. This is not supported on every TV and is not the same as physical USB-cable ADB. Legacy network ADB is unencrypted: use it only on a trusted private Wi-Fi network, never expose it to the internet, and turn debugging off when finished. The app also provides a custom-command interface; review commands carefully because they can change or damage the TV.

## Optional support

TVPilot is free to use. Donations are voluntary and do not unlock features or provide paid functionality. In the app, the Google Pay / UPI QR is displayed in **Settings → About**. The QR image is also shown below for reference; no UPI ID is printed in this README.

![Google Pay donation QR](assets/donations/google-pay-qr.png)

Thank you for supporting independent development.

## Build

The GitHub Actions workflow builds the debug APK with Java 17 and Android SDK 35. The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Design principle

TVPilot is intended to remain lightweight, local-first and non-root. It guides users through checks and explains suggested actions; the user performs each action. Destructive actions must be clearly labelled and confirmed. Plume and other user-selected launchers are not modified.
