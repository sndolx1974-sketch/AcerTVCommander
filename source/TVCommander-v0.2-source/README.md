# Acer TV Commander (early build project)

An independent Android controller for an Acer R4G / Android TV. The app uses Android Wireless Debugging (ADB over TLS) directly from the phone; it does not depend on Bugjaeger, Automate, root, analytics, or a cloud account.

## Current prototype scope
- Pair with the TV using its Wireless debugging pairing code.
- Connect using the separate Wireless debugging connection port.
- Home, Back, D-pad, OK, volume controls.
- Launch YouTube TV and Stremio.
- Read RAM and Bluetooth manager diagnostics.
- Confirm before rebooting.
- ADB key is stored in app-private storage; pairing code is not persisted.

## Important
This source project has **not been compiled or tested on a physical phone/TV** in the creation environment. It is not an APK yet. The build workflow below is intended to compile it in GitHub Actions. Review the build logs and test before trusting it with system operations.

The app uses `adb-kt` (Apache-2.0), a third-party ADB protocol library. It has not been independently security-audited. The app requests network access only to connect to the TV on your local network. Do not expose Wireless Debugging to public networks.

## TV setup
1. Keep the phone and TV on the same Wi-Fi network.
2. On TV, open Settings > System > About and enable Developer options if needed (tap Build several times).
3. Open Developer options > Wireless debugging and enable it.
4. Choose Pair device with pairing code. Enter the displayed IP address, pairing port, and six-digit code in the app.
5. Return to the Wireless debugging screen and note the separate IP address and connection port. Enter that port in the app and tap Test connection.
6. Pairing code is temporary. Do not share it with anyone.

## Build
Open this folder in Android Studio (Hedgehog or newer) and build `app` > `assembleDebug`, or push the project to GitHub and use the included Actions workflow. The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Limitations
- This prototype expects Android 11+ Wireless Debugging TLS on the TV. It does not reuse Bugjaeger's private ADB keys or existing TCP connection automatically.
- Pairing/connection APIs and dependency resolution need a real Gradle build and device test before this can be called a working APK.
- This first version does not implement ChatGPT cloud integration. That requires a separately designed, authenticated bridge; do not expose a raw shell endpoint to the internet.
