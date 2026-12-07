---
version: 1
slug: "a-pt-ricardo-pulsowatch-mainactivity-java-f3e42d02"
primary_target: "app/src/main/java/pt/ricardo/pulsowatch/MainActivity.java"
related_targets: ["app/src/main/java/pt/ricardo/pulsowatch/PulseUi.java"]
---

## Scope

Whole app (MainActivity and the shared PulseUi/SettingsUi components); Home is the lead surface. Mode: Operate.

## Job

The owner opens the app to see whether the watch is connected, its battery and the active profile, switch profile, and reach watch settings. Everything else is setup.

## Direction contract

THESIS: The phone UI is a monochrome instrument for the physical watch. The owner can check the link, the battery and the active profile at a glance.

VISUAL SYSTEM: Follow the Instrument system in DESIGN.md. Use a monochrome palette, Doto readouts where the script supports them, and hairlines to separate measurements. The technical watch drawing is the physical reference.

HOME: Put the link state alongside the name when space allows. The drawing leads to the model, battery, Bluetooth link and today's steps. Put the active profile name above its gesture count. The bottom navigation keeps all five labelled destinations available at large text sizes.

LANGUAGES: Use Android resources for English, European Portuguese, Spanish, French, German, Swedish and Japanese. Translated text can add lines and rows. Mirror navigation order and directional controls in right-to-left scripts and preserve the physical watch orientation.
