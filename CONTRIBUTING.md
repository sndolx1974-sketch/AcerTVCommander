# Contributing to SmartTVPilot

Thank you for helping improve SmartTVPilot. Contributions can be code, real-device testing, reproducible bug reports, device compatibility information, documentation, translations or thoughtful feature proposals.

## Before you start

1. Search existing issues and pull requests to avoid duplicate work.
2. For a substantial change, open an issue first to discuss the problem and proposed approach.
3. Keep pull requests focused. Explain the user problem, the implementation and how you tested it.
4. Do not claim a feature works on all Android TVs based on a single device test.

## Device reports

When relevant, include:

- TV manufacturer and exact model.
- Android TV / Google TV version and firmware/build number.
- Phone Android version and SmartTVPilot version/build.
- Connection method (Wireless Debugging pairing or legacy network ADB).
- Reproduction steps, expected result and actual result.
- Relevant logs with personal information removed.
- Whether the result was tested on physical hardware or an emulator.

Never publish pairing codes, passwords, account information, serial numbers, public IP addresses or private network details. Redact logs before attaching them.

## Safety requirements for code

SmartTVPilot can interact with TV settings and packages through ADB. Contributions must preserve these safeguards:

- Prefer read-only checks and explicit capability detection.
- Never classify an unknown or unverified package as safe to disable or remove.
- Never clear application data as a cache-cleaning operation.
- Explain the effect, risk and reversibility of any state-changing operation.
- Require explicit user confirmation for changes; high-risk commands require individual confirmation.
- Do not bundle destructive commands or continue automatically after an unexpected result.
- Check command results and show errors rather than reporting false success.
- Avoid hard-coded assumptions about manufacturers, package names, ports or firmware behaviour.
- Do not expose ADB services to the internet or weaken pairing/security protections.

A pull request that bypasses these requirements will not be accepted.

## Pull request checklist

- [ ] The change solves a clearly described problem.
- [ ] The change is scoped and documented.
- [ ] Build or relevant checks were run; results are stated honestly.
- [ ] Device-specific behaviour is identified and tested where possible.
- [ ] Failure and permission-denied paths are considered.
- [ ] No secrets, private logs or personal data are included.
- [ ] Safety confirmations and safeguards are preserved.

## Community conduct

Be patient, constructive and respectful. Welcome beginners, explain technical terms, critique ideas rather than people, and make room for different devices and accessibility needs. Harassment, discrimination, threats and deliberate disclosure of private information are not acceptable.

## Licensing

Please do not assume that a pull request or public repository access grants permission to relicense or redistribute the project. A repository licence and contribution terms will be clarified by the project owner before broader external code contributions are merged. Until then, issue reports, testing feedback and documentation suggestions are welcome.
