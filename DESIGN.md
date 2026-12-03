---
name: Kronaby
description: Companion app for a Kronaby hybrid watch, built as a Pixel-native Material You app whose every colour comes from the wallpaper.
colors:
  surface: "#fdfcff"
  surface-container: "#edeef5"
  primary: "#426089"
  on-primary: "#ffffff"
  primary-container: "#d4e3ff"
  on-primary-container: "#001c3a"
  on-primary-container-muted: "#405875"
  secondary-container: "#d8e3f8"
  on-surface: "#1a1c1f"
  on-surface-variant: "#43474f"
  outline: "#898d96"
  signal: "#206e4a"
  alert: "#b3261e"
typography:
  display:
    fontFamily: "Google Sans, Roboto, sans-serif"
    fontSize: "34sp"
    fontWeight: 400
    lineHeight: 1
  headline:
    fontFamily: "Google Sans, Roboto, sans-serif"
    fontSize: "28sp"
    fontWeight: 400
    lineHeight: 1
  app-bar:
    fontFamily: "Google Sans, Roboto, sans-serif"
    fontSize: "22sp"
    fontWeight: 400
  numeral:
    fontFamily: "Google Sans, Roboto, sans-serif"
    fontSize: "43sp"
    fontWeight: 400
  title:
    fontFamily: "Google Sans Text, Roboto, sans-serif"
    fontSize: "16sp"
    fontWeight: 400
  body:
    fontFamily: "Google Sans Text, Roboto, sans-serif"
    fontSize: "15sp"
    fontWeight: 400
  detail:
    fontFamily: "Google Sans Text, Roboto, sans-serif"
    fontSize: "13sp"
    fontWeight: 400
  label:
    fontFamily: "Google Sans Text, Roboto, sans-serif"
    fontSize: "14sp"
    fontWeight: 500
  button:
    fontFamily: "Google Sans Text, Roboto, sans-serif"
    fontSize: "15sp"
    fontWeight: 500
  nav-label:
    fontFamily: "Google Sans Text, Roboto, sans-serif"
    fontSize: "12sp"
    fontWeight: 400
rounded:
  snackbar: "12dp"
  chip-assist: "16dp"
  chip: "20dp"
  pill: "24dp"
  xl: "28dp"
spacing:
  hairline: "2dp"
  xs: "8dp"
  sm: "12dp"
  gutter: "16dp"
  row: "20dp"
  section: "26dp"
components:
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    typography: "{typography.button}"
    rounded: "{rounded.pill}"
    padding: "10dp 16dp"
    height: "48dp"
  button-outlined:
    backgroundColor: "transparent"
    textColor: "{colors.primary}"
    typography: "{typography.button}"
    rounded: "{rounded.pill}"
    padding: "10dp 16dp"
    height: "48dp"
  button-tonal:
    backgroundColor: "{colors.secondary-container}"
    textColor: "{colors.on-surface}"
    typography: "{typography.button}"
    rounded: "{rounded.pill}"
    padding: "10dp 16dp"
    height: "48dp"
  chip:
    backgroundColor: "transparent"
    textColor: "{colors.on-surface-variant}"
    rounded: "{rounded.chip}"
    padding: "8dp 16dp"
    height: "40dp"
  chip-selected:
    backgroundColor: "{colors.secondary-container}"
    textColor: "{colors.on-surface}"
    rounded: "{rounded.chip}"
    padding: "8dp 16dp"
    height: "40dp"
  card-profile:
    backgroundColor: "{colors.primary-container}"
    textColor: "{colors.on-primary-container}"
    rounded: "{rounded.xl}"
    padding: "18dp 20dp"
  card:
    backgroundColor: "{colors.surface-container}"
    textColor: "{colors.on-surface}"
    rounded: "{rounded.xl}"
    padding: "16dp 18dp"
  list-group:
    backgroundColor: "{colors.surface-container}"
    textColor: "{colors.on-surface}"
    rounded: "{rounded.pill}"
  list-item:
    textColor: "{colors.on-surface}"
    typography: "{typography.title}"
    padding: "12dp 20dp"
    height: "56dp"
  nav-bar:
    backgroundColor: "{colors.surface-container}"
    textColor: "{colors.on-surface-variant}"
    typography: "{typography.nav-label}"
  nav-indicator:
    backgroundColor: "{colors.secondary-container}"
    rounded: "{rounded.chip}"
    width: "56dp"
    height: "32dp"
  snackbar:
    backgroundColor: "{colors.on-surface}"
    textColor: "{colors.surface}"
    rounded: "{rounded.snackbar}"
    padding: "12dp 16dp"
    height: "48dp"
