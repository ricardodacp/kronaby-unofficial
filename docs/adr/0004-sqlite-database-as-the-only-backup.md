# 4. The SQLite database is the only file in the backup

- Status: accepted
- Date: 2026-12-08 (records a decision made before 0.12)

## Context

Users reinstall the app (for example to try a debug build) or move to a new phone, and expect their profiles, alerts and step history to come back. Android's automatic backup copies app files to Google Drive, but the app also keeps state that must not come back: the command map of each watch (read again at connection, and wrong after a firmware update) and pending restores that only make sense for the link that wrote them. The screens and the service read settings from SharedPreferences, which is fast and observable.

## Decision

- Keep every setting in the `pulso` SharedPreferences for the code to read, and mirror each change into the `settings` table of `pulso.db`. Keep the step history and goals in the same database.
- Include only `pulso.db` in cloud backup and device transfer (`res/xml/device_transfer.xml`); leave out the preferences, the watch command cache and the pending restores.
- After a restore, refill the preferences from the database before any screen or service runs (`PulsoApp`).
- Turn off write-ahead logging so the database is one complete file whenever Android copies it.

## Consequences

- A reinstall or a new phone gets settings and activity back, without stale watch state.
- Every setting is written twice; the mirror must cover each key, which `PulsoDatabase` does through a preference listener.
- Android stops the app to make the backup, so the watch link drops briefly once a day; the service reconnects by itself.
