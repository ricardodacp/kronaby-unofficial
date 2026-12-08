# Kronaby Unofficial

A native Android app that turns the buttons of a Kronaby watch into commands. The app connects over Bluetooth LE, reads the gestures and runs the active profile's actions on the phone. Settings, profiles and step history live in an SQLite database on the phone. Android copies it to your Google Drive for free (see [Data and backup](#data-and-backup)).

The app is available in English, European Portuguese, Spanish, French, German, Swedish and Japanese. It follows the phone's language until you choose one in **Settings → Language**. On Android 13 and later, **Android Settings › Apps › Kronaby › Language** provides the same choice. On Android 12, changing languages restarts the app and it reconnects to the watch.

> **Not affiliated with Kronaby.** This is an independent, unofficial app. Kronaby is a trademark of its owner; the name is used only to say which watches the app works with. The app does not use any code from the official app, and the watch can stop working with it after a firmware update. Use it at your own risk.

<p align="center">
  <img src="docs/screenshots/home.png" width="200" alt="Home: the watch, its battery, link and steps, and the active profile">
  <img src="docs/screenshots/buttons.png" width="200" alt="Buttons: each gesture of the top button and its action">
  <img src="docs/screenshots/activity.png" width="200" alt="Activity: today's steps against the goal and the week's history">
  <img src="docs/screenshots/settings.png" width="200" alt="Settings: dials, vibration, automation and maintenance">
</p>

## Compatibility

