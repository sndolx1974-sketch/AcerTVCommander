# TVPilot — Your TV. Your control.

![TVPilot branding](assets/branding/tvpilot-thumbnail.svg)

TVPilot is a privacy-first Android phone companion for Android TV and Google TV. It guides owners through user-performed diagnosis and troubleshooting. It is not installed on the TV and does not repair a TV automatically.

## What TVPilot is for

- Guided diagnosis for slow performance and low memory.
- App installation, storage, USB and connectivity troubleshooting.
- Launcher and Bluetooth checks.
- Read-only checks first, with plain-language explanations.
- ADB commands executed from the phone after secure TV pairing.
- No root required and no blind disabling of system apps.

## Current companion features

- Same-Wi-Fi discovery for the selected ADB mode: legacy `_adb._tcp` when Wireless Debugging is OFF, or secure Wireless Debugging TLS when it is ON. Discovery now holds a Wi-Fi multicast lock while active.
- Automatic detection of the TV address and temporary pairing port when the TV exposes its pairing service.
- User-entered six-digit pairing code and TV-side approval; TVPilot does not bypass authorization.
- Automatic discovery of the separate connection port after pairing.
- Secure reconnection using the app's own locally stored ADB key while Wireless Debugging remains enabled.
- Legacy Network ADB is the default mode (Wireless Debugging switch OFF); secure Wireless Debugging can be selected as the alternate mode. Legacy ADB is unencrypted and must be used only on a trusted private home network.
- Manual IP/port entry remains available as a fallback when the TV or router does not advertise ADB services.
- Read-only device, RAM, storage and Bluetooth diagnostics, with live RAM and swap readings refreshed every 15 seconds while connected.
- Dedicated Apps screen that lists only user-installed apps with TV launcher activities, launches them directly and shows package details.
- Recently Used apps are saved on the phone and remain listed across TVPilot restarts. The list updates when TVPilot is connected and its memory monitor observes the foreground app; it does not track usage while TVPilot is closed.
- Optional project-support QR is displayed in this GitHub README only; it has been removed from the app to keep the About screen stable.
- Build #128 (v0.7.3) was produced with a temporary CI signing key. It cannot update an existing TVPilot installation signed with a different key; installing it may require uninstalling the existing app, which clears app settings and the saved ADB pairing key. Each separately generated CI build uses a different temporary key and may also require uninstalling the prior build.
- Launcher guide links: [Projectivy official website](https://projectivylauncher.com/) and [Google Play](https://play.google.com/store/apps/details?id=com.spocky.projengmenu); [FLauncher official GitLab project](https://gitlab.com/flauncher/flauncher) and [Google Play](https://play.google.com/store/apps/details?id=me.efesser.flauncher).
- Force-stop is restricted to individually confirmed user-installed apps; system apps and launchers are protected. Cache cleaning never clears app data.

## First-time TV setup

1. Connect the phone and TV to the same Wi-Fi network.
2. On the TV, enable Developer options and Wireless debugging.
3. In TVPilot, open Settings. The app searches for the TV's Wireless Debugging pairing service.
4. On the TV, choose **Pair device with pairing code** and keep that screen open.
5. TVPilot detects the TV address and pairing port. Enter the six-digit code displayed on the TV.
6. Tap **Pair this phone with the TV** and approve pairing on the TV if prompted.
7. TVPilot then discovers the separate connection service and attempts a secure connection using the paired key. The TV's authorization remains required.

If the TV does not advertise its Wireless Debugging services, open **Manual connection fallback** in Settings. Some firmware exposes legacy network ADB when USB debugging is enabled. This is not supported on every TV and is not physical USB-cable ADB. Legacy network ADB is unencrypted: use it only on a trusted private Wi-Fi network, never expose it to the internet, and turn debugging off when finished.

## Safety model

- **Green:** read-only checks or verified low-risk actions.
- **Amber:** explain the change, side effects and reversibility, then ask for approval.
- **Red:** explain each step, require individual confirmation, verify results and stop if anything unexpected happens.
- Cache cleaning must never clear app data. Unknown or system-critical packages must be escalated rather than disabled.

## Credits

**Created and owned by Sandeep Chandiok.**

Developed with technical and development assistance from ChatGPT, an AI assistant by OpenAI. ChatGPT is not an owner, account holder or legal partner of this project.

## Security and limitations

The app uses adb-kt (Apache-2.0), a third-party ADB protocol library that has not been independently security-audited. ADB connections are limited to the local network. Pairing codes are temporary and are not stored. The app uses its own ADB key and does not reuse Bugjaeger's private keys. Do not expose Wireless Debugging to public networks.

Automatic discovery depends on the TV and Wi-Fi router allowing local DNS-SD/mDNS service discovery. Guest Wi-Fi, client isolation, mesh settings and some TV firmware can block discovery. Manual fallback is available for those cases. All pairing still requires the code shown by the TV and TV-side authorization.

## Build

Current source version: **0.7.3** (version code 21; **Build #128**, green GitHub Actions run). GitHub Actions uses a temporary CI signing key for this build, so the APK may not update an existing installation signed with another key. If Android requires uninstalling the previous app first, note that this clears app settings and saved ADB pairing information. Separately generated CI builds use different temporary signing keys and cannot update one another. Java 17 and Android SDK 35 are used. Each APK filename and artifact name includes the app version and GitHub Actions build number. The APK is generated at app/build/outputs/apk/release/app-release.apk.

## Design principle

TVPilot remains lightweight, local-first and non-root. It guides users through checks and explains suggested actions; the user approves and performs changes. Destructive actions must be clearly labelled and confirmed. Plume and other user-selected launchers are not modified.


## Optional project support

Support is entirely optional and is a voluntary contribution to the project. Scan the Google Pay QR below to support **Sandeep Chandiok**. There are no paid or locked features; TVPilot's features are not conditional on donating. You can also copy the UPI ID below if scanning is not convenient.

![Google Pay QR for optional project support](assets/project-support-qr.png)

**UPI ID:** `schandiok81@okicici`

Thank you for supporting TVPilot and its continued development.
