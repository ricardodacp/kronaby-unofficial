# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Owners of Kronaby hybrid watches on Android who want more from the buttons than the official app offers. The maintainer uses it daily with a Kronaby Nord (A1000-1610), the only model confirmed so far. Other models may differ: the app reads each watch's command map when it connects. The source is public under GPL-3.0 and signed APKs are published on GitHub Releases.

## Product Purpose

Turn the Kronaby watch's buttons and crown into commands on the phone. The app connects over Bluetooth LE, reads the gestures and runs the actions of the active profile. Success means the everyday shortcuts work reliably from the wrist without reaching for the phone.

## Positioning

An own implementation of the Kronaby protocol that replaces the official app's fixed functions with user-defined profiles, mapping every gesture the firmware reports to any action.

## Operating Context

- Day to day: everyday shortcuts are the main use (music, find phone, Do Not Disturb, camera, torch, notification vibration rules, HTTP, Home Assistant, MQTT, IFTTT, Tasker broadcasts).
- Padel (optional, off by default): behind Settings → Maintenance → Padel scorer, a Padel profile scores matches in Marcador Padel, a separate scorer app on the same phone. With the switch off, nothing padel-related is shown.
- A foreground notification keeps the Bluetooth session alive while using other apps.
- The watch drawing on Home lights up each button press, and tapping a button opens its gestures in Buttons.
- Gesture test mode (Buttons → Test gestures) shows each press and suspends actions until you leave the tab.

## Capabilities and Constraints

- Native Android app (Java, Android 12+, Bluetooth LE), no internet account; profiles stored on the device.
- Main areas (bottom navigation): Home (watch state, active profile, profile switching, a summary of watch alarms and dials), Buttons (what each gesture does), Alerts (notification vibrations, alarms, quiet hours), Activity (steps), Settings (dials, calibration, integrations, maintenance).
- Gesture, alarm, vibration and dial availability depends on the watch model and firmware; the command map is discovered on connection.
- The watch does not allow reading back several settings; the official app may overwrite them.
- Distributed as `kronaby-unofficial.apk` on GitHub Releases, signed with a release key that never leaves the maintainer's machine. Versions come from release-please; `versionCode` derives from the version.
- Not affiliated with Kronaby; the name is used only to say which watches the app works with.

## Brand Commitments

- The interface ships in English, European Portuguese, Spanish, French, German, Swedish and Japanese. New languages are added through Android resources.
- App name shown to the user: Kronaby Unofficial.

## Evidence on Hand

- README.md documents the app's features and flows; docs/protocol.md documents the watch protocol.
- App icon: `app/src/main/res/drawable/pulse_icon.xml`.
- No screenshots, testimonials or store listing exist; do not invent them.

## Product Principles

1. The wrist comes first: the phone screen is for setup and checking state, not for constant use.
2. Be honest about what the watch can and cannot do on this model and firmware.
3. Everything stays on the phone; nothing requires an account.
4. Use plain, localized wording that says exactly what each action will do to the watch.
