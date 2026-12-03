---
version: 1
slug: "a-pt-ricardo-pulsowatch-mainactivity-java-f3e42d02"
primary_target: "app/src/main/java/pt/ricardo/pulsowatch/MainActivity.java"
related_targets: ["app/src/main/java/pt/ricardo/pulsowatch/PulseUi.java"]
---

## Scope

Whole app (MainActivity and the shared PulseUi/SettingsUi components); Início is the lead surface. Mode: Operate.

## Job

The owner opens the app to see whether the watch is connected, its battery and the active profile, switch profile, and reach watch settings. Everything else is setup.

## Direction contract

THESIS: The Kronaby app sits beside the owner's Pixel apps as their equal: the watch companion canon (Pixel Watch app as the craft bar), played straight. It refuses the custom navy-and-brass costume that made it feel like a different OS.

OWN-WORLD: Material You. Every colour comes from the wallpaper through the system tonal palettes (accent1/2/3, neutral1/2): surface ground, tonal containers, primary for the one filled action, secondary-container pills. Google Sans for titles, Google Sans Text for UI. Extra-large corners (28 dp) on cards and sheets, full pills on buttons and chips, M3 switches, a navigation bar with a tonal indicator. The drawn watch is the device render.

STORY: The owner sees the watch as the hero, knows at a glance it is connected and charged, sees what each gesture of the active profile does, and changes profile or opens a watch setting in one tap.

FIRST VIEWPORT: Top app bar with «Kronaby». The drawn watch, large and centred on the plain surface, and under it two assist chips: connection (tappable, opens the connection sheet) and battery (with «Bateria por ler» while the watch has not reported it). The watch name is not repeated under the render; it lives in the connection sheet. Below, the active profile in a primary-container card with its gestures and «Editar botões». Navigation bar at the bottom.

FORM: Companion-app canon. seed: none (pinned) — "Podes inspirar-te nas aplicações do Google Pixel Watch, do Samsung Galaxy Wearable e do Nothing X"; the owner then chose "Pixel Watch", colours from the "Papel de parede", scope "A app toda".

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance
