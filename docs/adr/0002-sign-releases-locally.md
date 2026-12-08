# 2. Sign releases locally, version them with release-please

- Status: accepted
- Date: 2026-12-08

## Context

Android only installs an update over an existing app when both carry the same signing
certificate. Losing or leaking the release key would strand every installed copy. Until 0.12.4
the version was raised by hand in `app/build.gradle` and `release.sh` created the tag and release.

## Decision

- release-please opens the release PR from Conventional Commits, raises `appVersion` in
  `app/build.gradle`, writes `CHANGELOG.md` and creates the tag and a **draft** release.
- `versionCode` is derived from the version (`major * 10000 + minor * 100 + patch`), so it
  can never drift from `versionName` and always grows.
- The release key stays on the maintainer's machine, never in GitHub secrets. `release.sh`
  builds and signs the APK locally from the release tag (in a temporary worktree, so later
  commits on `main` do not matter), checks its certificate, attaches it to the draft and
  publishes it.

## Consequences

- A release needs one manual step after merging the release PR.
- `minor` and `patch` must stay below 100 for `versionCode` to keep growing.
- The jump from `versionCode` 48 to 1204 at 0.12.4 is a one-off and harmless: Android only
  requires that it grows.
