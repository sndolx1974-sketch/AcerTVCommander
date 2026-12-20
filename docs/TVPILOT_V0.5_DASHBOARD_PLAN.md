# TVPilot v0.5 — Dashboard redesign

## Product direction
A single, polished Home dashboard inspired by the information density and visual clarity of CleanYourTV, while retaining TVPilot's own visual identity and safety model.

## Home dashboard
1. Compact TV connection banner. Tap to expand and show saved IP address, active ADB connection port, and connection state. Do not repeat the banner on individual sections.
2. Remote Control card: navigation, volume, Home, Back, app shortcuts, and confirmed restart.
3. TV Health card: device information, RAM, storage, and Bluetooth checks.
4. Help & Command Centre: guided problems with an explanation, a one-tap Run Check action using the app's saved ADB pairing identity, and a Copy Command fallback. Display results inside TVPilot.
5. Quick Actions: only actions whose safety and device compatibility have been verified.

## Navigation
Keep the main navigation minimal: Home and Settings. Remote, Health, Help, and Quick Actions are sections on Home, not separate bottom tabs.

## Connection
- Use Android Wireless debugging for Wi-Fi ADB. USB debugging and Wireless debugging are separate Android settings; wireless ADB requires Wireless debugging.
- Save the ADB pairing key in private app storage. Never save the six-digit pairing code.
- Automatically discover the TV and its pairing/connect endpoints where Android's mDNS service discovery makes them available.
- Keep manual IP/port entry under Advanced connection settings as a fallback.
- Never claim Android debugging can be silently enabled by an ordinary app; guide the user to enable it and approve pairing on the TV.

## Help execution
- Help checks execute through TVPilot's existing authenticated TLS ADB path; no repeated manual port entry for each check.
- Every built-in Help command must be reviewed and classified. Read-only checks may run with one tap. Mutating commands must follow Green/Amber/Red policy and cannot be hidden in a generic command button.
- Always show readable output, plus Copy and Share actions where available.
- Unexpected output or connection failures stop the flow; no blind retries.

## Safety
- GREEN: read-only checks and exact-profile verified low-risk actions only.
- AMBER: explain change, reason, side effects, reversibility, then ask once before action.
- RED: clarify intent and risks; obtain separate confirmation for each step; verify after each step and stop on unexpected results.
- Cache cleaning must clear cache only, never app data.
- Preserve the user's Plume launcher and adopted USB storage. No automatic debloating or package removal.

## Release gates
- Build succeeds.
- APK package ID and version are inspected.
- Signing certificate is compared with the currently installed release certificate. Do not label an APK as an in-place update if the signing key differs.
- Verify the generated APK artifact exists before sharing it.
- Keep main untouched; use a feature branch and review before release.