---

# Design System: Kronaby

## Overview

**Creative North Star: "The Pixel Companion"**

Kronaby sits on the owner's Pixel as an equal of the system's own apps, with the Pixel Watch app as its craft bar. It wears no costume of its own: the ground, every container, the one filled action and every pill take their colour from the wallpaper through Android's system tonal palettes, so the app changes colour when the wallpaper does. The only object with a fixed identity is the watch itself, drawn as a realistic device render (steel case, leather strap, white dial, orange seconds hand), the way a companion app shows the device it pairs with.

Density is calm and phone-native: a plain surface, large rounded tonal containers, settings-style grouped lists, and big thin Google Sans titles. Depth comes from tonal steps, not shadows. Everything a screen shows is in European Portuguese (pt-PT).

The system replaced an earlier navy-and-brass world. The code keeps those names (NAVY, BRASS, FOG, INK…) as aliases for Material roles; read them as roles, never as hues.

**Key Characteristics:**
- Every UI colour is a role resolved at runtime from `system_accent1`, `system_accent2`, `system_neutral1` and `system_neutral2`; light and night schemes pick different tones of the same palettes.
- One filled primary button per screen; everything else is outlined, tonal or a list row.
- Extra-large 28dp corners on cards and sheets, full pills on buttons and chips, 24dp on list groups.
- Flat, tonal layering: surface, then surface container, then surface container high.
- The drawn watch is the hero and the only fixed-colour artwork.

## Colors

A wallpaper-derived Material You scheme: one tonal accent family, a tinted neutral family, and two fixed semantic colours. The hex values in the frontmatter are the light scheme sampled on the reference Pixel 9 Pro with a blue wallpaper; they are an example, never a value to hard-code. `PulseUi.scheme()` is the normative source and `values/theme.xml` / `values-night/theme.xml` mirror it for system widgets and dialogs.

