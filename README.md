# TVPilot — Your TV. Your control.

TVPilot is a privacy-first Android companion for Android TV and Google TV. It connects directly to the TV using Wireless Debugging (ADB over TLS) on the local network. It does not require root, Bugjaeger, a cloud account, analytics, or paid services.

## v0.3.0 redesign

- New dark navy and teal dashboard identity.
- Pairing and connection in one clearly labelled panel.
- Quick remote controls: Home, Back, OK, D-pad and volume.
- Read-only device, RAM, storage and Bluetooth diagnostics.
- One-tap launch shortcuts for YouTube TV and Stremio.
- Diagnostic output panel and guarded restart confirmation.
- Keeps the existing application ID so the redesign can update the v0.2 package.
- ADB key remains in app-private storage; pairing code is not persisted.

## Security and limitations

The app uses `adb-kt` (Apache-2.0), a third-party ADB protocol library that has not been independently security-audited. Network access is used to connect to the TV over the local network. Do not expose Wireless Debugging to public networks.

The app must be built and tested on a real phone and TV before being treated as production-ready. Wireless Debugging pairing uses a temporary pairing port and six-digit code; the separate connection port is used for later connections. The app does not reuse Bugjaeger's private ADB keys.

## TV setup

1. Keep the phone and TV on the same Wi-Fi network.
2. Enable Developer options and Wireless debugging on the TV.
3. Choose Pair device with pairing code and enter the TV IP, pairing port and six-digit code in TVPilot.
4. Return to the Wireless debugging screen and enter the separate connection port.
5. Tap Connect.

## Build

The GitHub Actions workflow builds the debug APK with Java 17 and Android SDK 35. The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Design principle

TVPilot is intended to remain lightweight, local-first and non-root. Destructive actions must be clearly labelled and confirmed. Plume and other user-selected launchers are not modified.
