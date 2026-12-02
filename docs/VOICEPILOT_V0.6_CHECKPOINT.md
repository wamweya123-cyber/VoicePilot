# VoicePilot v0.6 Development Checkpoint

Last updated: 2026-12-02

## Stable starting point
- Repository: `wamweya123-cyber/VoicePilot`
- Base branch: `main`
- Base commit: `ffd0cd3524410686a35f44987a9c9c973b5c82c0` (v0.5)
- Development branch: `voicepilot-v0.6-development`
- Target device: Samsung Galaxy A04, Android 14
- User develops from Android phone; no laptop currently.

## Approved v0.6 scope
1. Add natural voice commands for VLC playback: play, pause, next, previous, and stop.
2. Route media commands to Android media controls/media session where supported, and test with the user's installed VLC.
3. Improve command recognition without breaking existing open-app and system commands.
4. Correct dashboard version label and Gradle version to v0.6 (versionCode 6).
5. Investigate the listening beep separately; do not change beep behavior until a safe approach is proven.

## Non-negotiable preservation requirements
- Preserve SpeechRecognizer continuous listening/restart behavior.
- Preserve TextToSpeech spoken feedback, including "I didn't catch that."
- Do not mute system/notification/audio streams or suppress unrelated phone sounds.
- Do not add a spoken-feedback toggle or remove feedback.
- Keep changes isolated on this development branch until reviewed and built successfully.
- Do not merge the unreviewed `voicepilot-v0.6-voice-feedback-toggle` branch.

## Architecture direction approved by user
Use the Android user's selected/default Contacts, Phone, SMS and email apps wherever Android supports standard intents/roles/APIs. Do not hard-code one brand. This is a later roadmap item, not required for v0.6.

## Current source inspection
- Parser currently recognizes open/launch/start, close/stop, back/home, volume up/down, mute and screenshot.
- Dispatcher has no play/pause/next/previous/stop media command cases.
- Execution engine currently returns a placeholder for MEDIA_CONTROL.
- MainActivity dashboard still displays "v0.4 - Privacy First".
- Gradle currently reports versionCode 5 and versionName "0.5".
- Manifest includes RECORD_AUDIO, INTERNET, QUERY_ALL_PACKAGES and foreground microphone service permissions.
- Do not modify ContinuousVoiceListener.kt or VoicePilotService.kt unless absolutely necessary; they are preservation-critical.

## Next implementation steps
1. Inspect ParsedVoiceCommand and existing tests/workflow.
2. Implement narrowly scoped parser + dispatcher media command support.
3. Implement media session/key event control with safe fallback and truthful feedback; verify behavior with VLC on the target device.
4. Update Gradle version and dashboard label.
5. Run GitHub Actions build; inspect logs and artifact.
6. User installs and tests; only then consider merging to main.

## Beep investigation notes
SpeechRecognizer startup sounds may be produced by Android/Samsung speech recognition services rather than app code. No global mute changes. Test only isolated, reversible approaches after checking Android API/device behavior. If no safe supported way exists, leave beep unchanged and explain limitation.
