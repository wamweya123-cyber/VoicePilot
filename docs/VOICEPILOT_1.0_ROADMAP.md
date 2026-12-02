# VoicePilot 1.0 — Integrated Development Roadmap

## Development strategy

Build one integrated VoicePilot application on a dedicated development branch. Implement and verify the feature groups internally in checkpoints; do not require the user to install each intermediate version. Deliver one consolidated v1.0 APK for device testing when the planned capabilities are integrated and the build is verified.

## Repository safety and checkpoints

- Stable baseline: `main` at `ffd0cd3524410686a35f44987a9c9c973b5c82c0`.
- v0.6 media work: `voicepilot-v0.6-vlc-controls` at `55786648fa76090f9823d3a1dc7cc3aa7dae6b9d`.
- Integrated development branch: `voicepilot-v1.0-integration`, created from the v0.6 branch.
- Keep `main` unchanged until the complete app has been reviewed and tested.
- Make small, named commits after each working feature group and run the Android build after each checkpoint.
- Preserve a recoverable branch/commit before structural refactors.

## Feature milestones

### v0.6 — Media and command recognition
- Play, pause/resume, next, previous and stop media commands.
- Media volume controls.
- Improve command parsing without breaking existing app-launch commands.
- Verify VLC and other active media-session behavior on a physical device.

### v0.7 — Contacts and calling
- Discover contacts only after the user grants Contacts permission.
- Search by spoken name and handle duplicate/ambiguous matches.
- Use Android's dialer/call intents appropriately.
- Require explicit confirmation before placing a call.
- Do not silently call a contact.

### v0.8 — SMS and WhatsApp
- Compose SMS using supported Android intents and/or the default SMS role where appropriate.
- Read only message content made available through explicitly granted, user-controlled access such as notifications.
- Use supported WhatsApp sharing/deep-link/accessibility flows; do not claim unrestricted access to WhatsApp's private database.
- Require explicit confirmation before sending any message.
- Do not send automatically after speech recognition alone.

### v0.9 — Email assistant
- Support generic email compose intents for installed mail clients.
- Add provider-based search/read/reply/forward only through an explicitly authorized account integration.
- Keep credentials and tokens out of source code and logs.
- Require confirmation before sending or forwarding.

### v1.0 — Intelligent assistant
- Natural-language intent handling with clear fallbacks when uncertain.
- Multi-step task planning with confirmation at consequential steps.
- Accessibility-oriented workflows using Android-supported APIs and transparent permissions.
- Unified dashboard, settings, permission explanations and command help.
- Final integrated APK and device test checklist.

## Non-negotiable behavior to preserve

- Continuous listening and the existing spoken feedback flow.
- The "I didn't catch that" recovery behavior without creating a TTS/microphone feedback loop.
- Existing app discovery and launch behavior.
- Privacy-first permission handling and clear user control.
- Do not globally mute system or notification audio to suppress the speech-recognition beep. Investigate the beep separately and only change it if a safe, tested, narrowly scoped method exists.

## Device and platform target

Primary test device: Samsung Galaxy A04, Android 14. Maintain compatibility with the project's current Android/Kotlin toolchain unless a documented requirement justifies a change.

## Release gates

1. Build succeeds in GitHub Actions.
2. Existing continuous listening and TTS feedback are preserved.
3. Permissions are requested only when a feature needs them.
4. Calls, SMS, WhatsApp messages and emails require user confirmation before sending/placing.
5. Unsupported provider or Android restrictions are explained honestly in the UI.
6. Final APK is installed and exercised on the target Samsung device.
7. Only after review and user acceptance should the release branch be merged to main.

## Known repository audit item

The v0.6 source tree contains an unexpected deeply nested duplicate-looking resource path under `app/src/main/res/values/app/src/main/...`. Audit its contents and Git history before deleting or moving anything; do not assume it is safe to remove without checking whether any source or resource references it.
