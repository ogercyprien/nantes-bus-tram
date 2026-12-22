#!/usr/bin/env bash
# Renders the store screenshots (also shown in README.md) with the screenshot harness
# (app/src/test/.../screenshots/ScreenshotTest.kt, Robolectric + Roborazzi, light theme) and
# copies them to fastlane/metadata/android/en-US/images/phoneScreenshots/<n>.png.
# Run by the pre-commit hook (.githooks/pre-commit); can be run by hand.
# The renders are deterministic (frozen clock, Paris time zone), so a file only changes when the UI does.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

dest=fastlane/metadata/android/en-US/images/phoneScreenshots
renders=app/build/outputs/roborazzi
# <store position>:<ScreenshotTest method / render name>. The store lists them in file-name order.
shots=(1:resultats 2:recherche 3:accueil 4:trajet)

args=()
rerun=()
for shot in "${shots[@]}"; do
    args+=(--tests "com.bustramnantes.app.screenshots.ScreenshotTest.${shot#*:}")
    # The test task is skipped when up to date; its PNGs are not declared outputs, so render again if one is gone.
    [ -f "$renders/${shot#*:}-light.png" ] || rerun=(--rerun)
done
# Stops here (set -e) when the build or a render fails: nothing is copied.
./gradlew -q :app:testDebugUnitTest -Pscreenshots "${args[@]}" "${rerun[@]}"

mkdir -p "$dest"
for shot in "${shots[@]}"; do
    cp "$renders/${shot#*:}-light.png" "$dest/${shot%%:*}.png"
done
# Earlier phone captures (1.jpg …) would be listed alongside the PNGs.
rm -f "$dest"/*.jpg "$dest"/*.jpeg
