# Security Policy

## Supported version

Security reports should identify the exact TVPilot version, Android version, device model and connection mode involved.

## Reporting a vulnerability

Please do not publish exploit details, pairing material, ADB keys, access tokens or other sensitive information in a public issue.

Until a dedicated private reporting channel is configured, contact the repository owner through their GitHub profile and request a private security-reporting route:
https://github.com/sndolx1974-sketch

Include:
- A concise description and impact.
- Affected app version and device/Android version.
- The connection mode used (Wireless debugging or legacy network ADB).
- Reproduction steps that do not expose real credentials or private device data.
- Any suggested mitigation.

Do not include six-digit pairing codes, private ADB keys, personal network addresses, signing keys or payment credentials in a report.

## Security expectations

- Wireless Debugging pairing codes are temporary and must never be stored.
- ADB keys must remain in private app storage and must not be committed.
- Legacy network ADB is unencrypted and must only be used on a trusted private network, if supported by the TV.
- Custom shell commands can change or damage a TV; users must review commands before execution.
- Read-only diagnostics should be preferred. Mutating operations require clear explanations, confirmation and result verification.
- Never expose Wireless Debugging or legacy ADB to the public internet.
