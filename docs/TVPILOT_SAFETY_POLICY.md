# TVPilot Safety Policy

This policy applies to every guided action, utility and device profile.

## Green — one click

TVPilot may perform a Green action in one click only when it is verified for the connected device profile and the result can be checked.

- Read-only diagnostics are preferred.
- Cache cleaning means cache only. Never clear app data, storage, accounts or settings.
- Lite debloating is limited to packages explicitly approved for the exact device profile.
- An unknown package is never Green.
- If a device profile is missing or only a family match, do not apply model-specific debloat lists.

## Amber — explain, then confirm

Before changing anything, explain:
1. Exactly what will change.
2. Why the change might help.
3. Possible side effects.
4. Whether and how it can be reversed.

Ask for confirmation before the change. Verify the result afterward.

Heavy debloating is Amber at minimum. A package that affects launchers, setup, system services, connectivity, updates, input or recovery is Red regardless of whether another device list labels it removable.

## Red — questions and confirmation at every step

- Ask enough questions to identify the device, package and intended outcome.
- Explain the current step and its risks.
- Ask for individual confirmation before each risky operation.
- Never bundle multiple risky commands.
- Record the original state and recovery plan where possible.
- Check the result before proposing another step.
- Stop immediately if anything unexpected happens.
- If a reliable recovery path is unavailable, say so and recommend not proceeding.

## Cache cleaning and debloating

- Cache cleaning must never be implemented as Clear data.
- Lite debloat may be Green only for an exact profile's verified allowlist and a tested restoration method.
- Heavy debloat requires Amber explanation and confirmation.
- Unknown, protected, launcher, setup-wizard, system-critical or firmware-managed packages are Red.

## Acer R4G Android 14 profile

The Acer R4G profile is an exact fingerprint match to one community report, not a certification of all operations. The report documents firmware behaviour that re-enables packages during boot and a Home-screen failure after a launcher/debloat change. Therefore no package is currently approved for one-click lite debloating on this profile.

Source: https://github.com/Gathin23/cleanyourtv/issues/1106

## Three-part workflow

1. TVPilot identifies the problem, device profile, risk level and next safe action.
2. Bugjaeger or TVPilot's explicitly approved ADB connection performs only the confirmed command.
3. ChatGPT helps interpret results, investigate difficult cases and explain recovery.

TVPilot must never claim a command succeeded without checking the returned result.
