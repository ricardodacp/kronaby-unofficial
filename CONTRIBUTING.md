# Contributing

Thanks for your interest in improving **kronaby-unofficial**! This document describes how changes flow
from an idea to a release.

## Workflow (GitHub Flow)

1. Open (or pick) an issue describing the change.
2. Create a branch from an up-to-date `main`:

   ```sh
   git switch main && git pull
   git switch -c <type>/<short-description>   # e.g. feat/user-login, fix/42-crash-on-save
   ```

3. Commit using [Conventional Commits](https://www.conventionalcommits.org/).
4. Push the branch and open a pull request into `main`, filling in the PR template.
5. Wait for CI to pass, then **squash-merge**. The branch is deleted automatically.

Direct pushes to `main` are not allowed.

## Branch names

`<type>/<short-kebab-description>` where `type` is one of
`feat`, `fix`, `docs`, `style`, `refactor`, `perf`, `test`, `build`, `ci`, `chore`, `revert`.
An issue number may follow the type: `fix/42-null-pointer`.

## Commit messages and PR titles

```text
<type>(<optional scope>): <imperative summary>

<optional body: what and why>

<optional footer: BREAKING CHANGE: ..., Closes #123>
```

Examples:

- `feat(auth): add password reset flow`
- `fix: handle empty configuration file`
- `feat!: drop support for Node 22`

The PR title becomes the squash commit on `main`, so it must follow the same format.

## Versioning and releases

This project follows [Semantic Versioning](https://semver.org/) and releases are automated
with [release-please](https://github.com/googleapis/release-please):

| Commit type                         | Version bump |
| ----------------------------------- | ------------ |
| `fix`, `perf`                       | PATCH        |
| `feat`                              | MINOR        |
| `!` or `BREAKING CHANGE:` footer    | MAJOR        |
| `docs`, `chore`, `ci`, `test`, ...  | none         |

release-please keeps a **release PR** open with the next version and the generated
`CHANGELOG.md`. Merging that PR raises the version in `app/build.gradle`, creates the `vX.Y.Z`
tag and a draft GitHub Release. The maintainer then runs `./release.sh` to build the signed APK,
attach it and publish the release; the signing key never leaves the maintainer's machine.
Never edit versions or the changelog by hand.

## Code style

- Code, comments, documentation and the default strings in `values/` are written in English.
- Comments explain *why*; public APIs are documented.
- Every new string goes into each `values-*` translation; `TranslationsTest` checks this.
- Lint treats warnings as errors. `app/lint-baseline.xml` lists the warnings accepted so far;
  fix new ones instead of adding them to the baseline.
- Run the same checks as CI before pushing:

  ```sh
  ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
  ```

## Privacy and secrets

Never commit secrets, keystores, `keystore.properties`, `local.properties`, personal data or AI
assistant files. Logs from `adb logcat` can hold notification text and phone numbers: remove them
before attaching a log to an issue. Secret scanning runs on every push and PR.