### Primary
- **Wallpaper Primary** (`primary`; light accent1_600, night accent1_200; sampled night #b2c8ec): the one filled button, switch tracks when on, section headings, outlined-button text, radio ticks, gesture marks, progress arcs. Code aliases: `PRIMARY`, `BRASS`, `ACCENT`, `GREEN`.
- **On Primary** (light accent1_0, night accent1_800; sampled night #1a314e): text on the filled button and the on-switch thumb.
- **Primary Container** (`primary-container`; light accent1_100, night accent1_700; sampled night #324866): the active-profile card on Início, the watch card on Ajustes and the steps card on Atividade. Alias `NAVY`. Text on it is `on-primary-container` (accent1_900 / accent1_100, alias `ON_NAVY`) and its muted variant, a 30% blend toward the container (alias `ON_NAVY_MUTED`). `NAVY_SOFT` (accent1_200 / accent1_600) is the unfilled track of rings and bars drawn on it.

### Secondary
- **Secondary Container** (`secondary-container`; light accent2_100, night accent2_700; sampled night #3d4758): selected chips and segments, the navigation indicator pill, the connection chip, category icon tiles, tonal «Ativar» buttons. Aliases `BRASS_PALE`, `LIME`, `PALE`.

### Neutral
- **Surface** (`surface`; light neutral1_10, night neutral1_900; sampled night #1a1c1f): the window ground behind everything, and the thin divider between rows in a group. Aliases `FOG`, `PAPER`, `TINT`.
- **Surface Container** (`surface-container`; a 55% blend of neutral1_10→neutral2_100, night neutral1_900→neutral2_800; sampled night #24282d): list groups, plain cards, the navigation bar. Aliases `SURFACE`, `WHITE`.
- **Surface Container Low**: the bottom sheet, a 50% blend of surface and surface container, one step above the page and one below the groups it holds.
- **Surface Container High** (neutral2_100 / neutral2_800; no sample on the reference captures): the off-switch track and tonal icon buttons on cards.
- **On Surface** (`on-surface`; neutral1_900 / neutral1_100; sampled night #e2e2e7): titles and primary text. Alias `INK`.
- **On Surface Variant** (`on-surface-variant`; neutral2_700 / neutral2_200): details, trailing values, unselected chip and nav labels. Aliases `SLATE`, `MUTED`.
- **Outline Variant** (neutral2_200 / neutral2_700): hairlines and unlit watch-label leaders. Aliases `STEEL`, `LINE`.
- **Outline** (`outline`; a 45% blend from outline variant toward on-surface-variant; sampled night #7d8089): borders of outlined buttons, unselected chips, segmented bars, the battery chip and the off switch.

### Fixed semantic
- **Signal** (`signal`; light #206e4a, night #82d4a8): the connected dot and a met step goal. Fixed so "connected" never shifts hue with the wallpaper.
- **Alert** (`alert`; light #b3261e, night #f2b8b5): errors and destructive notes.

### Named Rules
**The Wallpaper Rule.** No UI colour is a literal. Every role is read from the system tonal palettes in `PulseUi.scheme()`; only Signal, Alert, the ripple alpha and the watch render are fixed.

**The One Filled Action Rule.** A screen or sheet carries at most one Primary-filled button. Secondary actions are outlined; choices are tonal chips or segments.

## Typography

**Display Font:** Google Sans (falls back to Roboto off Pixel)
**Body Font:** Google Sans Text (falls back to Roboto)

**Character:** The same voice as the system's own apps: large, regular-weight Google Sans titles that read thin at size, over compact Google Sans Text for everything you act on. Sizes are in sp and scale with the system font size; the build is verified at 1.0 and 1.3.

### Hierarchy
- **Display** (400, 34sp, line-height 1): page titles («Alertas», «Ajustes», «Atividade»); 32sp for the active profile name on its card.
- **Headline** (400, 28sp): sheet titles, such as the watch name in the connection sheet.
- **App bar** (400, 22sp, 64dp bar): «Kronaby» at the top of Início only.
- **Numeral** (Google Sans 400, 43sp on the steps card; 29–30sp in period cards): counts and figures.
- **Title** (400, 16sp; 17sp for profile rows): list-row titles. Category rows on Ajustes use 16sp medium.
- **Body** (400, 15sp): page intros and gesture labels on the profile card.
- **Detail** (400, 13sp): second lines in rows and cards, footnotes.
- **Label** (500, 14sp): section headings in Primary, selected chips and segments, chip labels.
- **Button** (500, 15sp): all button text.
- **Nav label** (12sp; 500 when selected).

### Named Rules
**The Settings Voice Rule.** Section headings are short Primary-coloured 14sp medium labels set 26dp above and 8dp above their group, exactly like the system settings, never uppercase and never tracked.

## Layout

A single scrolling column on the surface, 16dp side gutters, 28dp bottom padding, with the navigation bar pinned below it and edge-to-edge insets applied to the root. Início opens with the hero: the 64dp app bar, the watch render at 250dp tall and centred, then a centred row of two chips 14dp below it. Other tabs open with a display title 22dp from the top and an optional 15sp intro.

Rhythm: 8dp between sibling buttons and chips, 10–12dp between stacked actions, 20dp before the first card on Início, 26dp before each section heading and 8dp after it. Rows use 20dp horizontal padding and a 56dp minimum (64dp with a detail line, 60dp for switch rows, 68–70dp for profile and category rows). Every tappable control keeps a 48dp touch target, with visual pills inset inside it where they are shorter.

Detail pages under Ajustes replace the navigation bar with a back row: a 48dp round outlined back button and the parent page name in Primary.

## Elevation & Depth

The interface is flat and tonal. Depth is a step in the surface ladder (surface → surface container low → surface container → surface container high), never a drop shadow. Two exceptions earn elevation by behaviour: the snackbar (6dp elevation, rising over content) and the bottom sheet, which dims what is behind it (40% scrim). The watch render carries its own photographic shading and shadows because it depicts an object, not a surface.

### Named Rules
**The Tonal Step Rule.** To lift something, move it one tone up the surface ladder. Shadows belong to the watch render and the snackbar only.

## Shapes

Generous, soft geometry in Material 3 proportions: 28dp on cards and the top corners of sheets, 24dp on list groups and every 48dp button (a full pill), 20dp on 40dp chips (a full pill), 16dp on the 36dp hero chips and the 32dp switch track, 12dp on the snackbar, and circles for 42dp icon tiles. Rows inside a group are separated by a 2dp gap of the surface colour and clipped to the group's corners, not by drawn lines. Strokes are 1dp Outline; the off switch uses 2dp.

Icons are drawn in code (`SettingsUi.Icon`) on a 24-unit grid with round caps and joins, outline-only, at about 23dp inside their tile. The check mark in segments uses the same stroke family.

## Components

### Buttons
Pill-shaped and quiet, the system's own buttons.
- **Shape:** full pill (24dp radius), 48dp minimum height, 16dp horizontal padding.
- **Primary (filled):** Primary fill, On Primary text, 15sp medium. One per screen or sheet: «Editar botões», «Ligar relógio», a sheet's confirm action.
- **Outlined:** transparent with a 1dp Outline border and Primary text: «Opções», «Desligar», «Cancelar», «Novo perfil». Any button given the surface-container colour renders outlined.
- **Tonal:** Secondary Container fill with On Surface text, for an inline row action such as «Ativar».
- **Press:** a ripple (black at 12% on light, white at 16% on night); no hover or lift.
- **Paired actions:** two equal-weight buttons 8dp apart, outlined first, filled last.

### Chips
- **Filter chip:** 40dp pill, 16dp padding. Unselected: transparent, 1dp Outline border, On Surface Variant text. Selected: Secondary Container fill, no border, On Surface medium text. `chipGrid` lays them in two equal columns 8dp apart.
- **Assist chips (hero):** 36dp visual inside a 48dp target. Connection chip: Secondary Container fill, a Signal dot before «Ligado», tappable to open the connection sheet. Battery chip: outlined, not tappable, reading «Bateria por ler» until the watch reports a level; a polite live region.

### Segmented buttons
One connected outlined bar (24dp outer corners, 1dp Outline, 40dp visual in a 48dp target). The chosen segment is filled Secondary Container with an On Surface check mark and medium label; the others are transparent with On Surface Variant text. Used for «Por hora / Por app» and «Dia / Semana / Mês».

### Cards / Containers
- **Profile card:** Primary Container, 28dp corners, 18dp × 20dp padding; the profile name at 32sp display, a muted «Perfil ativo · N gestos com ação» line, up to five gesture rows with a drawn press mark in Primary, and a filled + outlined action pair.
- **Plain card:** Surface Container, 28dp, 16dp × 18dp padding, for stat panels.
- **Shadow strategy:** none; see Elevation & Depth.

### Lists (groups, items, toggles)
Settings-style: rows share one Surface Container group with 24dp corners, split by 2dp surface gaps. A row is a 16sp title, optional 13sp detail 2dp below, and an optional trailing value in On Surface Variant (max 150dp). Category rows on Ajustes add a 42dp Secondary Container circle with a stroke icon. Toggle rows end in the Material 3 switch: 52 × 32dp track, Primary fill with a 24dp On Primary thumb when on, Surface Container High with a 2dp Outline border and a 16dp Outline thumb when off. Choice sheets use radio rows with Primary ticks.

### Bottom sheets
Rise from the bottom edge, edge to edge behind the gesture bar. Surface Container Low fill, 28dp top corners, a 32 × 4dp handle, 20dp side padding, a 28sp headline with an optional 14sp On Surface Variant line, then content, capped at 90% of the screen height. The connection sheet holds the watch name and state, then the primary or outlined connect action and «Escolher outro relógio».

### Navigation
A Material navigation bar on Surface Container across five tabs (Início, Botões, Alertas, Atividade, Ajustes). Each item is a stroke icon over a 12sp label; the selected item sits in a 56 × 32dp Secondary Container pill with On Surface icon and medium label; others are On Surface Variant. No top app bar beyond Início's «Kronaby» title.

### Snackbar
Short confirmations («Perfil ativo: …») in a 12dp-radius bar of On Surface with Surface text, 48dp tall, 12dp from the screen sides and 10dp above the navigation bar. Enters in 180ms (fade and 12dp rise, decelerate), leaves in 150ms after 3.5s, and survives a redraw.

### Watch render (signature)
The hero device render in `WatchView`: brushed-steel case with a 0–100 bezel scale, white dial with Roboto numerals, tan leather strap, orange seconds hand, three tappable pushers. Its colours are fixed because it depicts the physical watch. Battery shows as an arc over the bezel scale in Primary; lit controls flash in Primary; labels for pushers (on the Botões stage) use On Surface / On Surface Variant leaders. It sits on the surface on Início and on a surface container on Botões.

## Do's and Don'ts

### Do:
- **Do** read every colour from `PulseUi` roles, which `scheme()` resolves from the system tonal palettes for the current light or night mode.
- **Do** keep one Primary-filled button per screen or sheet; make the rest outlined, tonal or rows.
- **Do** put grouped settings in a 24dp Surface Container group with 2dp surface gaps and a Primary 14sp section heading above it.
- **Do** use 28dp corners for cards and sheets and full pills for buttons and chips.
- **Do** keep a 48dp touch target on every control, insetting the visible pill when it is smaller.
- **Do** draw new icons in the `SettingsUi.Icon` stroke style: 24-unit grid, round caps and joins, outline only.
- **Do** write all copy in European Portuguese and say plainly what the watch can and cannot report («Bateria por ler»).

### Don't:
- **Don't** hard-code a UI hex or reintroduce the old navy-and-brass palette; the legacy names are role aliases only.
- **Don't** add drop shadows to cards, groups or buttons; lift by one tonal step instead.
- **Don't** use emoji or font glyphs as icons.