| Watch | Status |
| --- | --- |
| Kronaby Nord A1000-1610, firmware 20180515.01 | Tested daily by the maintainer |
| Other Nord, Sekel, Apex and Carat references | Recognised by the app ([model table](docs/protocol.md#5-model-references)) but not tested |

The app needs Android 12 or later with Bluetooth LE. Each model reports its own command map, so a gesture, alarm or dial that the watch does not offer shows as unavailable rather than failing. If you try the app with another model, please open an issue with the reference, the firmware shown in **Settings → Maintenance → Watch commands** and what worked; that is how this table grows.

## Install and connect

1. Download `kronaby-unofficial.apk` from the [latest release](https://github.com/ricardodacp/kronaby-unofficial/releases/latest) and install it on a phone with Android 12 or later and Bluetooth LE. If Android asks for permission to install from the app that opened the APK, grant it for this install.
2. Open Kronaby, tap **Connect watch** and allow **Nearby devices**. Keep the watch close, press the crown once and pick the Kronaby in the list. Accept Android's pairing request if it appears. If you already use the watch on another phone, follow the steps below.
3. Wait while the app discovers the watch's commands. The Kronaby notification keeps the Bluetooth session alive when you switch apps. **Disconnect** in the notification ends it.
4. In **Controls → Button test**, turn the test on and try each gesture. This mode shows the events and pauses the actions. End the test to use the active profile.
At each connection the app checks two things on the watch and fixes them only when needed: if the official app left the side buttons as music or camera controls, it switches them back to sending gestures; if the watch is still in setup mode with the hands spinning, it ends setup.

Which gestures, alarms, vibrations and dials are available depends on the model and firmware. Kronaby reads the watch's command map while connecting. Each session uses one watch.

### Updates

Every release attaches `kronaby-unofficial.apk`, signed with the same key, so a new version installs over the old one and keeps your data. To be told about new versions, add the repository to [Obtainium](https://github.com/ImranR98/Obtainium) ([add directly](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/ricardodacp/kronaby-unofficial)) or watch the repository's releases on GitHub.

To check that an APK comes from this project, compare its signing certificate with this SHA-256 fingerprint, for example with `apksigner verify --print-certs kronaby-unofficial.apk` or the AppVerifier app:

```text
4C:D9:DE:98:09:4F:93:43:2B:13:1A:01:E2:47:74:9E:36:BF:F1:2D:23:AC:87:6F:82:09:4A:24:CD:45:F0:A2
```

### Switching between two phones

The app has no command to hand the watch over: the pairing is managed in Android's Bluetooth settings, as with the official app.

1. On the current phone, tap the status pill and choose **Disconnect**, so the app stops reconnecting. Then, in Android's Bluetooth settings, choose **Forget** on the Kronaby. Profiles and history stay in the app.
2. On the other phone, forget the Kronaby in Bluetooth too if it is saved there. Open Kronaby, tap **Connect watch** and press the crown to pair.
3. If the watch does not show up or refuses to pair, reset its pairing as Kronaby's own instructions describe, then try again. To go back to the first phone, repeat the steps the other way round.

## Padel scorer (optional)

Kronaby can score padel matches in **Marcador Padel**, a separate scorer app ([source](https://github.com/ricardodacp/padel-scoreboard)). The integration is off by default: the Padel profile, the padel actions, **Settings → Maintenance → Padel** and the `.PADEL` automation stay hidden until you turn on **Settings → Maintenance → Padel scorer**. Turning it on creates a Padel profile for command 1 if there is none; turning it off sets the Padel profiles aside without deleting them.

1. In Marcador Padel, add a device of type **Pela rede Wi‑Fi**. Choose **A minha equipa** so that the `ponto` command scores for your pair. Save the command.
2. The **Padel** profile is set up for command 1. If the scorer gave you another number, open **Profiles → Create Padel profile** in Kronaby and pick that number.
3. In Kronaby, activate the **Padel** profile. In the scorer, open a test match and choose who serves first.

| Gesture | Action |
| --- | --- |
| Top button, press | Point for us |
| Bottom button, press | Point for them |
| Bottom button, long press | Undo the last point |
| Crown, press | Score on the hands |
| Crown, very long press | Switch profile |

After each point the watch vibrates once (us), twice (them) or once long (undo). The hands show the points for 6 s: hour hand = us, minute hand = them, at the 15, 30, 40 and 50 (advantage) marks. At 0-0 in a game they show the games of the set (each hour = 1 game). Point refused by the scorer: one long vibration. No answer: SOS. Old Padel profiles with HTTP requests to the scorer are converted automatically.

Both apps run on the same Android, so the remote works without internet or a hotspot. Kronaby sends each point as a broadcast to the scorer, as a watch would, and reads the score from the scorer's notification; turn on notification access for Kronaby. The scorer's commands (`ponto`, `adversario`, `desfazer`, `resultado`) and replies are in Portuguese, as the scorer defines them. While you play, keep the scorer open on a match and Kronaby connected to the watch. The status indicator and the result of the last action appear in **Controls**.

In **Settings → Maintenance → Padel**, Kronaby can free the crown: when the active profile gives the single crown press a padel action, the app turns off the watch's own Timer on that press. Kronaby puts it back when you leave the profile or disconnect in the app. If the link drops during a match, the restore waits for the next connection.

## Other actions

In **Profiles** you can create, edit, duplicate and switch the active profile. The editor assigns actions to the top button, the bottom button and the crown, including the single, multiple and long gestures the firmware reports. The **Everyday** profile comes with shortcuts for music and for finding the phone.

- **HTTP** sends a `GET` when you only enter the URL. For another method, put `METHOD URL` on the first line, optionally `Authorization: ...` on the second and JSON on the following lines. Plain HTTP is only for local IPs; use HTTPS for anything else.
- **Home Assistant** takes the full `https://…/api/services/domain/service` address, the token and the JSON body on separate lines.
- **MQTT** takes `mqtts://server:port/topic` on the first line and the message on the following ones. `mqtt://` is for local addresses. Put credentials in the URL only with TLS.
- **IFTTT** takes the webhook's HTTPS URL and, optionally, JSON on the following lines.
- **Tasker and other Android apps** get a custom broadcast. In the setting, enter the action name and, optionally, the target package after a space. The integer extras `button` and `gesture` are sent. The presentation action sends `io.github.ricardodacp.kronabyunofficial.SLIDE` with `direction` to the given package; it needs a receiving app on the phone.
- **Music, find phone, Do Not Disturb, camera and torch** use Android's own functions. The camera can open through a notification while Kronaby is in the background. Do Not Disturb and the torch need the matching permissions.
- **Hands** can show the phone battery, a value or a timer for a while. The scale goes from 12 to 10 o'clock. The app also offers calibration, time sync, alarms, step goal and quiet hours on the watches that list those commands. Setting a single alarm replaces the watch's alarm list.
- **Notifications** use rules picked per app, an optional phrase and the number of vibrations. Turn on both the rules in Kronaby and notification access in Android settings. The text is only checked for apps with an active rule and stays on the phone. In **Alerts** you can follow the phone's Do Not Disturb, ask for **Remind until read** (vibrates again every X minutes, up to N times, while the notification is on the phone) and pick **Stronger vibration** (400 ms pulses, and the official app's «stronger» vibrations for the watch's own alerts). A ringing call vibrates again every 3 seconds (90 s at most) until you answer, decline or it stops ringing; pressing a watch button silences it, and that button's action still runs. The **Watch alerts** Quick Settings tile turns the forwarding on and off.
- **Stop alarm**, **Snooze alarm** and **Decline call** act on the phone. The first two press the button on the clock app's own notification (they need notification access). «Decline call» only ends a call that is ringing, never one in progress, also with the phone on vibrate or silent (it needs the phone state permission); with a message, it sends it by SMS to the caller (the number stays only in memory while it rings).
- **Time in Morse** vibrates the time as four digits; repeating the gesture stops it. **Macro** runs several actions in a row, with a pause between them. Each action has a **Try it** button that runs it once without saving it.

## Dials, alarms and reminders

- **Watch → Dials** reads the watch's dials and lets you choose what each one shows, among what that dial's scale allows: time, world time, date, day of the week or step progress. The page draws your model's dials (sub-dials included); tap one on the drawing or in the list. Small dials are named by their position on the watch, and before the watch connects the page shows what your model has. World time uses one city for all dials; send it again after a daylight saving change. The main dial goes back to its chosen content after a temporary display on the hands.
- **Dials with phone data**, on watches that accept remote hands (`cap` field 4): temperature, chance of rain, sunrise and sunset and UV index (Open-Meteo forecast, no account, for the phone's approximate location or a chosen city), day or year progress, moon phase, next phone alarm, next calendar event and phone battery. Each dial only offers what its scale allows. The app works out the values every minute and only writes to the watch when a hand has to move; with no data, the hand stays at 12.
- **Watch → Alarms** keeps up to 8 weekly alarms in the app. «Send to the watch» replaces the watch's list with the alarms that are on. **Copy the phone alarm** adds the phone's next alarm (within the next week) as the last in the list and writes it again when it changes; with it, up to 7 app alarms fit. **Stop and snooze on both** links the two alarms: stopping or snoozing on the watch does the same on the phone; stopping on the phone takes the vibration away from the alarm the watch is still ringing and gives it back when the watch is done (150 s later at most).
- The vibrations of the watch's own alerts (`alert_assign`): at each connection, the app gives the alarm a vibration if it has none, and the Get moving reminder too while you have it on. On a Nord set up by the official app, the step goal had no vibration; the app leaves it that way.
- **Get moving reminder** vibrates after an hour still, between the chosen hours. When the watch reminds you, and when you move after it, the event shows in **Controls**.
- **Watch and phone**: «Vibrate when the phone is lost» is the watch's own alert, only on models that list it (`cap` field 27; the Nord tested does not). «Alarm if you leave the watch» rings on the phone if the link drops and the watch does not come back within 2 minutes, outside quiet hours. «Find watch» makes the watch vibrate until you press a button, 2 minutes at most.
- **Features the watch does not have** move to the end of their group, with «Not supported» under the title, the reason and a locked switch. Tapping shows the reason; for the out-of-range alert, the message offers «Turn alarm on» for the phone alarm. When a whole group is unsupported, the reason shows once, under the group. The app learns this at the first connection, from the watch's command list and `cap`, and keeps it for that watch. «Forget the command list» asks again.
- **Reminders** on the Alerts tab: drink water and move (every X minutes between two hours; «move» is skipped if the watch counted steps in that interval), an hourly chime and phone battery low. They stay silent during quiet hours and with Do Not Disturb. For them to come on time while the phone sleeps, allow «Alarms & reminders» for Kronaby.
- The watch does not let the app read these values back. The official app may change them again if you use it.

## Vibration, hands and automation

- **Vibrate watch** takes 1 to 9 pulses, a named pattern (`short`, `long`, `double`, `triple`, `heart`, `rising`, `waves`, `sos`, `door`, `rock`, `gallop`, `phone`, `strong`) or milliseconds `on,off,on…` (odd count, up to 17 values, up to 2000 ms each). Notification rules take the same patterns. The Portuguese names saved by versions up to 0.10 (`curta`, `coracao`, `forte`…) still work.
- **Hands:** point at two marks (0–59), stopwatch (hours = minutes, minutes = seconds), timer up to 60 min with a strong vibration at the end, dice with 2 to 12 faces and a counter.
- **Switch profile** by gesture: empty moves to the next one; the watch vibrates as many times as the profile's position.
- **Automation** (Settings → Automation): with it on, Tasker or MacroDroid send a broadcast to the `io.github.ricardodacp.kronabyunofficial` package with the `token` extra. Actions: `io.github.ricardodacp.kronabyunofficial.VIBRATE` (`pattern`/`pulses`), `.SHOW` (`hour`, `minute`, `seconds`), `.PROFILE` (`name`), `.PADEL` (`command`, `slot`; only with the padel scorer on), `.TOOL` (`type`, `value`; also `find_watch`, `morse_time`, `alarm_stop`, `alarm_snooze`).
- **Widget** «The active profile's gestures» on the home screen: the active profile and what each gesture does.

## Watch commands and protocol

**Settings → Maintenance → Watch commands** lists every command the connected watch announces, with what it does and how the app uses it: used by the app, read only, or not used (unknown, factory tests, debugging, or risky). Commands that only report a value have a **Read** button; a read never changes the watch. Build information, diagnostics, settings and crash reports are shown with the field names the watch itself gives (`map_buildinfo`, `map_diag`, `map_settings`, `map_error`). The firmware version appears next to the entry. The app's log (`adb logcat -s ChronabyLink ChronabyService`) shows every command sent, every reply and every event. **Settings → Maintenance → Share diagnostic report** puts the app, phone and watch details and the app's recent log into one text to attach to an issue, without adb; Bluetooth addresses are hidden and nothing is sent until you pick an app in the share sheet.

The full protocol reference, with every command, its payload, examples and what has been checked on a real watch, is in [docs/protocol.md](docs/protocol.md).

The command ids change between firmwares, so the app only uses the names and takes the ids from each watch at connection time. Findings checked on a Nord (firmware `20180515.01`, device name Garbo, 83 commands), compared with [victorcrimea/kronaby](https://github.com/victorcrimea/kronaby):

- `onboarding_done` reads 1 once the watch is set up, and writing 1 again makes the watch answer `INVALID_ARGUMENT`. The app reads it first and only sends 1 to a watch still in setup mode (until 0.10.5 it sent it at every connection).
- `dnd` takes `[1 or 0, start hour, start minute, end hour, end minute]`, with integers as in the official app's traffic; `vibrator_end` takes nil (`81 4d c0`). Both used other values until 0.10.5.
- `stillness` hours go from 0 to 23. The watch reports `{stillness: 2}` when it reminds you and `1` when you moved.
- `steps_day` takes the number of days back (0 = today), not the day of the month: the reply is `[steps, day of month]`. The Nord keeps 5 days.
- `error` reports failed commands (`INVALID_ARGUMENT`, `FAULTY_MSGPACK_FORMAT`, …) and, right after connecting, the coin cell (22 normal, 6 low, 5 critical); the app logs the name of each code.
- The Nord also lists commands the reference does not describe: `button_lock`, `complications`, `disp_img`, `factory_reset`, `measure`, `stepper_delay`, `stepper_exec_predef`, `steps_hour` and `timer`.

## Data and backup

- The `pulso.db` database holds all settings (profiles, alerts, alarms, dials, automation) and the step history and goals of each watch. Older versions kept the steps elsewhere; that data moves to the database on first start.
- Android includes only this database in the automatic backup to Google Drive. The backup is free and does not count against Drive storage. It runs once a day while the phone charges on Wi‑Fi. When you reinstall or change phones, the settings come back from the database. The watch command cache and pending restores are left out. To make the backup, Android stops the app. The watch connection comes back by itself right after, as after the system closes the app for lack of memory. If Android does not let it come back in the background, the connection returns when you open the app. Only «Disconnect» keeps it disconnected.
- In **Activity → Send to Health Connect** (Android 14 or later), the steps of the last 7 days go to Health Connect, one record per day; sending again replaces the same days.
- **Settings → Data and backup** shows how many settings and step days are stored. To force a backup over USB: `adb shell bmgr backupnow io.github.ricardodacp.kronabyunofficial`.
- The home screen shows the watch's family (for example «Kronaby Nord») and, under it, the model reference the watch reports over Bluetooth (for example `A1000-1610`); the family comes from a table of known references in [docs/protocol.md](docs/protocol.md#5-model-references), and an unknown reference shows the watch's own name instead. Then come the coin cell, the link and today's steps. The cell state is what the watch reports right after connecting, in the `error` event: 22 normal, 6 low, 5 critical (found by [jonassjoh/kronaby](https://github.com/jonassjoh/kronaby)). There is no percentage. When the cell turns low or critical, the app warns once with a notification. The `vbat` command answers in millivolts on an unknown scale (about 2.44 V with a two-month-old cell), so it is not used.

## Building on another computer

Install JDK 17 or later and the Android SDK with platform 36 and Build Tools 36.0.0 or later. Set `ANDROID_HOME` to the SDK or create `local.properties` with `sdk.dir=/path/to/the/sdk`. The first build downloads Gradle and the build dependencies.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

On Windows, use `gradlew.bat` if it is there, or open the project in Android Studio and choose **Run**. On Linux or macOS you may need `chmod +x gradlew` after unpacking. The APK ends up in `app/build/outputs/apk/debug/app-debug.apk`. To install over USB with debugging on, use `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

English strings are in `app/src/main/res/values/strings*.xml`. Translations use the matching `values-pt`, `values-es`, `values-fr`, `values-de`, `values-sv` and `values-ja` resource directories. To add a language, declare its BCP 47 tag in `app/src/main/res/xml/locales_config.xml` and provide its localized resources. The app and Android settings use that same list. `TranslationsTest` checks resource coverage and format arguments for each offered language. Debug builds also include `en-XA` for text expansion and `ar-XB` for right-to-left layout testing.

Released APKs are signed with the project's release key, which is not in the repository. Your own builds use your debug key, so Android asks you to uninstall the released app before installing one of them. Uninstalling deletes the local data. If Google backup is on, Android restores it when you reinstall with the same signature.

To sign with your own key, put a `keystore.properties` at the project root with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`; `./gradlew :app:assembleRelease` then writes a signed `app/build/outputs/apk/release/app-release.apk`, and debug builds use the same key. Both files are ignored by Git.

Versions and the changelog come from [release-please](https://github.com/googleapis/release-please): merging its release PR raises the version in `app/build.gradle` (`versionCode` follows `versionName`), updates `CHANGELOG.md` and creates the tag and a draft release. The maintainer then runs `./release.sh` (or `./release.sh notes.md` to replace the generated notes) on `main`. The script runs the tests and lint, builds the release APK, checks that it carries the release certificate, uploads `kronaby-unofficial.apk` to the draft and publishes it.

## Contributing

Bug reports are welcome as GitHub issues; the template asks for the watch model, firmware and Android version, because the watches differ. Pull requests run the unit tests, lint, a secret scan and a check of the PR title on GitHub Actions. Keep comments, documentation and English strings in English, and add every new string to each `values-*` translation so that `TranslationsTest` passes. See [CONTRIBUTING.md](CONTRIBUTING.md) for branches, commit messages and releases, and [SECURITY.md](SECURITY.md) to report a vulnerability privately.

## Permissions

Each permission is asked for only when you use the feature that needs it, and nothing leaves the phone unless you set up an action that sends it (an HTTP request, Home Assistant, a webhook).

| Permission | Used for |
| --- | --- |
| Nearby devices (Bluetooth) | Finding and talking to the watch |
| Notifications, notification access, Do Not Disturb | The connection notification; forwarding notifications to the watch; following the phone's Do Not Disturb |
| Contacts, phone, call log | Vibrating on calls, declining calls and calling favourite contacts from the watch |
| SMS | Declining a call with a text message |
| Calendar | The next event on a dial (start times only) |
| Camera | The camera shutter action |
| Approximate location | The weather on a dial, when you choose your location over a city |
| Health Connect (steps) | Exporting the watch's steps |
| Alarms, boot, wake lock | Reminders, alarms and reconnecting after a restart |
| Internet | HTTP, Home Assistant and weather actions |

## License

[GNU General Public License v3.0 or later](LICENSE). The fonts in `app/src/main/assets/fonts` keep their own SIL Open Font License, included next to them.

## References

Own implementation from public behaviour and protocol descriptions; several features follow the findings documented by [jonassjoh/kronaby](https://github.com/jonassjoh/kronaby) (cell state, alert vibrations, alarm events, remote hands), without copying its code. [Independent description of the Kronaby API](https://github.com/victorcrimea/kronaby) · [BLE protocol notes](https://github.com/jonassjoh/kronaby/blob/main/docs/protocol.md) · [Bluetooth LE in the background on Android](https://developer.android.com/develop/connectivity/bluetooth/ble/background)
