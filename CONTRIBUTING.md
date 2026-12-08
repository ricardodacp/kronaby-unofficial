# Contributing

Thanks for your interest in improving **kronaby-unofficial**! This document describes how to build the app and how changes flow from an idea to a release. [docs/architecture.md](docs/architecture.md) explains how the code is organised.

## Building

Install JDK 17 or later and the Android SDK with platform 36 and Build Tools 36.0.0 or later. Set `ANDROID_HOME` to the SDK or create `local.properties` with `sdk.dir=/path/to/the/sdk`. The first build downloads Gradle and the build dependencies.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

On Windows, use `gradlew.bat`, or open the project in Android Studio and choose **Run**. The APK ends up in `app/build/outputs/apk/debug/app-debug.apk`. To install over USB with debugging on, use `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

Released APKs are signed with the project's release key, which is not in the repository. Your own builds use your debug key, so Android asks you to uninstall the released app before installing one of them. Uninstalling deletes the local data; if Google backup is on, Android restores it when you reinstall with the same signature.

To sign with your own key, put a `keystore.properties` at the project root with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`; `./gradlew :app:assembleRelease` then writes a signed `app/build/outputs/apk/release/app-release.apk`, and debug builds use the same key. Both files are ignored by Git.

## Testing

- `./gradlew :app:testDebugUnitTest` runs the JVM unit tests in `app/src/test`. Add or update tests with every behaviour change.
- `./gradlew :app:lintDebug` runs Android Lint. Warnings are errors; `app/lint-baseline.xml` lists the warnings accepted so far. Fix new ones instead of adding them to the baseline.
- Bluetooth behaviour needs a real watch. Describe in the pull request which watch, firmware and Android version you tested on, and attach the relevant log lines (see the [user guide](docs/user-guide.md#watch-commands-and-diagnostics)).

## Translations

English strings are in `app/src/main/res/values/strings*.xml`. Translations use the matching `values-pt`, `values-es`, `values-fr`, `values-de`, `values-sv` and `values-ja` directories. Every new string goes into each of them; `TranslationsTest` checks resource coverage and format arguments for each offered language.

To add a language, declare its BCP 47 tag in `app/src/main/res/xml/locales_config.xml` and provide its localized resources. The app and Android settings use that same list. Debug builds also include `en-XA` for text expansion and `ar-XB` for right-to-left layout testing.

## Workflow (GitHub Flow)

1. Open (or pick) an issue describing the change.
2. Create a branch from an up-to-date `main`:

   ```sh
   git switch main && git pull
   git switch -c <type>/<short-description>   # e.g. feat/world-time-dial, fix/42-alarm-not-sent
   ```

3. Commit using [Conventional Commits](https://www.conventionalcommits.org/).
4. Push the branch and open a pull request into `main`, filling in the PR template.
5. Wait for CI to pass, then **squash-merge**. The branch is deleted automatically.

Direct pushes to `main` are not allowed. Pull requests run the unit tests, lint, the build, a secret scan, a repository policy check and a check of the PR title on GitHub Actions.

## Branch names

`<type>/<short-kebab-description>` where `type` is one of
`feat`, `fix`, `docs`, `style`, `refactor`, `perf`, `test`, `build`, `ci`, `chore`, `revert`.
An issue number may follow the type: `fix/42-alarm-not-sent`.

## Commit messages and PR titles

```text
<type>(<optional scope>): <imperative summary>

<optional body: what and why>

<optional footer: BREAKING CHANGE: ..., Closes #123>
```

Examples:

- `feat(dials): show the UV index on a dial`
- `fix(alarms): keep the mirrored phone alarm after a reconnection`
- `feat(automation)!: rename the SHOW broadcast extras`

The PR title becomes the squash commit on `main`, so it must follow the same format.

## Versioning and releases

This project follows [Semantic Versioning](https://semver.org/) and releases are automated
with [release-please](https://github.com/googleapis/release-please):

| Commit type                         | Version bump while in 0.x | From 1.0.0 |
| ----------------------------------- | ------------------------- | ---------- |
| `fix`, `perf`                       | PATCH                     | PATCH      |
| `feat`                              | MINOR                     | MINOR      |
| `!` or `BREAKING CHANGE:` footer    | MINOR                     | MAJOR      |
| `docs`, `chore`, `ci`, `test`, ...  | none                      | none       |

release-please keeps a **release PR** open with the next version and the generated
`CHANGELOG.md`. Merging that PR raises the version in `app/build.gradle` (`versionCode` follows
`versionName`), creates the `vX.Y.Z` tag and a draft GitHub Release. The maintainer then runs
`./release.sh` (or `./release.sh notes.md` to replace the generated notes) from any branch.
The script checks out the release tag in a temporary worktree under `build/`, so commits merged
after the release PR neither block it nor end up in the APK. There it runs the tests and lint,
builds the release APK and checks that it carries the release certificate, then uploads
`kronaby-unofficial.apk` to the draft and publishes it; the signing key never leaves the
maintainer's machine ([ADR 0002](docs/adr/0002-sign-releases-locally.md)).
`RELEASE_DRY_RUN=1 ./release.sh` builds and checks the APK without publishing anything.
Never edit versions or the changelog by hand.

## Code style

- Code, comments, documentation and the default strings in `values/` are written in English.
- Comments explain *why*; public APIs are documented.
- Significant decisions get an [ADR](docs/adr/) in the same pull request.
- Update the [user guide](docs/user-guide.md) when a feature or a screen changes, and the [protocol notes](docs/protocol.md) when you learn something about the watch.

## Privacy and secrets

Never commit secrets, keystores, `keystore.properties`, `local.properties`, personal data or AI
assistant files. Logs from `adb logcat` and the diagnostic report can hold notification text and
phone numbers: remove them before attaching a log to an issue. Secret scanning runs on every push and PR.
