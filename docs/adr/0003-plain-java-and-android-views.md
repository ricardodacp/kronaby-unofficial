# 3. Plain Java and Android views, without runtime dependencies

- Status: accepted
- Date: 2026-12-08 (records a decision made in the first versions)

## Context

The app talks to a watch over Bluetooth LE, runs actions on the phone and shows a handful of settings screens. It is distributed as a signed APK outside an app store, maintained by one person, and handles notification text, contacts and call numbers. Kotlin, Jetpack Compose, AndroidX and third-party libraries would add build complexity, APK size and supply-chain exposure, and each dependency needs updates over time.

## Decision

- Write the app in Java 17 against the Android SDK only, with no runtime dependencies. Test-only libraries (JUnit, org.json for the JVM) are allowed.
- Build the UI in code from plain Android views, with a small component layer (`PulseUi`, `SettingsUi`) instead of a UI toolkit.
- Implement the small pieces a library would give by hand when they are well defined: MessagePack encoding, the MQTT client, SQLite access through `SQLiteOpenHelper`.

## Consequences

- The APK is small, builds fast and has no third-party code to audit or update; Dependabot only follows Gradle and GitHub Actions.
- Screens take more code than with Compose, and `MainActivity` is large. Larger screens move to their own classes (`AlertsScreen`, `DialSettingsScreen`, `ActivityDashboard`).
- Hand-written protocol code needs its own tests (`MessagePackTest`, `WatchProtocolTest`).
