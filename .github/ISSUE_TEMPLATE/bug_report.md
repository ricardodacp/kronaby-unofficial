---
name: Bug report
about: Something does not work with your watch or the app
---

**What happened, and what did you expect?**

**Steps to reproduce**

1.

**Your setup**

- Watch model and reference (for example Nord A1000-1610):
- Firmware (Settings → Maintenance → Watch commands, next to the entry):
- Phone and Android version:
- App version (bottom of Settings):

**Diagnostic report**

Attach the report from **Settings → Maintenance → Share diagnostic report**, shared right after the problem happens. It holds the app, phone and watch details and the app's recent log, with Bluetooth addresses hidden. With adb, `adb logcat -s ChronabyLink ChronabyService ChronabyAutomation ChronabyCrown ChronabyDials` gives the same log. Remove anything you consider private before posting.
