# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

A single user: the owner, using the app with their own Kronaby watch and Android phone. It is a personal tool, not a public release.

## Product Purpose

Turn the Kronaby watch's buttons and crown into commands on the phone. The app connects over Bluetooth LE, reads the gestures and runs the actions of the active profile. Success means the everyday shortcuts work reliably from the wrist without reaching for the phone.

## Positioning

An own implementation of the Kronaby protocol that replaces the official app's fixed functions with user-defined profiles, mapping every gesture the firmware reports to any action.

## Operating Context

- Day to day: everyday shortcuts are the main use (music, find phone, Do Not Disturb, camera, torch, notification vibration rules, HTTP, Home Assistant, MQTT, IFTTT, Tasker broadcasts).
- Padel: one profile among others, scoring a match through a scoreboard app on the same phone at `127.0.0.1:8080`.
- A foreground notification keeps the Bluetooth session alive while using other apps.
- Gesture testing mode (Controls → Button test) shows events and suspends actions.

## Capabilities and Constraints

- Native Android app (Java, Android 12+, Bluetooth LE), no internet account; profiles stored on the device.
- Main areas (bottom navigation): Home (watch state, active profile, profile switching, a summary of watch alarms and dials), Buttons (what each gesture does), Alerts (notification vibrations, alarms, quiet hours), Activity (steps), Settings (dials, calibration, integrations, maintenance).
- Gesture, alarm, vibration and dial availability depends on the watch model and firmware; the command map is discovered on connection.
- The watch does not allow reading back several settings; the official app may overwrite them.
- Distributed as a debug-signed APK.

## Brand Commitments

- The interface ships in English, European Portuguese, Spanish, French, German, Swedish and Japanese. New languages are added through Android resources.
- App name shown to the user: Kronaby.

## Evidence on Hand

- README.md documents the app’s features and flows.
- App icon: `app/src/main/res/drawable/pulse_icon.xml`.
- No screenshots, testimonials or store listing exist; do not invent them.

## Product Principles

1. The wrist comes first: the phone screen is for setup and checking state, not for constant use.
2. Be honest about what the watch can and cannot do on this model and firmware.
3. Everything stays on the phone; nothing requires an account.
4. Use plain, localized wording that says exactly what each action will do to the watch.
