#!/usr/bin/env bash
# Usage: bump-version-for-seed.sh <validFrom> <validUntil>   (dates as YYYY-MM-DD)
#
# The release half of a seed refresh (seed-refresh.yml): versionCode + 1, versionName's last number
# + 1 (1.0.4 -> 1.0.5) in app/build.gradle.kts, and the changelog of the new timetables in both
# locales, three times each (check-changelogs.sh). Prints the new versionName.
set -euo pipefail
cd "$(dirname "$0")/../.."
from="$1"
until="$2"
gradle=app/build.gradle.kts
code="$(sed -n 's/^ *versionCode = \([0-9]*\)/\1/p' "$gradle")"
version="$(sed -n 's/^ *versionName = "\(.*\)"/\1/p' "$gradle")"
[[ "$code" =~ ^[0-9]+$ && "$version" =~ ^([0-9]+\.)*[0-9]+$ ]] || { echo "unexpected version '$code' / '$version'" >&2; exit 1; }
new_code=$((code + 1))
new_version="${version%.*}.$(( ${version##*.} + 1 ))"
[[ "$version" == *.* ]] || new_version=$((version + 1))
sed -i "s/^\( *versionCode = \)$code\$/\1$new_code/; s/^\( *versionName = \)\"$version\"\$/\1\"$new_version\"/" "$gradle"
grep -q "versionCode = $new_code\$" "$gradle" && grep -q "versionName = \"$new_version\"\$" "$gradle" || { echo "version not bumped" >&2; exit 1; }

fr_months=(janvier février mars avril mai juin juillet août septembre octobre novembre décembre)
en_months=(January February March April May June July August September October November December)
fr_date() { # 2026-12-01 -> 1er décembre 2026
  local y m d; IFS=- read -r y m d <<< "$1"; d=$((10#$d))
  [ "$d" = 1 ] && d=1er
  echo "$d ${fr_months[$((10#$m - 1))]} $y"
}
en_date() { # 2026-12-01 -> 1 December 2026
  local y m d; IFS=- read -r y m d <<< "$1"
  echo "$((10#$d)) ${en_months[$((10#$m - 1))]} $y"
}
fr="- Horaires du réseau mis à jour : publication Naolib valable du $(fr_date "$from") au $(fr_date "$until"), trains TER et tram-train compris"
en="- Timetables updated: the Naolib publication valid from $(en_date "$from") to $(en_date "$until"), TER and tram-train included"
for digit in 1 3 4; do
  echo "$fr" > "fastlane/metadata/android/fr-FR/changelogs/$((new_code * 10 + digit)).txt"
  echo "$en" > "fastlane/metadata/android/en-US/changelogs/$((new_code * 10 + digit)).txt"
done
echo "$new_version"
