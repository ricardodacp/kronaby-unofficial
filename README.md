# Kronaby Unofficial

A native Android app that turns the buttons of a Kronaby watch into commands. The app connects over Bluetooth LE, reads the gestures and runs the active profile's actions on the phone. Settings, profiles and step history live in an SQLite database on the phone, which Android copies to your Google Drive for free (see [Data and backup](docs/user-guide.md#data-and-backup)).

The app is available in English, European Portuguese, Spanish, French, German, Swedish and Japanese. It follows the phone's language until you choose one in **Settings → Language**. On Android 13 and later, **Android Settings › Apps › Kronaby Unofficial › Language** provides the same choice. On Android 12, changing languages restarts the app and it reconnects to the watch.

> **Not affiliated with Kronaby.** This is an independent, unofficial app. Kronaby is a trademark of its owner; the name is used only to say which watches the app works with. The app does not use any code from the official app, and the watch can stop working with it after a firmware update. Use it at your own risk.

<p align="center">
  <img src="docs/screenshots/home.png" width="200" alt="Home: the watch, its battery, link and steps, and the active profile">
  <img src="docs/screenshots/buttons.png" width="200" alt="Buttons: each gesture of the top button and its action">
  <img src="docs/screenshots/activity.png" width="200" alt="Activity: today's steps against the goal and the week's history">
  <img src="docs/screenshots/settings.png" width="200" alt="Settings: dials, vibration, automation and maintenance">
</p>

## Features

- **Profiles of button actions**: every gesture the firmware reports (single, multiple, long and very long presses on the top button, bottom button and crown) can run an action. Switch profiles from the app, from a gesture or from Tasker.
- **Phone actions**: music, find phone, Do Not Disturb, camera shutter, torch, stop or snooze the phone alarm, decline a call (optionally with an SMS), macros of several actions.
- **Integrations**: HTTP requests, Home Assistant, MQTT, IFTTT webhooks and Android broadcasts for Tasker, MacroDroid and other apps, in both directions.
- **Alerts on the watch**: notification rules per app, contact or phrase, each on its own hour and vibration; repeated call vibration, «remind until read», quiet hours that follow the phone's Do Not Disturb, and a Quick Settings tile.
- **Dials and hands**: choose what each dial shows, phone data on the hands (weather, sun, moon, battery, next alarm or event), stopwatch, timer, dice, counter and the time in Morse.
- **Alarms and reminders**: up to 8 weekly alarms, the phone's next alarm copied to the watch, stop and snooze linked between both, Get moving, water, hourly chime and low phone battery reminders.
- **Activity**: the watch's daily steps, a goal, a week's history and an export to Health Connect.
- **Padel scorer** (optional, off by default): score matches in the separate Marcador Padel app from the watch.
- **Diagnostics**: every command the watch announces, with read-only access to its status, and a diagnostic report to attach to an issue.

The [user guide](docs/user-guide.md) explains each feature and where to find it.

## Compatibility

