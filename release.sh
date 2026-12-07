#!/usr/bin/env bash
# Builds, checks and publishes a signed release of Kronaby Unofficial on GitHub.
#
#   ./release.sh notes.md    # release notes from a Markdown file
#
# The version comes from app/build.gradle: raise versionCode and versionName and commit that first.
# Needs keystore.properties and the release keystore at the project root, and an authenticated gh.
set -euo pipefail
cd "$(dirname "$0")"

# The certificate that signed 0.12.0 and later; installs only update with this one.
EXPECTED_CERT=4cd9de98094f93432b131a01e247749e36bff12d23ac876f82094a24cd45f0a2
APK_NAME=kronaby-unofficial.apk

fail() { echo "release: $*" >&2; exit 1; }

notes=${1:-}
[[ -n $notes && -s $notes ]] || fail "give a non-empty release notes file: ./release.sh notes.md"
[[ -f keystore.properties ]] || fail "keystore.properties is missing; restore it and the .jks from the backup"
command -v gh >/dev/null || fail "the GitHub CLI (gh) is not installed"

version=$(sed -n "s/^ *versionName = '\(.*\)'$/\1/p" app/build.gradle)
code=$(sed -n 's/^ *versionCode = \([0-9]*\)$/\1/p' app/build.gradle)
[[ -n $version && -n $code ]] || fail "could not read versionName and versionCode from app/build.gradle"
tag=v$version

[[ $(git rev-parse --abbrev-ref HEAD) == main ]] || fail "switch to main first"
[[ -z $(git status --porcelain) ]] || fail "commit or stash your changes first"
git fetch --quiet --tags origin
[[ $(git rev-list --count HEAD..origin/main) == 0 ]] || fail "main is behind origin/main; pull first"
if git rev-parse -q --verify "refs/tags/$tag" >/dev/null || gh release view "$tag" >/dev/null 2>&1; then
    fail "$tag already exists; raise versionName and versionCode in app/build.gradle"
fi
last=$(git describe --tags --abbrev=0 2>/dev/null || true)
if [[ -n $last ]] && [[ -z $(git diff --name-only "$last" HEAD -- app) ]]; then
    fail "nothing in app/ changed since $last"
fi

echo "Building $version ($code)…"
./gradlew --quiet :app:testDebugUnitTest :app:lintDebug :app:assembleRelease

apk=app/build/outputs/apk/release/app-release.apk
sdk=${ANDROID_HOME:-$(sed -n 's/^sdk.dir=//p' local.properties 2>/dev/null)}
apksigner=$(ls -d "$sdk"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -1)
[[ -x $apksigner ]] || fail "apksigner not found under $sdk/build-tools"
cert=$("$apksigner" verify --print-certs "$apk" 2>/dev/null | sed -n 's/^Signer #1 certificate SHA-256 digest: //p')
[[ $cert == "$EXPECTED_CERT" ]] || fail "the APK is not signed with the release key (got ${cert:-no signature})"

out=$(mktemp -d)
cp "$apk" "$out/$APK_NAME"

echo "Publishing $tag…"
git tag "$tag"
git push origin main "$tag"
gh release create "$tag" "$out/$APK_NAME" --title "Kronaby Unofficial $version" --notes-file "$notes"
rm -rf "$out"
