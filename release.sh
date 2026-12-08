#!/usr/bin/env bash
# Builds the signed APK for the draft release that release-please created, uploads it and
# publishes the release.
#
#   ./release.sh             # keep the notes release-please wrote from the commits
#   ./release.sh notes.md    # replace them with a Markdown file
#
# Run it on main after merging the release PR. Needs keystore.properties and the release
# keystore at the project root, and an authenticated gh.
set -euo pipefail
cd "$(dirname "$0")"

# The certificate that signed 0.12.0 and later; installs only update with this one.
EXPECTED_CERT=4cd9de98094f93432b131a01e247749e36bff12d23ac876f82094a24cd45f0a2
APK_NAME=kronaby-unofficial.apk

fail() { echo "release: $*" >&2; exit 1; }

notes=${1:-}
[[ -z $notes || -s $notes ]] || fail "the release notes file is empty or missing: $notes"
[[ -f keystore.properties ]] || fail "keystore.properties is missing; restore it and the .jks from the backup"
command -v gh >/dev/null || fail "the GitHub CLI (gh) is not installed"

version=$(sed -n "s/^def appVersion = '\(.*\)'.*$/\1/p" app/build.gradle)
[[ -n $version ]] || fail "could not read appVersion from app/build.gradle"
tag=v$version

[[ $(git rev-parse --abbrev-ref HEAD) == main ]] || fail "switch to main first"
[[ -z $(git status --porcelain) ]] || fail "commit or stash your changes first"
git fetch --quiet --tags origin
[[ $(git rev-parse HEAD) == $(git rev-parse origin/main) ]] || fail "main is not at origin/main; pull first"
git rev-parse -q --verify "refs/tags/$tag" >/dev/null || fail "$tag has no tag yet; merge the release PR first"
[[ $(git rev-parse "$tag^{commit}") == $(git rev-parse HEAD) ]] || fail "HEAD is not $tag; check out main at the release commit"
[[ $(gh release view "$tag" --json isDraft --jq .isDraft 2>/dev/null) == true ]] \
    || fail "$tag is not a draft release; it was published already or release-please did not create it"

echo "Building $version…"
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
gh release upload "$tag" "$out/$APK_NAME"
[[ -z $notes ]] || gh release edit "$tag" --notes-file "$notes"
gh release edit "$tag" --title "Kronaby Unofficial $version" --draft=false --latest
rm -rf "$out"
