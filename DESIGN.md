---
name: Kronaby
description: Companion app for a Kronaby hybrid watch, built as a monochrome precision instrument in the industrial-minimal tradition of Nothing OS, with its own identity.
colors:
  bg: "#000000"
  surface: "#141414"
  surface-high: "#262626"
  ink: "#f2f2f2"
  dim: "#9c9c9c"
  faint: "#3a3a3a"
  hairline: "#262626"
  outline: "#5e5e5e"
  red: "#f03a41"
  on-red: "#ffffff"
  light-bg: "#f2f2f2"
  light-surface: "#ffffff"
  light-surface-high: "#e4e4e4"
  light-ink: "#0a0a0a"
  light-dim: "#5c5c5c"
  light-faint: "#cfcfcf"
  light-hairline: "#e2e2e2"
  light-outline: "#8a8a8a"
  light-red: "#d71921"
typography:
  dot-title:
    fontFamily: "Doto (wght 560, ROND 100)"
    fontSize: "38sp"
  dot-hero:
    fontFamily: "Doto (wght 560, ROND 100)"
    fontSize: "30–46sp"
  display:
    fontFamily: "Space Grotesk"
    fontSize: "26–28sp"
    fontWeight: 400
    letterSpacing: "-0.02em"
  title:
    fontFamily: "Space Grotesk"
    fontSize: "16sp"
    fontWeight: 400
  body:
    fontFamily: "Space Grotesk"
    fontSize: "14–15sp"
    fontWeight: 400
  detail:
    fontFamily: "Space Grotesk"
    fontSize: "13sp"
    fontWeight: 400
  button:
    fontFamily: "Space Grotesk"
    fontSize: "15sp"
    fontWeight: 560
  kicker:
    fontFamily: "IBM Plex Mono"
    fontSize: "11sp"
    fontWeight: 500
    letterSpacing: "0.16em"
    textTransform: "uppercase"
  value:
    fontFamily: "IBM Plex Mono"
    fontSize: "12–13sp"
    fontWeight: 400
  nav-label:
    fontFamily: "IBM Plex Mono"
    fontSize: "10sp"
    fontWeight: 500
    letterSpacing: "0.08em"
    textTransform: "uppercase"
rounded:
  cell: "1dp"
  input: "12dp"
  module: "16dp"
  sheet: "24dp"
  pill: "999dp"
spacing:
  hairline: "1dp"
  xs: "4dp"
  sm: "8dp"
  md: "12dp"
  gutter: "16dp"
  module-pad: "18dp"
  section: "28dp"
motion:
  fast: "140ms, cubic-bezier(0.4, 0, 0.2, 1)"
  standard: "280ms, enter cubic-bezier(0.2, 0, 0, 1)"
  press: "scale 0.97 in 140ms"
  led-blink: "500ms on / 500ms off, stepped"
components:
  button-primary:
    backgroundColor: "{colors.ink}"
    textColor: "{colors.bg}"
    typography: "{typography.button}"
    rounded: "{rounded.pill}"
    height: "48dp"
  button-outlined:
    backgroundColor: "transparent"
    borderColor: "{colors.outline}"
    textColor: "{colors.ink}"
    rounded: "{rounded.pill}"
    height: "48dp"
  button-tonal:
    backgroundColor: "{colors.surface-high}"
    textColor: "{colors.ink}"
    rounded: "{rounded.pill}"
  chip:
    backgroundColor: "transparent"
    borderColor: "{colors.outline}"
    textColor: "{colors.dim}"
    rounded: "{rounded.pill}"
    height: "40dp"
  chip-selected:
    backgroundColor: "{colors.ink}"
    textColor: "{colors.bg}"
  segmented:
    borderColor: "{colors.outline}"
    selected: "{colors.ink} pill, {colors.bg} mono capitals"
  switch:
    on: "{colors.ink} track, {colors.bg} 20dp knob"
    off: "transparent track, {colors.outline} 1dp border, {colors.dim} 20dp knob"
  module:
    backgroundColor: "{colors.surface}"
    rounded: "{rounded.module}"
    padding: "16dp 18dp"
  list-group:
    backgroundColor: "{colors.surface}"
    rounded: "{rounded.module}"
    divider: "1dp {colors.bg}"
  meter:
    lit: "{colors.ink}"
    unlit: "{colors.surface-high}"
    low: "{colors.red}"
  led:
    on: "filled {colors.ink}"
    off: "1.25dp {colors.dim} ring"
    blink: "stepped {colors.ink}/{colors.faint}"
    fault: "filled {colors.red}"
  nav-bar:
    backgroundColor: "{colors.bg}"
    borderTop: "1dp {colors.hairline}"
    selected: "{colors.ink} icon and label, 4dp ink dot beneath"
  sheet:
    backgroundColor: "{colors.surface}"
    rounded: "{rounded.sheet} top"
    border: "1dp {colors.hairline}"
  snackbar:
    backgroundColor: "{colors.ink}"
    textColor: "{colors.bg}"
    rounded: "{rounded.pill}"
