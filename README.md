# Bus et Tram Nantes

A native Android alternative to the official Naolib app (Nantes public transport network), built
for speed, offline use and UX quality: favorites-driven live departures, unified stop / address /
itinerary search, itineraries shown on a map (street-accurate, options side by side), a full network
map, a home-screen widget and disruption notices. Built on **open
data**: the whole timetable (GTFS) ships with the app and refreshes itself daily, itineraries are
computed on the phone, and real-time departures come from the open Okina SIRI feed - everything
works offline except real time and address search.

- **Package name**: `com.bustramnantes.app`
- **Platform**: Android, native Kotlin, min SDK 26 (Android 8.0), target SDK 35
- **Architecture**: Clean Architecture (`data` / `domain` / `presentation`) + MVVM, Jetpack Compose,
  Hilt, Room, MapLibre
- **Language**: English in code, French in all UI strings

## Screenshots

<table>
  <tr>
    <td align="center"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="200" alt="Favorites with live departures and disruption notices"><br>Favorites</td>
    <td align="center"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="200" alt="Search for stops, lines and addresses with line badges"><br>Search</td>
    <td align="center"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="200" alt="Itinerary results, one card per route with the next runs"><br>Itineraries</td>
    <td align="center"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="200" alt="Journey detail timeline with real-time status"><br>Journey detail</td>
  </tr>
</table>

