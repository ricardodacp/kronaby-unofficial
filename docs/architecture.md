# Architecture

Kronaby Unofficial is a single-module Android app (`app/`) written in Java 17 with no runtime dependencies beyond the Android SDK. All code lives in one package, `io.github.ricardodacp.kronabyunofficial`; this page groups its classes by role and follows a button press from the watch to the phone.

## Names you will meet in the code

- **Pulso** is the project's internal name from its first versions: `PulsoApp`, `PulsoDatabase`, `PulseUi`, the `pulso.db` database and the `pulso` preferences file. Renaming them would lose the data and settings of installed copies, so they stay.
- **Chronaby** is the prefix of the log tags (`ChronabyLink`, `ChronabyService`, `ChronabyAutomation`, `ChronabyCrown`, `ChronabyDials`) and of the app's thread names.
- Some notification channel ids and stored values are in Portuguese (for example the `temporizador` channel and vibration names saved before 0.11). Channel ids cannot change without dropping the user's channel settings, and old values are still read.

## From a button press to an action

```text
watch ──BLE notify──▶ WatchLink ──▶ WatchService ──▶ Profiles (active profile) ──▶ ActionRunner ──▶ phone / network
                       │  MessagePack                  │                              │
                       │  WatchProtocol (names ↔ ids)  │ padel, crown                 └─ WatchExtras / WatchTools (hands, vibration)
                       ▼                               ▼
                 command map cache               UI (MainActivity) via observers
```

1. **`WatchLink`** owns the GATT connection: pairing, service discovery, the MTU, the command queue and the event subscription. It reads the watch's `map_cmd` at the first connection, caches it per watch and translates command names to that watch's ids ([protocol §1](protocol.md#command-ids-differ-between-watches)). **`MessagePack`** encodes and decodes the payloads; **`WatchProtocol`** describes every known command.
2. **`WatchService`** is the foreground service (`connectedDevice` type) that keeps the link alive while the app is in the background. It runs the connection sequence ([protocol §2](protocol.md#2-connection-sequence-used-by-the-app)), receives gesture events and hands them to the active profile. **`ReconnectPolicy`** decides when to retry after a drop, **`StaleBondDetector`** tells a pairing the watch has forgotten from a failed attempt, and **`ReconnectReceiver`** restarts the service after a reboot or an update.
3. **`Profiles`** and **`ProfileStore`** hold the profiles and resolve a gesture to an action. **`ActionCatalog`** lists every action for the picker, and **`ActionRunner`** runs it: phone functions, network requests (HTTP, Home Assistant, MQTT, IFTTT) on a background thread, and broadcasts.
4. **`WatchExtras`**, **`WatchTools`**, **`Vibration`**, **`Morse`** and **`RemoteDials`** drive the hands and the motor. **`WatchSettings`** and **`WatchAlertSlots`** write the watch-owned settings (alarms, Get moving, dial contents, alert vibrations). **`WatchSupport`** works out which features a watch lacks from its command list and `cap` reply.

## Phone-side inputs

| Class | Android entry point | Role |
| --- | --- | --- |
| `PhoneNotifications` | `NotificationListenerService` | Notification and call alerts, the phone alarm, the padel scorer's score |
| `AlertRules`, `QuietHours`, `FavoriteContacts` | — | Which notification reaches the watch, on which hour and with which vibration |
| `CallControl`, `PhoneAlarm` | — | Declining calls; mirroring, stopping and snoozing the phone alarm |
| `Reminders` | `AlarmManager` receiver | Water, move, hourly chime and low-battery reminders |
| `UnreadReminders` | `AlarmManager` receiver | «Remind until read»: the notifications to repeat and when |
| `AutomationReceiver` | Exported broadcast receiver | Tasker and MacroDroid control, gated by a token ([user guide](user-guide.md#automation)) |
| `AlertsTile` | Quick Settings tile | Turns notification forwarding on and off |
| `GesturesWidget` | App widget | The active profile's gestures on the home screen |
| `CameraShutter` | Accessibility service | Presses Pixel Camera's shutter ([ADR 0005](adr/0005-accessibility-service-for-the-camera-shutter.md)) |
| `HealthExport` | Health Connect | Exports the daily steps |
| `PadelFeature`, `PadelLink`, `PadelScore`, `CrownPadel` | Broadcasts to the scorer app | The optional padel integration ([ADR 0006](adr/0006-padel-integration-off-by-default.md)) |

## User interface

The UI is built in code from plain Android views, without XML layouts (the widget is the only layout file) or a UI toolkit ([ADR 0003](adr/0003-plain-java-and-android-views.md)). **`MainActivity`** renders the five tabs and their pages; larger screens have their own classes (`AlertsScreen`, `DialSettingsScreen`, `ActivityDashboard`). **`PulseUi`** and **`SettingsUi`** are the design system's components and tokens, documented in [DESIGN.md](../DESIGN.md). **`WatchView`** draws the connected model's case and dials from **`WatchModels`**. The screens follow the service through observers and never talk to the watch directly.

All words come from `res/values*/strings*.xml` through **`Text`**, so code without a `Context` (records, enums) can still be translated. **`AppLanguage`** applies the language chosen in Settings.

## Where data lives

| Store | Content | In the Google Drive backup |
| --- | --- | --- |
| `pulso.db` (SQLite, `PulsoDatabase`) | `settings` (a mirror of the `pulso` preferences), `steps` and `step_goals` per watch | Yes, the only file |
| `pulso` SharedPreferences | Every setting, as the screens and the service read it | No: refilled from the database after a restore |
| `watch_commands` SharedPreferences | The command map of each watch | No: read again from the watch |
| `watch_recovery` SharedPreferences | Pending restores on the watch, such as the main dial's content after a temporary display on the hands | No |

[ADR 0004](adr/0004-sqlite-database-as-the-only-backup.md) explains this split. The backup rules are in `res/xml/device_transfer.xml`.

## Tests

JVM unit tests in `app/src/test` cover the parts that do not need a device: MessagePack, the protocol tables, profiles and gesture dispatch, alert rules, quiet hours, unread reminders, the reconnection policy, watch models and support, the diagnostic report and the padel crown. `TranslationsTest` reads the XML resources directly and checks that every offered language has every string with the same format arguments. Bluetooth behaviour is checked by hand on a real watch; the [protocol notes](protocol.md) record what was confirmed.
