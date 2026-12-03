#!/usr/bin/env bash
# Checks the changelogs of the version in app/build.gradle.kts and prints its versionName.
#
# F-Droid matches a changelog to each APK by its real versionCode (base * 10 + ABI digit,
# ABI_DIGITS in app/build.gradle.kts), so every release needs the same text three times, in each
# locale. Used by release.yml (before building) and release-on-merge.yml (before tagging).
set -euo pipefail
cd "$(dirname "$0")/../.."
code="$(sed -n 's/^ *versionCode = \([0-9]*\)/\1/p' app/build.gradle.kts)"
version="$(sed -n 's/^ *versionName = "\(.*\)"/\1/p' app/build.gradle.kts)"
[ -n "$code" ] && [ -n "$version" ] || { echo "::error::No versionCode / versionName in app/build.gradle.kts" >&2; exit 1; }
for locale in fr-FR en-US; do
  dir="fastlane/metadata/android/$locale/changelogs"
  for digit in 1 3 4; do
    f="$dir/$((code * 10 + digit)).txt"
    if [ ! -f "$f" ]; then
      echo "::error::Missing $f (one changelog per ABI versionCode)" >&2
      exit 1
    fi
    if ! cmp -s "$f" "$dir/$((code * 10 + 3)).txt"; then
      echo "::error::$f differs from $dir/$((code * 10 + 3)).txt" >&2
      exit 1
    fi
  done
done
echo "$version"
