# User guide

This guide explains each feature of Kronaby Unofficial and where to find it. The app has five tabs:

| Tab | What it holds |
| --- | --- |
| **Home** | The watch (cell, link, today's steps), the active profile, the list of profiles and the watch's alarms and dials |
| **Buttons** | What each gesture of the active profile does, button by button |
| **Alerts** | Notification and call alerts, quiet hours, watch and phone features (alarms, Get moving, find watch) and reminders |
| **Activity** | Steps against the goal, the week's history and the export to Health Connect |
| **Settings** | Connection, dials and hands, vibration, automation, maintenance, language, data and backup |

Which gestures, alarms, vibrations and dials are available depends on the model and firmware: the app reads the watch's command map while connecting. Each session uses one watch.

## Profiles and gestures

On **Home**, the active profile shows what its gestures do. **Options** on a profile lets you activate, rename, duplicate or delete it, and **New profile** creates an empty profile or a copy of the active one. In **Buttons**, tap the top button, the bottom button or the crown on the drawing to give an action to each gesture the firmware reports (single, multiple, long and very long presses). The **Everyday** profile comes with shortcuts for music and for finding the phone.

**Buttons → Test gestures** shows the last gesture the watch sent and, under it, the last thing the app did (an action's result or a watch event such as the Get moving reminder). With **Test mode** on, presses only show there and no action runs, so you can learn a new layout safely. Test mode needs a connected watch and turns off when you leave the Buttons tab or close the app.

Each action has a **Try it** button that runs it once without saving it.

## Actions

- **HTTP request** sends a `GET` when you only enter the URL. For another method, put `METHOD URL` on the first line, optionally `Authorization: ...` on the second and JSON on the following lines. Plain HTTP is only for local IPs; use HTTPS for anything else.
- **Home Assistant** takes the full `https://…/api/services/domain/service` address, the token and the JSON body on separate lines.
- **MQTT** takes `mqtts://server:port/topic` on the first line and the message on the following ones. `mqtt://` is for local addresses. Put credentials in the URL only with TLS.
- **IFTTT** takes the webhook's HTTPS URL and, optionally, JSON on the following lines.
- **Tasker and other apps** get a custom broadcast. In the setting, enter the action name and, optionally, the target package after a space. The integer extras `button` and `gesture` are sent. The **Presentation** action sends `io.github.ricardodacp.kronabyunofficial.SLIDE` with `direction` to the given package; it needs a receiving app on the phone.
- **Music, Do Not Disturb, Camera and Torch** use Android's own functions. Do Not Disturb and the torch need the matching permissions. The camera opens through a notification while the app is in the background; with the accessibility service **Kronaby: photo from the watch** turned on, it also takes the photo with Pixel Camera's 5-second timer.
- **Stop alarm**, **Snooze alarm** and **Decline call** act on the phone. The first two press the button on the clock app's own notification (they need notification access). **Decline call** only ends a call that is ringing, never one in progress, also with the phone on vibrate or silent (it needs the phone state permission); with a message, it sends it by SMS to the caller (the number stays only in memory while it rings).
- **Point hands** shows the phone battery, a value or a timer on the hands for a while. The scale goes from 12 to 10 o'clock.
- **Time in Morse** vibrates the time as four digits; repeating the gesture stops it. **Macro** runs several actions in a row, with a pause between them.
- **Switch profile** by gesture: empty moves to the next one; the watch vibrates as many times as the profile's position.

## Vibration and hands

- **Vibrate** takes 1 to 9 pulses, a named pattern (`short`, `long`, `double`, `triple`, `heart`, `rising`, `waves`, `sos`, `door`, `rock`, `gallop`, `phone`, `strong`) or milliseconds `on,off,on…` (odd count, up to 17 values, up to 2000 ms each). Notification rules take the same patterns, and **Settings → Vibration** lets you try them. The Portuguese names saved by versions up to 0.10 (`curta`, `coracao`, `forte`…) still work.
- **Hands:** point at two marks (0–59), stopwatch (hours = minutes, minutes = seconds), timer up to 60 min with three strong vibrations at the end (the phone rings instead if the watch is not connected by then), dice with 2 to 12 faces and a counter. With 0 minutes set, a crown press leaves the timer.
- **Watch timer** (crown single press only) leaves the press to the watch's built-in timer, which answers at once because nothing goes through the phone: press the crown, add minutes with the top pusher, press the crown to start. The watch vibrates at the end with its own pattern.

## Alerts

- **Notifications** use rules picked per app, contact or phrase, each on its own hour of the dial with its own number of vibrations. Turn on both the rules in **Alerts** and notification access in Android settings. The text is only checked for apps with an active rule and stays on the phone.
- In **Alerts** you can follow the phone's Do Not Disturb, ask for **Remind until read** (vibrates again every X minutes, up to N times, while the notification is on the phone; allow «Alarms & reminders» for it to come on time while the phone sleeps) and pick **Stronger vibration** (400 ms pulses, and the official app's «stronger» vibrations for the watch's own alerts).
- A ringing call vibrates again every 3 seconds (90 s at most) until you answer, decline or it stops ringing; pressing a watch button silences it, and that button's action still runs.
- **Quiet hours**: while they last, only calls and messages from the chosen contacts reach the watch. A contact is recognised by the phone number or by the whole name in the notification's title: «Ana» matches «Ana (2 messages)», not «Mariana». The person in a notification rule works the same way.
- The **Watch alerts** Quick Settings tile turns the forwarding on and off.

## Dials, alarms and reminders

- **Settings → Dials and hands → Dial contents** reads the watch's dials and lets you choose what each one shows, among what that dial's scale allows: time, world time, date, day of the week or step progress. The page draws your model's dials (sub-dials included); tap one on the drawing or in the list. Small dials are named by their position on the watch, and before the watch connects the page shows what your model has. World time uses one city for all dials; send it again after a daylight saving change. The main dial goes back to its chosen content after a temporary display on the hands. The same page syncs the time, calibrates the hands and starts temporary displays (timer, point hands, show a value, back to the time).
- **Dials with phone data**, on watches that accept remote hands (`cap` field 4): temperature, chance of rain, sunrise and sunset and UV index (Open-Meteo forecast, no account, for the phone's approximate location or a chosen city), day or year progress, moon phase, next phone alarm, next calendar event and phone battery. Each dial only offers what its scale allows. The app works out the values every minute and only writes to the watch when a hand has to move; with no data, the hand stays at 12.
- **Alarms** (on **Home** under *On the watch*, or in **Alerts → Watch and phone**) keeps up to 8 weekly alarms in the app. **Send to the watch** replaces the watch's list with the alarms that are on. **Copy the phone alarm** adds the phone's next alarm (within the next week) as the last in the list and writes it again when it changes; with it, up to 7 app alarms fit. **Stop and snooze on both** links the two alarms: stopping or snoozing on the watch does the same on the phone; stopping on the phone takes the vibration away from the alarm the watch is still ringing and gives it back when the watch is done (150 s later at most).
- The vibrations of the watch's own alerts (`alert_assign`): at each connection, the app gives the alarm a vibration if it has none, and the Get moving reminder too while you have it on. On a Nord set up by the official app, the step goal had no vibration; the app leaves it that way.
- **Get moving reminder** (Alerts → Watch and phone) vibrates after an hour still, between the chosen hours. When the watch reminds you, and when you move after it, the event shows under **Buttons → Test gestures**.
- **Watch and phone**: «Vibrate when the phone is lost» is the watch's own alert, only on models that list it (`cap` field 27; the Nord tested does not). «Alarm if you leave the watch» rings on the phone if the link drops and the watch does not come back within 2 minutes, outside quiet hours. **Find watch** makes the watch vibrate until you press a button, 2 minutes at most.
- **Reminders** (Alerts): drink water and move (every X minutes between two hours; «move» is skipped if the watch counted steps in that interval), an hourly chime and phone battery low. They stay silent during quiet hours and with Do Not Disturb. For them to come on time while the phone sleeps, allow «Alarms & reminders» for the app.
- **Features the watch does not have** move to the end of their group, with «Not supported» under the title, the reason and a locked switch. Tapping shows the reason; for the out-of-range alert, the message offers **Turn alarm on** for the phone alarm. When a whole group is unsupported, the reason shows once, under the group. The app learns this at the first connection, from the watch's command list and `cap`, and keeps it for that watch.
- The watch does not let the app read these settings back. The official app may change them again if you use it.

## Activity

**Activity** shows today's steps against the goal and the history the watch keeps (5 days on the Nord), which the app stores day by day. **Send to Health Connect** (Android 14 or later) sends the steps of the last 7 days, one record per day; sending again replaces the same days.

## Automation

With **Settings → Automation** on, Tasker, MacroDroid or Automate can send a broadcast to the `io.github.ricardodacp.kronabyunofficial` package with the `token` extra shown in the app. Actions:

| Action | Extras |
| --- | --- |
| `io.github.ricardodacp.kronabyunofficial.VIBRATE` | `pattern` or `pulses` |
| `io.github.ricardodacp.kronabyunofficial.SHOW` | `hour`, `minute`, optional `seconds` |
| `io.github.ricardodacp.kronabyunofficial.PROFILE` | `name` (empty for the next profile) |
| `io.github.ricardodacp.kronabyunofficial.PADEL` | `command`, `slot` (only with the padel scorer on) |
| `io.github.ricardodacp.kronabyunofficial.TOOL` | `type`, `value`; `type` can also be `find_watch`, `morse_time`, `alarm_stop` or `alarm_snooze` |

The home-screen widget **The active profile's gestures** shows the active profile and what each gesture does.

## Padel scorer (optional)

The app can score padel matches in **Marcador Padel**, a separate scorer app ([source](https://github.com/ricardodacp/padel-scoreboard)). The integration is off by default: the Padel profile, the padel actions, **Settings → Maintenance → Padel** and the `.PADEL` automation stay hidden until you turn on **Settings → Maintenance → Padel scorer**. Turning it on creates a Padel profile for command 1 if there is none; turning it off sets the Padel profiles aside without deleting them.

1. In Marcador Padel, add a device of type **Pela rede Wi‑Fi**. Choose **A minha equipa** so that the `ponto` command scores for your pair. Save the command. **Connect to Marcador Padel**, in **Settings → Maintenance → Padel**, sets the watch up in the scorer.
2. The **Padel** profile is set up for command 1. If the scorer gave you another number, choose **Home → New profile → Padel profile** and pick that number.
3. Activate the **Padel** profile. In the scorer, open a test match and choose who serves first.

| Gesture | Action |
| --- | --- |
| Top button, press | Point for us |
| Bottom button, press | Point for them |
| Bottom button, long press | Undo the last point |
| Crown, press | Score on the hands |
| Crown, very long press | Switch profile |

With **Vibrate on scoring** on (Settings → Maintenance → Padel), the watch vibrates once (us), twice (them) or once long (undo) after each point. With **Score on the hands** on, the hands show the points for 6 s: hour hand = us, minute hand = them, at the 15, 30, 40 and 50 (advantage) marks. At 0-0 in a game they show the games of the set (each hour = 1 game). Point refused by the scorer: one long vibration. No answer: SOS. Old Padel profiles with HTTP requests to the scorer are converted automatically.

Both apps run on the same Android, so the remote works without internet or a hotspot. The app sends each point as a broadcast to the scorer, as a watch would, and reads the score from the scorer's notification; turn on notification access. The scorer's commands (`ponto`, `adversario`, `desfazer`, `resultado`) and replies are in Portuguese, as the scorer defines them. While you play, keep the scorer open on a match and the app connected to the watch.

When the active profile gives the single crown press an app action other than **Watch timer**, the app turns off the watch's own Timer on that press and turns it back on when you leave the profile or disconnect in the app. If the link drops during a match, the restore waits for the next connection.

## Watch commands and diagnostics

**Settings → Maintenance → Watch commands** lists every command the connected watch announces, with what it does and how the app uses it: used by the app, read only, or not used (unknown, factory tests, debugging, or risky). Commands that only report a value have a **Read** button; a read never changes the watch. Build information, diagnostics, settings and crash reports are shown with the field names the watch itself gives (`map_buildinfo`, `map_diag`, `map_settings`, `map_error`). The firmware version appears next to the entry.

**Settings → Maintenance → Share diagnostic report** puts the app, phone and watch details and the app's recent log into one text to attach to an issue, without adb. Bluetooth addresses are hidden and nothing is sent until you pick an app in the share sheet. With adb, the same log is:

```sh
adb logcat -s ChronabyLink ChronabyService ChronabyAutomation ChronabyCrown ChronabyDials
```

The log can hold notification text and phone numbers: check it before posting it. What the app learned about the protocol is in [protocol.md](protocol.md).

## Data and backup

- The `pulso.db` database holds all settings (profiles, alerts, alarms, dials, automation) and the step history and goals of each watch. Older versions kept the steps elsewhere; that data moves to the database on first start.
- Android includes only this database in the automatic backup to Google Drive. The backup is free and does not count against Drive storage. It runs about once a day while the phone charges on Wi‑Fi. When you reinstall or change phones, the settings come back from the database. The watch command cache and pending restores are left out.
- To make the backup, Android stops the app. The watch connection comes back by itself right after, as after the system closes the app for lack of memory. If Android does not let it come back in the background, the connection returns when you open the app. Only **Disconnect** keeps it disconnected.
- **Settings → Data and backup** shows how many settings and step days are stored. To force a backup over USB: `adb shell bmgr backupnow io.github.ricardodacp.kronabyunofficial`.

## The watch on Home

Home shows the watch's family (for example «Kronaby Nord») and, under it, the model reference the watch reports over Bluetooth (for example `A1000-1610`). The family comes from a table of known references in [protocol.md](protocol.md#5-model-references); an unknown reference shows the watch's own name instead. Then come the coin cell, the link and today's steps.

The cell state is what the watch reports right after connecting, in the `error` event: 22 normal, 6 low, 5 critical (found by [jonassjoh/kronaby](https://github.com/jonassjoh/kronaby)). There is no percentage. When the cell turns low or critical, the app warns once with a notification. The `vbat` command answers in millivolts on an unknown scale, so it is not used.
