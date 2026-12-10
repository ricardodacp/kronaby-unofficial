# Kronaby BLE protocol

This is the protocol reference behind Kronaby Unofficial: every command a Kronaby can list, what it does, its payload, what has been observed on a real watch and how the app uses it. It builds on the work of [victorcrimea/kronaby](https://github.com/victorcrimea/kronaby) (an Apex 43 mm, firmware `20180911.01.03`) and [jonassjoh/kronaby](https://github.com/jonassjoh/kronaby), and adds what this app found on a **Nord** (reference `A1000-1610`, firmware `20180515.01`, device name `Garbo`, 83 commands), tested from a Pixel 9 Pro on 2026-12-07.

Legend for the **App** column:

- **uses**: the app sends it or listens to it.
- **reads**: only read, from Settings → Maintenance → Watch commands.
- **no**: not used (unknown, factory tests, debugging, or risky).

Everything here can be checked on your own watch: open **Settings → Maintenance → Watch commands**, and watch the log with `adb logcat -s ChronabyLink ChronabyService ChronabyAutomation ChronabyCrown ChronabyDials` (or share it from **Settings → Maintenance → Share diagnostic report**). The log shows every command sent (`Send`, `Read`), every confirmed write (`Written`), every reply (`Reply`) and every event (`Event`).

## 1. Transport

| Item | Value |
| --- | --- |
| Service | `6e406d41-b5a3-f393-e0a9-e6414d494e41` |
| Command characteristic (write + read) | `6e401980-b5a3-f393-e0a9-e6414d494e41` |
| Event characteristic (notify) | `6e401981-b5a3-f393-e0a9-e6414d494e41` |
| Encoding | [MessagePack](https://msgpack.org/) |
| Pairing | Bonded (Android pairing); press the crown to pair |
| Device Information | Standard service `0x180A`: manufacturer `0x2A29`, model number `0x2A24`, serial `0x2A25`, hardware `0x2A27`, firmware `0x2A26`, PnP ID `0x2A50` |
| MTU | The app asks for 517; long replies are read as long attributes (up to 512 bytes) |

The watch also offers the standard HID service (`0x1812`) and a Nordic DFU service (`00001530-1212-efde-1523-785feabcd123`). The model number is the product reference, not the family name: the Nord answers `A1000-1610` (Apex references such as `A1000-1426` follow the same pattern). The app reads it at each connection and shows it under the watch's name on Home; it never reads the serial number.

The watch asks for a slow connection interval (about 500 ms) to save its coin cell. The app asks Android for the fast interval while it sets up the link and while a long vibration or a moving display plays, then lets it relax. With the slow interval each command takes 0.5–3 s, and a long read (`map_diag`) can take about 18 s.

### Message shapes

| Shape | Bytes | Meaning |
| --- | --- | --- |
| Write (SET) | `{id: payload}` | Map with one entry. Written to the command characteristic. |
| Read (GET) | `[id, args]` | Array of two. Written to the command characteristic, then the same characteristic is read; the reply is `{id: value}`. |
| Event | `{id: payload}` | Notification on the event characteristic, sent by the watch on its own. |

Examples:

- `81 21 92 01 01` = `{33: [1, 1]}`: on the Apex, a single press on the crown (event `button`).
- `92 00 d2 00 00 00 00` = `[0, 0]`: read page 0 of the command map.
- `81 4d c0` = `{77: nil}`: on the Apex, stop the vibration.

### Command ids differ between watches

The id of each command is **not fixed**: the Apex lists `button` as 33, the Nord as 8. Command 0 is always `map_cmd`, which returns the names and ids. The app reads the whole map at the first connection, keeps it per watch, and only uses names. At later connections it checks page 0 again and starts over if anything changed.

The same holds for the field ids of the `map_*` lists: the Nord numbers its diagnostic fields alphabetically (88 `accel_active`, 89 `accel_inactive`, …), while the Apex reference has 84 `uptime_in_min`, 85 `runlevel`, …. Always label status replies with the watch's own `map_*` reply.

## 2. Connection sequence used by the app

1. Pair (bond) if needed, connect over LE, ask for MTU 517 and discover services.
2. Subscribe to the event characteristic.
3. Read `map_cmd` page by page (`[0, page]`) until a page adds nothing, or check page 0 against the saved map.
4. The watch sends `{error: 22}` (or 6 or 5): the state of its coin cell.
5. Read `onboarding_done`; send `{onboarding_done: 1}` only when it does not read 1.
6. About 1 s later: read `cap`, send `datetime`, read `steps_target` and `config_base` (and restore them after a watch restart), send `dnd` off, read and fix `alert_assign`, send `vibrator_config` when the strength changed, send `alarm` when the phone alarm is mirrored, start the remote dials, read `map_buildinfo` and `status_buildinfo`.
7. Read `steps_day` for today and the past days, then every few minutes.

## 3. Command reference

Ids are those of the Apex (victorcrimea) and the Nord (this app). «—» means the watch does not list it.

| Command | Apex | Nord | App | Summary |
| --- | ---: | ---: | --- | --- |
| [`map_cmd`](#map_cmd) | 0 | 0 | uses | Command names and ids |
| [`onboarding_done`](#onboarding_done) | 1 | 46 | uses | Ends setup mode |
| [`config_base`](#config_base) | 2 | 15 | uses | Step counter on and report interval |
| [`status_buildinfo`](#status_buildinfo) | 3 | 55 | uses | Firmware version and build |
| `status_buildinfo_bl` | 4 | 56 | reads | Bootloader build |
| `status_crash` | 5 | 57 | reads | Last crash report (named by `map_error`) |
| [`status_diag`](#status_diag) | 6 | 58 | reads | Diagnostics (named by `map_diag`) |
| [`cap`](#cap) | 7 | 11 | uses | Capabilities |
| `fastmode` | 8 | 32 | no | Faster BLE for a while |
| `id_apperror`, `id_error`, `id_hardfault`, `id_forced_hardfault` | 9–12 | 35–38 | no | Firmware debugging |
| `crash` | 13 | 18 | no | Makes the firmware crash |
| `map_error` | 14 | 42 | reads | Names of crash report fields |
| `map_buildinfo` | 15 | 39 | uses | Names of build info fields |
| `map_diag` | 16 | 40 | reads | Names of diagnostic fields (several pages) |
| `map_settings` | 17 | 43 | reads | Names of internal settings |
| `map_diag_event` | 18 | 41 | reads | Names of diagnostic events |
| [`error`](#error) | 19 | 30 | uses | Error and coin cell events |
| [`datetime`](#datetime) | 20 | 19 | uses | Date and time |
| `weekly_sync`, `periodic` | 21, 22 | 82, 47 | no | Unknown |
| [`forget_device`](#forget_device) | 23 | 33 | no | Forget this phone |
| `conn_int_change` | 24 | 17 | uses | Event: `[interval, latency, timeout]`, e.g. `[371, 4, 6000]`; the Nord sends `[397, 4, 6000]` about 5 s after it grants the fast interval, so the app asks for it again while it still needs it |
| `rssi` | 25 | 53 | reads | Signal from the phone, in dBm |
| `postmortem`, `dump_uart` | 26, 27 | 48, 29 | no | Debugging |
| `settings` | 28 | 54 | reads | Internal settings (named by `map_settings`) |
| `diag_event` | 29 | 25 | no | Diagnostic events |
| `vbat` | 30 | 77 | reads | Cell voltage, unknown scale |
| `vbat_sim` | 31 | 78 | no | Simulates a voltage |
| `upgrade_occurred` | 32 | 76 | no | Unknown |
| [`button`](#button) | 33 | 8 | uses | Button events |
| `button_lock` | — | 9 | no | Unknown |
| [`triggers`](#triggers) | 34 | 75 | uses | Side buttons send gestures |
| `btn_trigger`, `btn_feature` | 35, 36 | — | no | Unknown |
| [`dnd`](#dnd) | 37 | 28 | uses | Quiet hours on the watch |
| `daylight`, `auto_edst` | 38, 39 | 20, 7 | no | Daylight saving |
| `dfu_ready` | 40 | 24 | no | Firmware update mode |
| `config_debug`, `debug_*` | 41–46 | 16, 21–23 | no | Debugging |
| `test`, `test_coil`, `test_fcte` | 47–49 | 68–70 | no | Factory tests |
| `factory_reset` | — | 31 | no | Factory reset |
| [`alarm`](#alarm) | 50 | 1 | uses | Weekly alarms and alarm events |
| [`alert_assign`](#alert_assign) | 51 | 3 | uses | Which vibration each watch alert uses |
| [`alert`](#alert) | 52 | 2 | no | Plays a programmed alert |
| `ancs_filter`, `ancs_misuse`, `ancs_activity` | 53–55 | 5, 6, 4 | no | iPhone notifications (ANCS) |
| `call` | 56 | 10 | no | Incoming call alert |
| [`comp_def`](#comp_def) | 57 | 13 | uses | What each dial shows |
| [`comp_btn`](#comp_btn) | 58 | 12 | uses | The watch's own function on a button |
| `complications` | — | 14 | reads | The watch's own functions |
| [`timezone`](#timezone) | 59 | 72 | uses | World time offset |
| `timezone2`, `timezone3`, `gmt_watch_tz` | 60–62 | 73, 74, 34 | no | More time zones |
| [`remote_data`](#remote_data) | 63 | 51 | uses | Hand positions from the phone |
| `remote_data_config` | 64 | 52 | no | Unknown |
| `stopwatch` | 65 | 67 | reads | The watch's stopwatch |
| [`timer`](#timer) | — | 71 | reads | The watch's timer |
| `newyear` | 66 | 45 | no | Unknown |
| [`dice`](#dice) | 67 | 26 | reads | Faces of the watch's own dice |
| `disp_img`, `measure` | — | 27, 44 | no | Unknown |
| [`stepper_goto`](#stepper_goto) | 68 | 61 | no | Moves a hand for about 3 s |
| `stepper_delay`, `stepper_exec_predef` | — | 59, 60 | no | Unknown |
| [`recalibrate`](#recalibrate) | 69 | 49 | uses | Starts or ends calibration |
| [`recalibrate_move`](#recalibrate) | 70 | 50 | uses | Moves a hand while calibrating |
| [`recalibrate_hand`](#recalibrate) | 71 | — | uses | Moves a hand while calibrating |
| [`steps_target`](#steps) | 72 | 65 | uses | Daily step goal |
| [`stillness`](#stillness) | 73 | 66 | uses | Get moving reminder |
| [`steps_now`](#steps) | 74 | 64 | uses | Steps so far today (event) |
| [`steps_day`](#steps) | 75 | 62 | uses | Steps of a past day |
| `steps_hour` | — | 63 | no | Steps per hour |
| [`vibrator_start`](#vibration) | 76 | 81 | uses | Vibrate now |
| [`vibrator_end`](#vibration) | 77 | 80 | uses | Stop the vibration |
| [`vibrator_config`](#vibration) | 78 | 79 | uses | Program the alert vibrations |

## 4. Details

### <a name="map_cmd"></a>`map_cmd`

Read `[0, page]` with the page as a 32-bit integer (`92 00 d2 00 00 00 00` for page 0). The reply is `{0: {id: "name", …}}`; an empty map or nil ends the list. Keep reading pages until one adds no new command (the Nord needs several).

### <a name="onboarding_done"></a>`onboarding_done`

After a fresh pairing the watch is in setup mode: the hands keep spinning and the watch drops the link after about 5 minutes. `{onboarding_done: 1}` ends it.

On the Nord, reading `[onboarding_done, []]` returns **1** once setup is done, and writing 1 again is answered with `{error: 2}` (`INVALID_ARGUMENT`). Writing 0 is also `INVALID_ARGUMENT`, and nil is `FAULTY_MSGPACK_FORMAT`. The app reads first and only writes 1 when the reply is not 1.

### <a name="config_base"></a>`config_base`

The Nord reads `[10, 1, 0, 0]`: report interval in minutes, step counter on, two unknown fields. A watch that restarted reads the counter as 0; the app writes the same list back with field 1 set to 1, and nothing else.

### <a name="status_buildinfo"></a>`status_buildinfo`

Read with `[]`. The Nord answers `{84: "anima", 87: "20180515.01", 86: "RELEASE", 83: "15 May 16:03:18", 85: "Garbo"}`. Its `map_buildinfo` is `{83: build_date, 84: builder, 85: device_name, 86: fw_type, 87: fw_version}`. The app shows `fw_version` in Maintenance.

### <a name="status_diag"></a>`status_diag`

Read with `[]`; about 40 fields, some of them arrays, nested maps or raw bytes (MessagePack `bin`). Fields seen on the Nord, with the names from its `map_diag`: `accel_active` 88, `accel_inactive` 89, `batt_load_avg_mv` 90, `batt_vib_latest_mv` 91, `batt_vib_min_mv` 92, `battery_state` 93, `ci_integral_ever` 94, `connection_state_data` 95, `curr_conn_interval` 96, `device_address` 97 (6 bytes), `has_crashed` 98, `hw_reset_reason` 99, `max_conn_interval` 100, `max_pstorage_retries` 101, `max_stack_usage` 102, `min_conn_interval` 103, `ms_with_conn_interval` 105, `num_of_acc_irqs` 106, `num_of_accel_samples` 107, `num_of_advertisement_periods` 108, `num_of_button_presses` 110 (`[top, crown, bottom]`), `num_of_complication_uses` 111 (map per program), `num_of_conn_write` 112. The fields from 113 up are on the next `map_diag` page; the app reads all pages (`[map_diag, page]`).

### <a name="cap"></a>`cap`

Read with `[]`. A map of numbered fields. Some Apex firmware understates the map's size, so the app decodes only the first value of the reply. Fields the app uses:

| Field | Meaning |
| ---: | --- |
| 1 | Older dial list: one list of hands per dial (the Nord: `[[120, 180]]`, one dial with two hands) |
| 2 | Unknown number (the Nord: 3) |
| 4 | The watch takes hand positions from the phone (`remote_data`) |
| 17 | Six alert slots instead of three |
| 21 | Newer dial list: `[[hands], scales]` per dial; scales bits: 1 = 12 h, 2 = 24 h, 8 = 0–100, 16 = 1–31, 32 = weekdays |
| 27 | The watch has its own «phone out of range» alert |
| 37 | `datetime` takes the UTC offset as an eighth field |

The Nord reports fields 0, 3–9, 11, 12, 14–20 and 22–24 as `true`, and has no field 21, 27 or 37.

### <a name="error"></a>`error`

Event `{error: code}`. Right after connecting the watch reports its coin cell: 22 `BATTERY_OK`, 6 `BATTERY_WARNING`, 5 `BATTERY_CRITICAL`. Otherwise it reports a command that failed, right after that command:

| Code | Name | Code | Name |
| ---: | --- | ---: | --- |
| 0 | `NO_ERROR` | 12 | `ANCS_FILTER_OVERFLOW` |
| 1 | `WRONG_NUMBER_OF_ARGS` | 13 | `DISPLAY_PARTIAL_LINE_RECEIVED` |
| 2 | `INVALID_ARGUMENT` | 14 | `DISPLAY_TOO_MUCH_DATA` |
| 3 | `FAULTY_MSGPACK_FORMAT` | 15 | `DISPLAY_FEED_NOT_STARTED` |
| 4 | `TEMPORARILY_OUT_OF_MEM_TRY_AGAIN` | 16 | `DISPLAY_TRANSFER_ONGOING` |
| 5 | `BATTERY_CRITICAL` | 17 | `CALIBRATION_TIMEOUT` |
| 6 | `BATTERY_WARNING` | 18 | `CALIBRATION_INVALID_STATE` |
| 7 | `BUFFER_TOO_SMALL` | 19 | `POSTMORTEM_FLASH_FAILED` |
| 8 | `STACK_OVERFLOW` | 20 | `INTERNAL` |
| 9 | `VIBRATOR_TEMP_OUT_OF_RANGE` | 21 | `POSTMORTEM_INVALID_STATE` |
| 10 | `UNKNOWN_TESTCASE` | 22 | `BATTERY_OK` |
| 11 | `ON_STARTUP` | 23 | `UNHANDLED_COMMAND` |

The app logs every code by name (`Watch error 2 (INVALID_ARGUMENT)`).

### <a name="datetime"></a>`datetime`

`{datetime: [year, month, day, hour, minute, second, weekday]}`, weekday 0 = Monday … 6 = Sunday. When `cap` field 37 is true, an eighth field gives the UTC offset in minutes, with the sign inverted (`-60` for UTC+1). The app sends it at every connection, because a watch that restarts goes back to 12:00. After it, the Nord sends the event `{recalibrate: []}` while its hands move.

### <a name="forget_device"></a>`forget_device`

`{forget_device: 0}`. The watch forgets its pairing with this phone. Android keeps its own side of the pairing; the person has to choose Forget in Android's Bluetooth settings. The app does not send it: as with the official app, switching phones is done by hand (see the README).

### <a name="button"></a>`button`

Event `{button: [button, gesture]}`.

| Button | | Gesture | |
| ---: | --- | ---: | --- |
| 0 | Top | 1 | Single press |
| 1 | Crown | 2 | Long press (start) |
| 2 | Bottom | 3, 4, 5 | Two, three, four presses |
| | | 6, 7, 8 | One, two, three presses, then hold |
| | | 11 | Very long press (crown only, about 3 s) |
| | | 12 | Release after a long press |

A press only reaches the phone when the side buttons are in «trigger» mode (see `triggers`). On the Nord a crown press that runs the watch's own Timer (see `comp_btn`) is still reported, but the pusher presses that set the timer's minutes are not.

### <a name="triggers"></a>`triggers`

`{triggers: [0, 0]}`: the side buttons stop acting as music or camera controls and send gestures. The official app sends it before removing a function from a button.

On the Nord, reading `[triggers, []]` returns the current mode, such as `[0, 0]`, and writing `[1, 1]` is accepted and read back as `[1, 1]`. At each connection the app reads the mode and writes `[0, 0]` only when the reply is something else.

### <a name="dnd"></a>`dnd`

`{dnd: [on, start hour, start minute, end hour, end minute]}`, `on` being 1 or 0 as in the official app's traffic (`81 25 95 01 16 00 06 00` = 22:00–06:00). The app keeps the watch's own quiet hours off (`[0, 0, 0, 0, 0]`) and applies its quiet hours on the phone, with exceptions per contact. Versions up to 0.10.5 sent `true`/`false`.

### <a name="alarm"></a>`alarm`

Write `{alarm: [hour, minute, days, hour, minute, days, …]}`, the whole list at once; `[]` clears it. `days` is a bit mask: bit 1 Monday … bit 7 Sunday (`0xfe` every day, `0x3e` weekdays, `0xc0` weekend); bit 0 is unused. The official app allows 8 alarms; the firmware takes 10. The app keeps 8.

Event `{alarm: n}`: 0 ringing, 2 ring timed out (it rings again about a minute later), 3 snoozed, 4 stopped, 5 retry timed out (no more retries). The app copies snooze and stop to the phone alarm when «Stop and snooze on both» is on.

### <a name="alert_assign"></a>`alert_assign`

Which of the vibration slots each of the watch's own alerts uses. Read with `[]`: the Nord answers `{1: 3, 2: 0, 3: 0, 4: 0, 5: 0, 6: 0}` (slot → mask). Write `[mask of slot 1, mask of slot 2, mask of slot 3]`. Mask bits: 1 alarm, 2 Get moving, 4 step goal, 8 incoming calls, 16 phone out of range. A type in no slot is silent.

The app gives the alarm a slot (three buzzes) when it has none, and Get moving one buzz while it is on; it puts the out-of-range alert in slot 2 when wanted, and leaves the step goal as it is.

### <a name="alert"></a>`alert`

`{alert: n}` plays slot n (1–6), 7 confirm or 8 failure. Not used: the app sends its own patterns with `vibrator_start`.

### <a name="comp_def"></a>`comp_def`

`{comp_def: [mode of dial 0, mode of dial 1, …]}`. Modes: 0 date, 1 world time, 4 steps, 5 time, 28 weekday; 3, 10 and 36 are «remote» modes, where the hands follow `remote_data` (3 on the main dial, 10 and 36 on the small dials). The app switches the main dial to 3 for a temporary display and back to the chosen mode afterwards.

### <a name="comp_btn"></a>`comp_btn`

`{comp_btn: [button, gesture, dial, program]}` puts one of the watch's own functions on a button gesture. Programs: 0 date, 4 daily steps, 14 timer, 15 none. The app frees the crown's single press (`[1, 1, 0, 15]`) while the active profile gives it an app action, and gives the timer back (`[1, 1, 0, 14]`) otherwise, also when the press is set to the **Watch timer** action. On the Apex only dial 0 is accepted.

### <a name="timer"></a>`timer`

The watch's own timer, on the Nord only. With program 14 on the crown, a crown press sends the hands to 12 without a vibration, the top pusher adds a minute, the next crown press starts it and the hands go back to the time; at the end the watch vibrates twice and shows 12 for a second or two. A read with `[]` answered `[5, 15, 15]`; what the fields mean is not known.

### <a name="timezone"></a>`timezone`

`{timezone: [hours, minutes]}`: how far ahead of local time the world-time dial runs, wrapped into a day (New York from Lisbon in winter = `[19, 0]`).

### <a name="remote_data"></a>`remote_data`

`{remote_data: [angle, angle, …]}`: one angle in degrees per hand, two per dial in dial order (0 = 12 o'clock, 90 = 3 o'clock). The hands only follow it on a dial in a remote mode (`comp_def`). The app uses it for every temporary display (battery, timer, dice, padel score, a value) and for the dials with phone data, writing only when a hand must move.

### <a name="dice"></a>`dice`

The number of faces (2–20) of the watch's own dice. Read with `[dice, 0]`, write `{dice: n}`. The app's Dice action rolls on the phone instead and shows the result with `remote_data`.

### <a name="stepper_goto"></a>`stepper_goto`

`{stepper_goto: [hand, minute mark]}` moves one hand for about 3 seconds. Not used: `remote_data` holds the hands for as long as needed.

### <a name="recalibrate"></a>`recalibrate`, `recalibrate_move`, `recalibrate_hand`

`{recalibrate: true}` starts calibration: the hands go to where the watch thinks 12 is. Move a hand with `{recalibrate_hand: [dial, hand, steps]}` or, on watches without it (the Nord), `{recalibrate_move: [dial × 2 + hand, steps]}`; steps are ±1 or ±10. `{recalibrate: false}` ends it.

### <a name="steps"></a>`steps_target`, `steps_now`, `steps_day`

- `steps_target`: read with `[]` (the Nord: 8000), write `{steps_target: n}`. A watch that restarted reads 0; the app writes its goal back.
- `steps_now`: event `[steps, day of month]` every few minutes.
- `steps_day`: read with `[steps_day, days back]`, 0 being today. The reply is `[steps, day of month]` (sometimes four fields, the day last), or `[]` for a day the watch does not keep. The Nord keeps 5 days. The victorcrimea reference describes the argument as the day of the month; on the Nord it is the number of days back.

### <a name="stillness"></a>`stillness`

Write `{stillness: [minutes still, window, start hour, end hour]}`: the app sends `[60, 10, start, end]`, hours 0–23; `[0, 0, 0, 0]` turns it off. Event `{stillness: n}`: 2 when the watch reminds you, 1 when you moved after it, 0 when the period ends. The app shows 2 and 1 as the last action under **Buttons → Test gestures**; like every event, they are in the log.

### <a name="vibration"></a>`vibrator_start`, `vibrator_end`, `vibrator_config`

- `{vibrator_start: [on, off, on, …]}` in ms: odd length, 1 to 17 values, the first one not 0; `[0]` plays the built-in test pattern. The watch ignores long commands, so the app cuts a longer timeline into chunks of at most 17 values, 17 bytes and 1.4 s, sent on time with the fast connection interval. The Nord (firmware 20180515.01) answered `[500, 200, 500]` with `{error: 2}` (INVALID_ARGUMENT) every time while playing a lone `[500]`, so the timer's end alarm sends each long buzz as a command of its own. The exact limit is not known yet.
- `{vibrator_end: nil}` stops it (`81 4d c0`, as the official app sends it). Versions up to 0.10.5 sent 0.
- `{vibrator_config: [slot, on, off, …]}` programs slots 8, 9 and 10 (one, two, three buzzes). Normal: `[8, 50, 25, 80, 25, 35, 25, 35, 25, 40, 25, 90]`, `[9, 31, 30, 61, 30, 110, 300, 31, 30, 61, 30, 110]`, `[10, 31, 30, 190, 300, 50, 30, 90, 300, 50, 30, 90]`. Stronger: `[8, 600]`, `[9, 400, 300, 400]`, `[10, 330, 250, 330, 250, 330]`. The motor only switches on and off, so «normal» is made of short pulses.

## 5. Model references

The Device Information model number (`0x2A24`) is the watch's product reference, `A1000-` and four digits. The watch does not give its family name, so the app maps references to families with the table below and shows «Kronaby Nord» (for example) above the reference on Home. A reference not in the table shows the name the watch advertises. Only references whose retailer or kronaby.com page names the family are listed; the same family covers several sizes and straps.

| Family | References (`A1000-…`) | Sources |
| --- | --- | --- |
| Nord | 0710, 0711, 0712, 0793, 1610, 3126, 3128 | [kronaby.com A1000-0711](https://www.kronaby.com/en/shop/WatchesNord/A1000-0711), [watchia 0710](https://www.watchia.com/world/kronaby-nord-a1000-0710.html), [First Class Watches 0712](https://us.firstclasswatches.com/kronaby-38mm-nord-bluetooth-beige-leather-strap-smartwatch-a1000-0712-p-40513), [idozona 0793](https://www.idozona.hu/karorak/kronaby/kronaby-nord-unisex-okosora-a1000-0793), [klockgiganten 3126](https://www.klockgiganten.se/kronaby-nord-41mm-a1000-3126), [watchshop 3128](https://www.watchshop.com/smart-watches/unisex-kronaby-nord-41-bluetooth-hybrid-watch-a1000-3128.pdp); 1610 is the Nord this app was tested with |
| Sekel | 0556, 0657, 0658, 0714, 0715, 0719, 0720, 3122 | [kronaby.com A1000-0715](https://www.kronaby.com/US/en/shop/WatchesSekel/A1000-0715), [John Lewis 0714](https://www.johnlewis.com/kronaby-connected-a1000-0714-men's-sekel-leather-strap-smartwatch-dark-brown-silver/p3775166), [Shade Station 0719](https://www.shadestation.co.uk/designer-watches/Kronaby/A1000-0719), [Jared 0657](https://www.jared.com/en/jaredstore/kronaby-sekel-38mm-smart-hybrid-watch-a1000-0657), [Jared 0556](https://www.jared.com/en/jaredstore/kronaby-sekel-38mm-smart-hybrid-watch-a1000-0556), [Jared 3122](https://www.jared.com/en/jaredstore/kronaby-sekel-41mm-smart-hybrid-watch-a1000-3122), [First Class Watches 0658](https://firstclasswatches.co.uk/kronaby-38mm-sekel-stainless-brown-leather-strap-smartwatch-a1000-0658-p-40510), [eBay 0720](https://www.ebay.com/p/16041072323) |
| Apex | 0729, 0730, 0731, 1426, 1602, 1603, 3112 | [First Class Watches 0729](https://www.firstclasswatches.co.uk/kronaby-43mm-apex-bluetooth-brown-leather-smartwatch-a1000-0729-p-40500/), [eBay 0730](https://www.ebay.com/p/25041113063), [vertaa 0731](https://www.vertaa.fi/alykellot/misterbling_ab/kronaby_sweden_watches_mod_a1000-0731_a1000-0731_505373772/), [vertaa 1426](https://www.vertaa.fi/alykellot/misterbling_ab/kronaby_sweden_watches_mod_a1000-1426_a1000-1426_505380461/), [eBay 1602](https://www.ebay.com/itm/257880683538), [Keep the Time 1603](https://www.keepthetime.com/product/kronaby-apex-43mm-a1000-1603/), [watchia 3112](https://www.watchia.com/world/kronaby-apex-43mm-a1000-3112.html) |
| Carat | 0717, 1401, 2447 | [klockmagasinet 0717](https://www.klockmagasinet.com/kronaby-carat-a1000-0717-hybrid-smartwatch), [eBay 1401](https://www.ebay.com/p/3003772970?iid=372514662188), [klockgiganten 2447](https://www.klockgiganten.se/kronaby-carat-38mm-a1000-2447) |

Left out on purpose: A1000-1609 (a 38 mm BT002 watch whose listings do not name the family) and A1000-0577 (a bracelet, not a watch). It is not confirmed that every watch reports the same reference that is printed on its box; the Nord used here does. To add a reference, edit `WatchModels.java` and this table.

The drawn watch on Home and Buttons also follows the reference's dial, taken from the product photos on kronaby.com (`static6.festinagroup.com/product/kronaby/watches/detail/big/s<reference>_1.webp`):

| Dial | References | Layout |
| --- | --- | --- |
| Nord | 0710, 0711, 0712, 0793, 1610, 3126, 3128 | A numeral at every hour, a dot beside each, 0–100 on the flange |
| Sekel 38 mm, later Sekel 41 mm, Carat | 0556, 0657, 0658, 3123, 3125, 3759, 3777, 0717, 1400, 1401, 2447 | Thin batons, no numerals, 0–100 on the flange |
| Sekel 43 mm | 0713, 0714, 0715, 0719, 0720 | Batons, minutes on the flange, a 0–100 sub-dial at six |
| Sekel 41 mm | 3122 | Bold batons with lume plots, minutes on the flange, a sub-dial at six |
| Apex | 0729, 0730, 0731, 1426, 1602, 1603 | Numerals except six, dots, minutes on the flange, a 0–100 sub-dial at six |
| Apex | 3112 | Numerals and dots, a weekday sub-dial at nine, a 0–100 sub-dial at three |
| Diver | 3778 | A rotating diver's bezel, bold lume batons, a weekday sub-dial at nine, a 0–100 sub-dial at three |

1602 and 1603 have no photo there and take the usual Apex dial; 1610 matches the Nord used here. Other references show a generic dial with numerals at the quarters. 0713, 1400, 3123, 3125, 3759, 3777 and 3778 are product codes kronaby.com sells today (S3778/2 and so on) and are assumed, not yet seen, to report as `A1000-` and the same digits.

The settings use the same layout to name the dials the watch reports in `cap` field 21: «Small dial at 6 o'clock» rather than «Small dial 1». One sub-dial matches by count; with two, the printed scale of each reported dial (days of the week, 0–100) says which position it is. When the count or the scales do not fit the model, the dials keep their numbered names. The last reported dials are kept (`dial_faces`) so they can be named while the watch is away.

## 6. Open questions

- What `button_lock`, `disp_img`, `measure`, `stepper_delay`, `stepper_exec_predef`, `remote_data_config` and `steps_hour` take.
- The meaning of `cap` field 2 and the other boolean fields.
- Whether `{vibrator_end: nil}` stops a running vibration on the Nord (the official app sends it; not yet checked on the watch).
- The scale of `vbat` (a two-month-old cell reads about 2.44 V on a scale that does not match the cell).

Corrections and captures from other models are welcome: open an issue with the watch model, firmware (`status_buildinfo`) and the log lines.