These are rendered from the screenshot harness (`ScreenshotTest`, no map) from static sample data frozen from the real network
(`ScreenshotSamplesGenerator`, run on demand, so a new timetable doesn't change them) by
`scripts/update-screenshots.sh`, which the pre-commit hook runs when a commit touches the UI. Enable
it once per clone with `git config core.hooksPath .githooks`; skip it once with
`SKIP_SCREENSHOTS=1 git commit …`.

## Data sources

| What | Source |
|---|---|
| Stops, lines, timetables, itineraries | Nantes Métropole open-data GTFS (Licence Ouverte), bundled as `assets/seed/network.bin` and refreshed on the device |
| Real-time departures | Okina SIRI StopMonitoring (keyless, 1 request / 30 s), GTFS-RT TripUpdates while a SIRI slot is pending |
| Disruption notices | Okina GTFS-RT Alerts (keyless, shares the GTFS-RT budget) |
| Bacs de Loire (B1, B2) | Département de Loire-Atlantique GTFS (Licence Ouverte), appended to the network |
| Trains in the métropole (TER, tram-train) | SNCF national GTFS (ODbL), cut down to the trains between the métropole's 16 stations and appended to the network |
| Walking paths in itineraries | OpenStreetMap pedestrian graph of Nantes Métropole (Geofabrik extract, ODbL), bundled as `assets/seed/walk_graph.bin` |
| Ride paths on itinerary maps | OpenStreetMap bus/tram/rail ways and Naolib route relations (same extract, ODbL), one street path per stop-to-stop hop, stored in `network.bin` |
| Map line drawing / labels | Our own line map, drawn from the GTFS and the OSM ride paths (lines side by side, LOOM-style), bundled as `assets/seed/line_map.bin` and rebuilt on the device after a GTFS refresh; labels in Noto Sans (SIL OFL), bundled |
| Addresses | Géoplateforme (geopf.fr) |
| Journey price | Naolib fares (naolib.fr, valid as of 2026-07-01), checked against the GTFS `fare_attributes.txt` by `FaresManifestTest` |
| Basemap | OpenStreetMap |

`SOURCES.md` documents every source in detail (endpoints, ids, limits, measurements).

## Module layout

```
transit/                - pure-JVM core: GTFS converter, packed network format, RAPTOR router,
                          OSM walking graph, OSM ride paths, line map (`lines/`, see its README),
                          SIRI/GTFS-RT parsing, departure-board composition (+ `buildSeed` /
                          `verifySeed` tasks)
app/src/main/java/com/bustramnantes/app/
├── data/
│   ├── local/          - Room (favorites, recent searches) + AppPreferencesDataStore
│   ├── network/        - TransitNetworkRepository (seed / downloaded GTFS network), NetworkIndex,
│   │                     LineMapRepository (the Plan tab's line map)
│   ├── realtime/       - RealtimeGateway (shared SIRI budget, boards per stop), disruptions
│   ├── remote/         - Okina client, open-data records API, Géoplateforme geocoding
│   └── repository/     - Repository implementations binding domain interfaces to data sources
├── domain/
│   ├── model/          - Stop, Line, Departure, Journey, Favorite, Disruption, …
│   ├── repository/     - Repository interfaces (the fixed data-layer contract)
│   ├── usecase/        - One class per action (favorites, search, itinerary, stop timetable)
│   └── util/           - Pure rules: phantom departures, disruption relevance, text matching, …
├── presentation/
│   ├── home/           - Home dashboard (favorites + live departures)
│   ├── search/         - Unified stop / address / itinerary search
│   ├── stop/           - Stop Detail bottom sheet
│   ├── timetable/      - Theoretical timetables
│   ├── map/            - Full-screen Naolib network map (MapLibre)
│   ├── nearby/         - Stops around the user
│   ├── itinerary/      - Itinerary results and step-by-step detail, both on a map; sharing
│   ├── disruptions/    - Network-wide disruption list
│   ├── settings/       - Theme / data / favorites / about
│   └── common/         - Theme, shared components, shared map view, navigation graph (`Screen`, `AppNavGraph`)
├── widget/             - Glance home-screen widget + its configuration Activity
├── worker/             - WorkManager background tasks (daily network refresh, widget refresh)
├── BusEtTramApplication.kt - Hilt root; schedules background work, MapLibre setup
└── MainActivity.kt         - Single-activity host; resolves launch tab, hosts theme/nav/bottom bar
```

## Building

```bash
./gradlew :app:assembleDebug                     # -> app/build/outputs/apk/debug/app-<abi>-debug.apk (+ universal)
./gradlew :transit:test :app:testDebugUnitTest   # JVM unit tests
./gradlew :transit:buildSeed -Posm=/path/pays-de-la-loire-YYMMDD.osm.pbf [-Pgtfs=zip] [-Pbacs=zip]  # rebuild the seed + manifest
./gradlew :transit:verifySeed                    # rebuild the seed from its archived inputs, check byte for byte
```

The bundled seed (`app/src/main/assets/seed/`: timetable `network.bin`, OSM walking graph
`walk_graph.bin`, bacs GTFS `bacs_de_loire.zip`, trains extract `sncf_trains.zip`, line map `line_map.bin`) is compiled from open data by `buildSeed`, from
scratch and deterministically. `transit/seed/seed-manifest.json` records every input (sha256, size,
source, licence) and every output; the inputs themselves are archived on the GitHub release it names
(`seed-<hash of the inputs>`), since the GTFS portal keeps only the current publication and
Geofabrik's dated extracts don't stay online. After a `buildSeed`, upload the files it lists from
`build/seed-inputs/` to that release (names unchanged) and commit the seed with its manifest -
`SeedManifestTest` fails when the committed files and the manifest disagree.

**Seed refresh.** `.github/workflows/seed-refresh.yml` does all of this every day when Naolib has
published a new GTFS (`./gradlew -q :transit:seedStatus` compares the publication key with the
seed's): it rebuilds the seed on the current seed's OSM extract (or the dated Geofabrik extract
given as `osm_url` when started by hand), runs the unit tests, archives the inputs on the new
`seed-<hash>` release and opens a pull request labelled `seed` and `release` with two commits, the
seed and the version bump with its changelogs. Merging it releases the app (below). Failing tests
open it as a draft listing them: a new publication can break a test written against the old one;
fix them on its branch, then mark it ready. Nothing is done while a `seed` pull request is open.

No API keys or `local.properties` secrets are required beyond `sdk.dir`: every network call is to a
public, keyless endpoint.

Live, opt-in tests hit the real services:
`LIVE_API=1 ./gradlew --no-daemon :app:testDebugUnitTest --tests '*Live*' --rerun`.

## Releasing (GitHub + F-Droid)

The release build is unsigned and reproducible: F-Droid rebuilds each tag, checks that its build is
byte-identical to the APK attached to the GitHub release and publishes that APK, signed with our key
(the fdroiddata recipe, `metadata/com.bustramnantes.app.yml` in fdroiddata, is kept outside this
repository).

**One APK per ABI.** The map engine's native code (`libmaplibre.so`, 8-11 MB per ABI, stored
uncompressed) is most of the APK, so the release build makes one APK per ABI plus a universal one:

| APK | For | versionCode | Size |
|---|---|---|---|
| `app-arm64-v8a-release.apk` | nearly every phone (64-bit ARM) | `versionCode * 10 + 3` | ~21 MB |
| `app-armeabi-v7a-release.apk` | older 32-bit phones | `versionCode * 10 + 1` | ~18 MB |
| `app-x86_64-release.apk` | emulators, Chromebooks | `versionCode * 10 + 4` | ~22 MB |
| `app-universal-release.apk` | anyone unsure (GitHub only) | `versionCode * 10` | ~41 MB |

x86 (32-bit) is not shipped. F-Droid has one build block per ABI (`gradleprops: targetAbi=<abi>`,
which builds that ABI alone - byte-identical to the split build's APK) and installs the highest
versionCode a device accepts, hence arm64-v8a > armeabi-v7a. The digits are `ABI_DIGITS` in
`app/build.gradle.kts` and `VercodeOperation` in the recipe: change both together.

**On merge.** A pull request labelled `release` (a seed refresh's are) is released when it is
merged: it carries the version bump and the changelogs (step 1), and
`.github/workflows/release-on-merge.yml` checks them, tags the merge commit `v<versionName>` (an
existing tag fails it: bump the version) and starts `release.yml` on that tag (step 3).

**By tag**, for changes committed straight to master:

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`, add the changelog as
   `fastlane/metadata/android/{en-US,fr-FR}/changelogs/<versionCode * 10 + n>.txt` for n = 1, 3
   and 4 (the same text three times: F-Droid matches a changelog to each APK by its own
   versionCode; the workflow checks they exist and match), commit.
2. Tag `v<versionName>` and push the commit and the tag.
3. `.github/workflows/release.yml` runs the tests, builds and signs the four APKs
   (`fdroid/sign-release.sh`, key from the repository secrets) and publishes the GitHub release
   with them and the changelog. F-Droid picks the tag up on its own.
   Its actions are pinned to commit SHAs with [ratchet](https://github.com/sethvargo/ratchet)
   (`ratchet lint` / `ratchet upgrade .github/workflows/*.yml`; the binary is not committed), as are
   every workflow's: the repository accepts only actions pinned to a full commit SHA.

By hand instead: `KEYSTORE=/path/release.jks KEY_ALIAS=release fdroid/sign-release.sh`, then attach
the four `app/build/outputs/apk/release/app-*-release.apk` it lists to the release under those
exact names (each F-Droid build block's `binary:` points at one).

## Not built (yet)

- Live vehicle positions: the upstream feeds (GTFS-RT VehiclePositions, SIRI VM) are empty.
- Departure alerts / notifications, a map line-filter panel.