| Watch | Status |
| --- | --- |
| Kronaby Nord A1000-1610, firmware 20180515.01 | Tested daily by the maintainer |
| Other Nord, Sekel, Apex and Carat references | Recognised by the app ([model table](docs/protocol.md#5-model-references)) but not tested |

The app needs Android 12 or later with Bluetooth LE. Each model reports its own command map, so a gesture, alarm or dial that the watch does not offer shows as unavailable rather than failing. If you try the app with another model, please open an issue with the reference, the firmware shown in **Settings → Maintenance → Watch commands** and what worked; that is how this table grows.

## Install and connect

1. Download `kronaby-unofficial.apk` from the [latest release](https://github.com/ricardodacp/kronaby-unofficial/releases/latest) and install it on a phone with Android 12 or later and Bluetooth LE. If Android asks for permission to install from the app that opened the APK, grant it for this install.
2. Open **Kronaby Unofficial**, tap **Connect watch** and allow **Nearby devices**. Keep the watch close, press the crown once and pick the Kronaby in the list. Accept Android's pairing request if it appears. If you already use the watch on another phone, see [Switching between two phones](#switching-between-two-phones).
3. Wait while the app discovers the watch's commands. The app's notification keeps the Bluetooth session alive when you switch apps; **Disconnect** in the notification ends it.
4. Press a button on the watch: the drawing on **Home** lights up the button you pressed. Tap a button on that drawing, or open **Buttons**, to see and change what each of its gestures does. To try the gestures without running their actions, turn on **Test mode** at the end of **Buttons**: each press shows there instead, and the test ends when you leave the tab.

At each connection the app checks two things on the watch and fixes them only when needed: if the official app left the side buttons as music or camera controls, it switches them back to sending gestures; if the watch is still in setup mode with the hands spinning, it ends setup.

### Updates

Every release attaches `kronaby-unofficial.apk`, signed with the same key, so a new version installs over the old one and keeps your data. To be told about new versions, add the repository to [Obtainium](https://github.com/ImranR98/Obtainium) ([add directly](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/ricardodacp/kronaby-unofficial)) or watch the repository's releases on GitHub.

To check that an APK comes from this project, compare its signing certificate with this SHA-256 fingerprint, for example with `apksigner verify --print-certs kronaby-unofficial.apk` or the AppVerifier app:

```text
4C:D9:DE:98:09:4F:93:43:2B:13:1A:01:E2:47:74:9E:36:BF:F1:2D:23:AC:87:6F:82:09:4A:24:CD:45:F0:A2
```

### Switching between two phones

The app has no command to hand the watch over: the pairing is managed in Android's Bluetooth settings, as with the official app.

1. On the current phone, open **Settings** in the app and tap **Disconnect**, so the app stops reconnecting. Then, in Android's Bluetooth settings, choose **Forget** on the Kronaby. Profiles and history stay in the app.
2. On the other phone, forget the Kronaby in Bluetooth too if it is saved there. Open the app, tap **Connect watch** and press the crown to pair.
3. If the watch does not show up or refuses to pair, reset its pairing as Kronaby's own instructions describe, then try again. To go back to the first phone, repeat the steps the other way round.

## Troubleshooting

- **The watch does not show up in the list.** Press the crown once to wake its radio and keep it next to the phone. If it is paired with another phone, choose **Forget** there first. If this phone already has the Kronaby saved in Bluetooth from an earlier pairing, forget it and connect again.
- **The connection drops while the phone is idle.** Set the app's battery usage to **Unrestricted** in **Android Settings › Apps › Kronaby Unofficial › App battery usage**. Some manufacturers stop background apps more aggressively; [dontkillmyapp.com](https://dontkillmyapp.com/) has the steps for each brand. The app reconnects by itself after a restart, an update or turning Bluetooth off and on, unless you chose **Disconnect**.
- **Notifications do not reach the watch.** Turn on notification access for the app in Android settings, and check in **Alerts** that a rule covers the app and that the Quick Settings tile **Watch alerts** is on. Quiet hours and the phone's Do Not Disturb, when followed, hold alerts back.
- **Reminders come late.** Allow **Alarms & reminders** for the app in Android settings.
- **The camera opens but takes no photo.** The automatic shutter needs the accessibility service **Kronaby: photo from the watch** and only works with Pixel Camera (see [Permissions](#permissions)). Without it, the action only opens the camera.
- **Send to Health Connect is missing.** It needs Android 14 or later.
- **Something else.** Open an issue and attach the report from **Settings → Maintenance → Share diagnostic report**.

## Permissions

Each permission is asked for only when you use the feature that needs it.

| Permission | Used for |
| --- | --- |
| Nearby devices (Bluetooth) | Finding and talking to the watch |
| Notifications, notification access, Do Not Disturb | The connection notification; forwarding notifications to the watch; following the phone's Do Not Disturb; stopping and snoozing the phone alarm |
| Contacts, phone, call log | Vibrating on calls, alerts and quiet-hour exceptions for favourite or chosen contacts, declining calls |
| SMS | Declining a call with a text message |
| Calendar | The next event on a dial (start times only) |
| Camera | The camera shutter action |
| Accessibility service (optional) | The automatic shutter of the camera action: opens Pixel Camera, picks its 5-second timer and presses the shutter. It is limited to the Pixel Camera app and only reads its screen |
| Approximate location | The weather on a dial, when you choose your location over a city |
| Health Connect (steps) | Exporting the watch's steps |
| Alarms, boot, wake lock | Reminders, alarms and reconnecting after a restart |
| Internet | HTTP, Home Assistant, MQTT, IFTTT and weather |

## Privacy

- The app has no account, no analytics and no advertising, and it does not include third-party libraries.
- Nothing leaves the phone unless you set up an action that sends it: an HTTP request, Home Assistant, MQTT or an IFTTT webhook sends what you configured, to the address you entered.
- The weather dials ask [Open-Meteo](https://open-meteo.com/) for the forecast of the phone's approximate location or the city you chose, without an account.
- Notification text is only checked for apps with an active rule and stays on the phone. The number of a ringing call stays in memory only while it rings.
- Android's automatic backup copies the app's database (settings and step history) to your Google Drive; see [Data and backup](docs/user-guide.md#data-and-backup).
- The diagnostic report hides Bluetooth addresses and is only sent when you pick an app in the share sheet.

## Tech stack

- Java 17 and the Android SDK only (min SDK 31, target SDK 36), with no runtime dependencies: the UI is built from plain Android views, MessagePack is encoded by hand and settings live in the platform's SQLite.
- Gradle with the Android Gradle Plugin; JUnit 4 for JVM unit tests and Android Lint with warnings as errors.
- GitHub Actions for CI (tests, lint, build, secret scan), release-please for versions and the changelog, and a local script for signed releases ([ADR 0002](docs/adr/0002-sign-releases-locally.md)).

## Project structure

```text
app/
  build.gradle                 version, SDK levels and signing
  lint-baseline.xml            lint warnings accepted so far
  src/main/
    AndroidManifest.xml        permissions, services and receivers
    java/io/github/ricardodacp/kronabyunofficial/
                               all app code, one package (see docs/architecture.md)
    res/values*/               strings (English in values/, one folder per translation)
    res/xml/                   language list, backup rules, widget and accessibility config
    assets/fonts/              bundled fonts and their licences
  src/test/                    JVM unit tests
docs/                          protocol, architecture, user guide, ADRs and screenshots
release.sh                     builds, checks and publishes a signed release
```

## Building and testing

Install JDK 17 or later and the Android SDK with platform 36, set `ANDROID_HOME` (or create `local.properties` with `sdk.dir=/path/to/the/sdk`) and run the same checks as CI:

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/app-debug.apk`. Your own builds use your debug key, so Android asks you to uninstall the released app before installing one of them, which deletes its local data. [CONTRIBUTING.md](CONTRIBUTING.md) covers Windows, signing with your own key, translations and the release process.

## Documentation

- [User guide](docs/user-guide.md): every feature, where to find it and how to set it up.
- [Watch protocol](docs/protocol.md): the Bluetooth LE commands and events, and what was checked on a real watch.
- [Architecture](docs/architecture.md): how the app is organised and where its data lives.
- [Architecture decision records](docs/adr/): why the project is built the way it is.

## Roadmap

- Confirm more watch models: reports from Sekel, Apex and Carat owners fill the [compatibility table](#compatibility).
- Answer the protocol's [open questions](docs/protocol.md#6-open-questions), such as the `vbat` scale and the commands nobody has described yet.
- Ideas and requests are tracked as [GitHub issues](https://github.com/ricardodacp/kronaby-unofficial/issues).

## Contributing

Bug reports are welcome as GitHub issues; the template asks for the watch model, firmware and Android version, because the watches differ. See [CONTRIBUTING.md](CONTRIBUTING.md) for building, branches, commit messages, translations and releases, and [SECURITY.md](SECURITY.md) to report a vulnerability privately.

## License

[GNU General Public License v3.0 or later](LICENSE). The fonts in `app/src/main/assets/fonts` keep their own SIL Open Font License, included next to them.

## References

Own implementation from public behaviour and protocol descriptions; several features follow the findings documented by [jonassjoh/kronaby](https://github.com/jonassjoh/kronaby) (cell state, alert vibrations, alarm events, remote hands), without copying its code. [Independent description of the Kronaby API](https://github.com/victorcrimea/kronaby) · [BLE protocol notes](https://github.com/jonassjoh/kronaby/blob/main/docs/protocol.md) · [Bluetooth LE in the background on Android](https://developer.android.com/develop/connectivity/bluetooth/ble/background)