---

# Design System: Kronaby

## Overview

**Creative North Star: "The Instrument"**

Kronaby is the companion of a precision-engineered watch, so it is built like one: a monochrome instrument panel where every element is a readout, a control or a structural line. The language is industrial minimalism with a retro-futuristic edge (dot-matrix numerals, mono readouts, segmented gauges, LED status dots), heavily inspired by Nothing OS and the Nothing X app. It borrows that discipline, not Nothing's brand: no NDot, NType or Lettera faces, no logos, no Glyph artwork. The community specification at github.com/Jero009/nothing-os-design (Classic style) is the reference for tokens and rules; this file records how they were adapted.

The watch is the centrepiece. Home opens on a technical drawing of it on a dot grid, with three gauges under it (coin cell, Bluetooth link, today's steps). Everything else is calm, flat and grouped: modules on a black ground, mono kickers above them, ink rows inside them. Colour is almost absent; red appears only when something needs you.

The system replaced a wallpaper-driven Material You scheme (and, before it, a navy-and-brass one). The code keeps those role names (NAVY, BRASS, FOG, SLATE…) as aliases so every screen follows the scheme; read them as roles, never as hues. The mapping lives at the top of `PulseUi`.

**Key characteristics:**
- Dark-first: true black (#000000) at night, off-white by day; the app follows the system's light or dark setting.
- Active states invert: primary buttons, selected chips and segments, the on switch, the chosen dial hour are ink fills with ground-coloured text. No accent colour marks "selected".
- One signal colour, red, with a budget of 0–2 elements per screen.
- Three typefaces with strict jobs: Space Grotesk to read, IBM Plex Mono to measure, Doto to announce.
- Structure from hairlines, whitespace and flat tone steps. No shadows, no gradients, no blur.

## Colors

`PulseUi.scheme()` is the normative source; `app/src/main/res/values/theme.xml` and `app/src/main/res/values-night/theme.xml` mirror it for system dialogs and widgets. The frontmatter lists the night scheme first and the light scheme with a `light-` prefix.

### Neutrals (the whole interface)
- **BG** (night #000000 / day #F2F2F2): the ground behind everything, the dial of the drawn watch, the stages that carry the dot grid, the nav bar. Aliases `FOG`, `PAPER`, `TINT`.
- **SURFACE** (#141414 / #FFFFFF): modules, list groups, sheets, the case and strap of the drawn watch. Aliases `WHITE`, `NAVY`.
- **SURFACE_HIGH** (#262626 / #E4E4E4): unlit meter cells, tonal buttons, tracks. Aliases `NAVY_SOFT`, `BRASS_PALE`, `LIME`, `PALE`.
- **INK** (#F2F2F2 / #0A0A0A): text, icons, hands, lit cells, every active fill. Aliases `ON_NAVY`, `PRIMARY`, `BRASS`, `ACCENT`, `GREEN`, `SIGNAL`.
- **ON_INK** (= BG): text and knobs on an ink fill. Alias `ON_PRIMARY`.
- **DIM** (#9C9C9C / #5C5C5C): secondary text, kickers, values, inactive nav. At least 6:1 on BG and SURFACE in both schemes. Aliases `SLATE`, `MUTED`, `ON_NAVY_MUTED`.
- **FAINT** (#3A3A3A / #CFCFCF): decoration and disabled marks only, never text. Aliases `STEEL`, `LINE`.
- **HAIRLINE** (#262626 / #E2E2E2): dividers, the nav bar's top edge, module and stage borders, vertical rules between gauges.
- **OUTLINE** (#5E5E5E / #8A8A8A): borders of outlined buttons, chips, segmented tracks, the off switch. At least 3:1 against the ground.

### Signal
- **RED** (#F03A41 at night, lifted from Nothing red so 11sp text keeps 4.5:1 on black and on SURFACE; #D71921 by day). Alias `ALERT`.
- Used for: errors and failed links, a coin cell the watch reports low or critical, destructive text actions («Eliminar perfil», «Apagar alerta»), "needs attention" modules (official app active, notification access missing), and the live flash of a pusher when the real watch sends a gesture. That is the whole list.
- Never used for: navigation, selection, primary buttons, progress, titles, decoration, "connected". A met step goal is ink with a check mark, not green.

### Named rules
**The Inversion Rule.** Active means inverted, not coloured. If something is selected, on or primary, it is an ink fill with BG text.

**The Red Budget Rule.** At most two red elements per screen, and each must mean "look here". Red never carries meaning alone: it comes with a word («Attention», «low»), an LED shape or a position.

## Typography

All faces are SIL OFL 1.1, shipped in `app/src/main/assets/fonts/` with their licences, and loaded once in `PulseUi.fonts()` through `Typeface.Builder` (variable axes set there). If a file fails to load, the system sans or mono takes its place. Readouts in non-Latin scripts use the system typeface.

- **Space Grotesk** (`SANS` 400, `SANS_MEDIUM` 560): everything you read or act on: row titles (16sp), body (14–15sp), details (13sp), buttons (15sp medium), sheet titles (`display`, 26sp, −0.02em) and sub-page titles (28sp).
- **IBM Plex Mono** (`MONO`, `MONO_MEDIUM`): what is measured or technical: kickers, trailing values, gesture names, the steps goal, segmented labels, nav labels, the bezel figures and dial numerals of drawn controls, the version line.
- **Doto** (`DOT`, wght 560, ROND 100: round, separate dots): only for things that deserve a readout: top-level page titles («Buttons», «Alerts», «Activity», «Settings», 38sp), the active profile name (34sp), the watch name on Home (30sp), today's steps (46sp), period totals (32sp), the chosen alert hour (30sp), and the hour numerals on the drawn dial.

### Named rules
**The Kicker Rule.** Section headings are mono capitals, 11sp, medium, +0.16em tracking, in DIM, 28dp above their group and 10dp above it. Screen readers get the words in normal case (`setAllCaps`, plus a content description).

**The Dot Budget Rule.** Doto never sets body text, never goes below 24sp (`numeral()` falls back to mono there), and units stay out of it: «4 213» in dots, «passos» small in mono beside it.

## Layout

A single scrolling column, 16dp side gutters and 28dp bottom padding. The navigation bar is pinned below with a hairline above it. Labels can wrap and destinations move to additional rows based on the measured text. Apply insets to the root and mirror directional controls for right-to-left scripts. Keep the physical watch and its controls in their real orientation.

**Home** opens with the hero: an app name in wide-tracked mono with a link pill that can move onto its own row, the drawn watch at 272dp on a dot-grid stage, the watch's name in dot matrix, then a module of three gauges separated by hairlines. The gauges flow onto additional rows when their values need room. **Battery** (10-cell meter, red at ≤15 %), **Link** (4 rising bars: full when connected, half while connecting, empty when off) and **Steps today** (10-cell meter toward the daily goal). A link failure shows one red line under it; the inverted «Connect watch» button appears only while disconnected. Then the «Active profile» and «On the watch» sections.

**Other tabs** open with a dot-matrix title 28dp from the top and an optional 15sp DIM intro. **Settings sub-pages** replace the nav bar with a back row: a 48dp hairline circle and the parent page as a kicker.

Rhythm: 8dp between sibling buttons, 10–12dp between stacked actions, 28dp before each section. Rows use 18dp horizontal padding and 56dp minimum height (64dp with a detail, 60dp for switches, 68–70dp for profile and category rows). Every control keeps a 48dp touch target; visible pills shorter than that are inset inside it.

## Elevation & Depth

Flat. Depth is one tone step (BG → SURFACE → SURFACE_HIGH) or a hairline, never a shadow, gradient or blur. Sheets are solid SURFACE with a hairline edge over a 70 % (night) or 45 % (day) dim; the snackbar is an ink pill with no elevation. The full-screen editor's top bar gains a hairline floor when content scrolls under it.

**The dot grid** is the one texture: 0.9dp ink dots every 12dp at 11–12 % opacity, only behind instruments (the hero watch, the Buttons stage, the alert dial stage).

## Shapes

Modules and list groups 16dp; sheets 24dp top corners; inputs 12dp; buttons, chips, segmented tracks, the snackbar and the link pill are full pills; meter cells are 1dp-rounded rectangles. Circles for LEDs, icon rings, dial controls and callout bubbles. Strokes are 1dp (1.2–1.5dp on the drawn watch).

Icons are drawn in code (`SettingsUi.Icon` / `SettingsUi.glyph`) on a 24-unit grid: outline only, 1.5 stroke, round caps and joins, monochrome. Category icons sit in a 1dp OUTLINE ring; the current choice in a picker inverts to an ink disc. Never emoji or font glyphs as icons. The launcher icon is the same line drawing of the watch, white on black, with the crown as its one red mark.

## Components

### Buttons (`PulseUi.button`, `primary`, `secondary`, `danger`)
- **Primary:** INK fill, BG text, 15sp medium, 48dp pill. One per screen or sheet.
- **Outlined:** transparent, 1dp OUTLINE, INK text. Any button given SURFACE as its colour renders outlined.
- **Tonal:** SURFACE_HIGH fill, INK text, for inline row actions.
- **Text:** transparent, no border; RED text for destructive actions that then confirm in a dialog.
- **Danger:** RED fill, white text. Reserved for a destructive confirmation shown in-app; not used yet. White on the night red is 3.9:1, so give it a label of 18sp medium or larger if it is ever used.
- **Press:** scale to 0.97 in 140ms and a faint ripple; a context-click haptic on activation.

### Selection
- **Chips:** 40dp pills. Unselected: hairline OUTLINE, DIM text. Selected: INK fill, BG medium text. Tick haptic on change.
- **Segmented:** one OUTLINE pill track (44dp inside a 48dp target, 4dp inner padding); segments are mono capitals at 12sp; the chosen one is an inverted INK pill. Used for Top / Crown / Bottom and Day / Week / Month.
- **Switch:** 52 × 32dp. On: INK track, BG knob. Off: transparent track with a 1dp OUTLINE border, DIM knob. The knob keeps one 20dp size, like a slider. Tick haptic on change.
- **Radio rows** in pickers: INK when checked, OUTLINE otherwise.

### Modules and lists
- **Module** (`card`): SURFACE, 16dp, 16 × 18dp padding. A "needs attention" module starts with a red LED and a red «Attention» kicker; the rest of it stays ink and DIM.
- **Group** (`group`): rows on one SURFACE module, split by 1dp lines of BG. Row: 16sp title, optional 13sp DIM detail 3dp below, optional mono DIM value on the right (max 150dp).
- **Category row** (`SettingsUi.category`): an outline icon in a 42dp hairline ring, a medium title and a detail.

### Instruments
- **LED** (`PulseUi.led`): ON filled ink, OFF a DIM ring, BLINK stepped ink/faint every 500ms (never a smooth pulse), FAULT filled red. Used in the link pill and in attention kickers.
- **Meter** (`PulseUi.Meter`): equal cells (coin cell, steps, a day's progress) or rising bars (link). Lit INK, unlit SURFACE_HIGH, all lit cells red at or below the low threshold. An unknown level leaves every cell unlit; the reading says «Por ler» or «—».
- **Gesture marks** (`WatchView.drawMark`): dots for taps, a bar for a hold. The press-pattern language of the whole app.
- **Steps dial** (Activity): 40 radial ticks that light in ink toward the goal, longer at each quarter, with the percentage in mono at the centre.
- **Segmented columns** (Activity history): each day a stack of 3dp cells; days at the goal in full ink, others at 45 %, missing days as a single faint dot; the goal is a dotted DIM line.

### The drawn watch (`WatchView`, signature)
A technical drawing, not a render: SURFACE case with a 1.5dp INK outline, hairline lugs, and a strap whose edges trail off into dots, with strap holes as small rings. The dial follows the connected model (`WatchModels.dial`, from the product reference and kronaby.com photos), still drawn in ink on a BG dial: Nord, a dot-matrix numeral at every hour with a dot beside each; Sekel 38 mm and Carat, thin hairline batons only; Sekel 43 mm, solid batons and a 0–100 sub-dial at six; Sekel 41 mm, bold open batons with square lume plots and a sub-dial at six; Apex, numerals and dots with a sub-dial at six, or a weekday sub-dial at nine and a 0–100 one at three on the A1000-3112; Diver, the same pair of sub-dials inside a rotating diver's bezel (a triangle at twelve, minute ticks to fifteen, figures every ten) with bold lume batons. Numerals and batons a sub-dial covers are left out, as on the watch. An unknown watch gets 60 dot indices and numerals at 3, 6, 9 and 12. The bezel carries the model's flange scale: 0–100 over 300° as dots between mono figures, or minutes in fives on models with a sub-dial. The 0–100 scale, on the flange or the sub-dial, is the cell gauge: with the cell state the watch reports, its dots light in INK all the way round when normal and only up to 20 or 10 in red when low or critical. Sub-dials have their own small ink hand. The dial editor shows the same drawing on a dot-grid stage; there the dials, not the controls, are tappable and open the picker of what each shows. Rows and calibration steps name small dials by position («Small dial at 6 o'clock») when the model is known. A solid ink hour baton and an open outlined minute hand. Pushers and crown are outlined; the selected one fills with ink; when the real watch sends a gesture it flashes red with a three-step ring. On Buttons, hairline callouts fork from the selected control to outlined bubbles holding each action's icon, with the gesture's press pattern cut into each branch; a free control shows one dotted «LIVRE» bubble.

### Dial control (`DialPicker`)
The same drawing language as a picker: hairline case, BG dial, mono numerals, the chosen hour an inverted ink disc, hours used by other alerts a dotted ring, an ink baton hand. Tap or drag; tick haptic per hour.

### Navigation
Five tabs on BG with a hairline above: a 24-unit outline icon over a 10sp mono capital label. Selected: INK icon and label plus a 4dp INK dot beneath. Others: DIM. Tick haptic on change. No top app bar.

### Sheets and full-screen editors
Bottom sheets rise from the edge, run behind the gesture bar, have a 28 × 3dp OUTLINE handle, 20dp side padding, a 26sp sans title with an optional DIM line, and are capped at 90 % of the screen height; drag down to close. The full-screen editor has a close icon, a 22sp title and the primary action in its top bar, and an optional bottom bar on BG with a hairline above.

### Snackbar
An INK pill with BG text, 48dp, 12dp from the screen sides above the nav or gesture bar. Enters in 280ms (fade and 6dp rise, emphasised decelerate), leaves in 140ms after 3.5s.

## Motion and feedback

Mechanical, never springy: 140ms for presses and ticks, 280ms for entrances, standard curves only, transform and opacity only. Stepped animation for anything that signals (LED blink, the gesture flash ring). Haptics follow one vocabulary: CLOCK_TICK on any selection change (tab, chip, segment, switch, dial hour), CONTEXT_CLICK on a button. The app makes no interface sounds.

## Do's and Don'ts

### Do
- **Do** read every colour from `PulseUi` roles; never write a hex in a screen.
- **Do** invert for active states and keep one primary button per screen or sheet.
- **Do** put grouped settings in a 16dp SURFACE group under a mono kicker.
- **Do** use mono for anything measured, and Doto only for the readouts listed above.
- **Do** keep a 48dp target on every control and AA contrast on every text role.
- **Do** draw new icons in the `SettingsUi.Icon` stroke style.
- **Do** say plainly what the watch can and cannot report in each supported language. Resolve copy and formats from the active app locale.

### Don't
- **Don't** add colour to show selection, progress or success, and don't spend red outside the list in Colors.
- **Don't** add shadows, gradients, blur or glow.
- **Don't** set Doto below 24sp, in body text, or around units.
- **Don't** add rounded tinted containers to decorate; a module must hold something.
- **Don't** ship Nothing's own fonts, logos or Glyph artwork, or imitate their logotype.
- **Don't** use emoji or font glyphs as icons.
