# CLAUDE.md — Bus et Tram Nantes

Native Android replacement for the official **Naolib** app (Nantes public transport network). Goal: fast,
offline-first, better UX than the official app (which over-fetches). Package
`com.bustramnantes.app`. Kotlin + Jetpack Compose + Hilt + Room + Retrofit/kotlinx.serialization,
MapLibre for the map. Clean-ish architecture: `data/` (network/realtime/remote/Room/repositories) →
`domain/` (models, repository interfaces, use cases) → `presentation/` (Compose screens + MVVM
ViewModels, one `UiState`/`onEvent` per screen). A pure-JVM Gradle module **`:transit`** holds the
transit core (GTFS converter, packed network, RAPTOR, SIRI/GTFS-RT parsing, board composition).

## Build / test / run

```bash
./gradlew :transit:test :app:testDebugUnitTest   # JVM unit tests (fast, no device)
./gradlew :app:assembleDebug                     # -> app/build/outputs/apk/debug/app-<abi>-debug.apk (+ universal)
./gradlew :app:compileDebugKotlin                # quick type-check
./gradlew :transit:buildSeed -Posm=/path/pays-de-la-loire-YYMMDD.osm.pbf [-Pgtfs=zip] [-Pbacs=zip] [-Ptrains=zip]  # rebuild the whole seed + manifest
./gradlew :transit:verifySeed [-PseedInputs=dir]  # rebuild the seed from its archived inputs, check byte for byte
```
- **Seed = deterministic compilation of open data** (`tools/SeedBuild.kt`): OSM extract → walk graph;
  national SNCF GTFS → its trains in the métropole (`sncf_trains.zip`); GTFS + bacs zip + trains → network (footpaths on that graph); OSM → ride paths; network → line map
  (`line_map.bin`, four layouts). From scratch, nothing carried over from the previous seed, each step reading the
  previous one's file back. `transit/seed/seed-manifest.json` = inputs (name, sha256, size, source)
  + outputs; the GTFS/bacs/SNCF/OSM inputs are archived on the GitHub release `seed-<hash of inputs>`
  (upload `build/seed-inputs/` after a `buildSeed`: the portal keeps only the current GTFS). File
  names matter: the GTFS file name is the feed id, the extract's name is stored in the walk graph.
  `SeedManifestTest` checks the committed files against the manifest. The manifest also records the
  Naolib GTFS's fares (`fares`: `fare_attributes` + `fare_rules`, `verifySeed` checks them too) and
  `FaresManifestTest` checks the hard-coded prices against them (see Fares below). Without `-Pgtfs` buildSeed
  downloads the current GTFS as `<publication key>.zip` (and the SNCF GTFS as `sncf-gtfs-<feed_version>.zip`). The F-Droid recipe `scanignore`s the seed
  files, pointing at the manifest (its scanner flags them as binaries).
- **Seed refresh + release on merge (CI)**: `.github/workflows/seed-refresh.yml` runs daily;
  `:transit:seedStatus` compares the current publication key with the manifest's `feedId`; when it
  changed it rebuilds (same OSM extract unless `osm_url`), runs the tests, archives the inputs on
  `seed-<hash>` and opens a PR (labels `seed` + `release`; commits "Seed: …" + "Version x.y.z: …"
  from `.github/scripts/bump-version-for-seed.sh`; draft listing the failures when tests fail).
  `release-on-merge.yml`: a merged `release` PR -> tag `v<versionName>` on the merge commit ->
  `gh workflow run release.yml` on the tag (a tag pushed with the workflow token triggers nothing).
  Changelog check shared: `.github/scripts/check-changelogs.sh`. Actions must be pinned to full SHAs
  (repository setting).
- Android SDK is at `~/android-sdk` (`local.properties` has `sdk.dir`). Java/gradle work out of the box.
- **No emulator/device is available in this sandbox** — you cannot run the app. Verify via unit tests +
  compile, and look at screens with the **screenshot harness**: `./gradlew :app:testDebugUnitTest
  -Pscreenshots --tests '*ScreenshotTest*'` renders the stateless content composables listed in
  `app/src/test/.../screenshots/ScreenshotTest.kt` (Robolectric + Roborazzi, 390 × 844 dp, light and
  dark) to `app/build/outputs/roborazzi/*.png` (read them). Excluded from the normal test run; test
  classpath only (the release APK is unchanged). The user installs the APK for the rest (maps, motion).
- **Store / README screenshots are generated**: `scripts/update-screenshots.sh` renders `resultats`,
  `recherche`, `accueil`, `trajet` (light) into `fastlane/metadata/android/en-US/images/phoneScreenshots/1-4.png`;
  the pre-commit hook `.githooks/pre-commit` (`git config core.hooksPath .githooks`) runs it when
  staged files touch `app/src/main/{java,res}`, the harness or the build files, and stages the PNGs.
  Renders must stay **deterministic** (a byte change = a screenshot commit): `ScreenshotTest` freezes
  `Clock.System` at `SCREENSHOT_NOW` (mockk) and the time zone at Europe/Paris; samples never read the real clock.
  The sample data is **static**: `ScreenshotSamples.kt` (generated, committed: the day, the lines' real
  colours/modes, the journeys of Commerce to Haluchère at 17:30 as `planJourneys` gave them, rides within
  the hour marked real-time, `SCREENSHOT_NOW` = 17:28) is frozen from the seed by `ScreenshotSamplesGenerator`,
  run only on purpose (`SCREENSHOT_SAMPLES=1 ./gradlew :app:testDebugUnitTest --tests '*ScreenshotSamplesGenerator*'
  --rerun`), so a new timetable never changes the images. Samples read it through `SampleNetwork`; a line
  they need goes into the generator's `LINES`. Never hand-typed hex codes or invented journeys.
- Live opt-in tests: `LIVE_API=1 ./gradlew --no-daemon :app:testDebugUnitTest --tests '*Live…*' --rerun`
  (`--rerun`: env vars aren't task inputs).
- `.gitignore` excludes build/`.gradle`/`.kotlin`, `local.properties`, APKs and the `oeffi/` reference
  checkout (separate repo).

## Data sources

`SOURCES.md` is the reference for every source (endpoints, ids, rate limits, measurements). Summary:

| Data | Source | Code |
|---|---|---|
| Stops, lines, directions, served lines, timetables | **GTFS** (data.nantesmetropole.fr, Licence Ouverte), packed (~490 KB with ride paths, footpaths, bacs and trains) | `TransitNetworkRepository`, `NetworkIndex` |
| Bacs de Loire B1/B2 (not in the Naolib GTFS) | **GTFS of the Département 44** (data.loire-atlantique.fr, Licence Ouverte), appended at conversion | `:transit` `gtfs/BacsDeLoire`, `AppendedFeed` |
| Trains in the métropole: TER + tram-train (not in the Naolib GTFS) | **SNCF national GTFS** (transport.data.gouv.fr `horaires-sncf`, ODbL), cut down then appended at conversion | `:transit` `gtfs/SncfTrains`, `AppendedFeed` |
| Itineraries | **on the device**, RAPTOR over the GTFS | `LocalItineraryRepository`, `:transit` `raptor/` |
| Walking (itineraries) | **OSM** pedestrian graph of Nantes Métropole (Geofabrik extract, ODbL), packed ~1.1 MB | `:transit` `walk/`, `NetworkIndex.walkGraph` |
| Ride paths (drawing a ride) | **OSM** bus/tram/ferry/rail graphs + Naolib route relations (same extract), per stop-to-stop hop, in `network.bin` | `:transit` `RideShapes`, `tools/RideShapeBuilder` |
| Real-time departures | **Okina SIRI StopMonitoring** (keyless) | `RealtimeGateway`, `OkinaClient` |
| Provisional real-time | Okina GTFS-RT TripUpdates (own budget) | `RealtimeGateway` |
| Disruption notices | **Okina GTFS-RT Alerts** (shares the GTFS-RT budget) | `GtfsRtDisruptionRepository` |
| Map lines / labels | **our own line map** from the GTFS + OSM ride paths, bundled + rebuilt on the device | `:transit` `lines/`, `LineMapLayers` |
| Addresses | Géoplateforme | `GeocodingRepositoryImpl` |
| Journey price | hard-coded Naolib fares (valid as of 2026-07-01), checked against the GTFS `fare_attributes` by `FaresManifestTest` | `domain/util/JourneyFare.kt`, `:transit` `fares/` |

The official app's backends - plan-app APIs (board, timetables, itineraries, autocomplete) and the
Flowbird MaaS API - are **not used**: they were reverse-engineered only as references to measure the
open data against (SOURCES.md §2-3). The plan-app board has no trip ids, so it can't be joined to the
timetable. Real time = SIRI + GTFS-RT only. Since 2026-11 not even the plan-app **map tiles** are used
(the app draws its own line map). Don't add any of them.

### Static network (GTFS)
- Publication resolved through `GET data.nantesmetropole.fr/api/explore/v2.1/catalog/datasets/
  244400404_transports_commun_naolib_nantes_metropole_gtfs/records` → `fichier.id`, `fichier.url`,
  validity (`debut_de_validite`/`fin_de_validite`). ~20–26 MB zip, ~3 months. **The file id is NOT a
  change key**: the 2026-11-04 publication replaced the 2026-10-11 one under the same id (no ETag /
  Last-Modified / size either). Change key = `GtfsPublication.key` = file id + validity window
  (`TransitNetwork.feedId`, `GtfsFeed.key`). Never hard-code the URL.
- `:transit` `GtfsConverter` streams it (stop_times 583 MB / 4.6 M rows, never materialised) and
  de-duplicates: 187,896 trips → ~42.6 k unique (pattern, times) trips, ~316 patterns, ~200 service
  bitsets. `NetworkFormat` packs it (varints + deflate) to ~300 KB (~490 KB with footpaths, ride paths and the appended feeds) with shapes and the trip-id join
  table. JVM: ~7 s, < 128 MB heap. Trip ids are `FR_NAOLIB:VehicleJourney:<vj>-<serviceSuffix>`
  (always: `<serviceSuffix>` = the service id minus `FR_NAOLIB:Timetable:`), so only `vj → unique
  trip` pairs are stored; a SIRI/GTFS-RT trip id resolves via vj + the service day.
- `TransitNetworkRepository`: bundled `assets/seed/network.bin` vs the last downloaded
  `filesDir/network/<key>.bin` — **whichever is valid longest wins** (no seed version to bump).
  Refresh = daily `CacheRefreshWorker` + once-a-day app-open check: new publication key → download
  (unmetered unless the installed feed ends within 3 days) → convert on the device → write + re-read →
  atomic pointer swap (then `LineMapRepository` rebuilds the line map). Settings "Effacer" → back to seed.
  Debug builds: Settings › Débogage converts on the phone and reports time/peak heap.
- **Ids**: `Stop.id` = GTFS StopPlace id `FR_NAOLIB:StopPlace:<n>`; `Line.id` = `FR_NAOLIB:Line:<short>`;
  `Direction.code` = GTFS `direction_id` (`"0"/"1"`) = SIRI `DirectionName` `A`/`R` (791/791 visits)
  (= the official board's `directionId − 1`). Canonical direction name = most common headsign of that
  direction (same as the official app's on 158/159 directions).
- **Stop positions = GTFS positions.** (Until 2026-11 a seed-time crosswalk against the official
  map's stop list moved them onto the official positions the raster tiles were drawn against; it went
  with the tiles, along with its stale-name table and the empty search-alias hook.) GTFS is finer than
  the official list: Chanzy + Bretéché, Route de la Chapelle + Picabia, Lieu Unique + Duchesse Anne -
  Château are separate stops. The Plan tab puts its markers on its own lines.
- `NetworkFormat`: magic `NAOLNETW`, **v5** (v1 = without footpaths, v2 = without ride shapes, v3 =
  with the display-position flag and aliases per StopPlace, v4 = without the wheelchair flags - per
  quay `wheelchair_boarding`, per trip `wheelchair_accessible`; all still readable). Bump the version on any layout change: an unreadable download falls back to the seed.
- **Ride paths** (`:transit` `RideShapes`, format v3): the GTFS shapes are useless for drawing (all
  one point per stop), so every stop-to-stop **hop** has its street path from OSM, built by
  `:transit:buildSeed` (`tools/RideShapeBuilder` + `VehicleGraph`): bus graph / tram graph from the
  Geofabrik extract, routed hop by hop with the lines' OSM route relations as a guide (relation ways
  1×, others 1.6×; a gap or a line without relation is bridged by routing; straight when a stop is
  > 80 m off the graph or the path is > 2.5 × crow-fly + 300 m; Navibus and bacs follow OSM `route=ferry` ways). Keyed by **quay
  numbers** (stable across publications) and only the interior points are stored (the ends are the
  current quays). The on-device conversion **carries them over** (`RideShapes.carriedOver`): a new
  GTFS keeps every hop it shares with the previous network (and the seed's, for a download made by an
  older version - `loadBest`); a truly new hop is straight until the next seed (`buildSeed` routes
  every hop from scratch).
  `LocalItineraryRepository.rideGeometry` = `TransitNetwork.ridePath` (quays + hop paths). SOURCES.md §8.
- Served lines (`NetworkIndex.servedLines`) come from patterns and are **terminus-aware** (a direction
  the stop only ends is omitted).
- Theoretical timetables (`TheoreticalTimetableRepositoryImpl`) are computed locally per service day,
  each run with its own headsign; after-midnight runs (> 24:00) come last with `nextDay`.

### Real-time (`RealtimeGateway`, one per process)
- **Okina SIRI SM**: `POST https://api.okina.fr/gateway/sem/realtime/anshar/services?datasetId=NAOLIBORG`,
  one `StopMonitoringRequest` per **Quay**, gzip honoured. Keyless = **1 request / 30 s per IP** for all
  SIRI paths (GTFS-RT has its own budget); 429 has no Retry-After.
- Consumers ask `RealtimeBoardRepository.boards(stopIds, priority)` (best board now + registers
  interest, TTL 75 s) or `awaitRealtime(…)`. One batched SIRI request per slot covers every wanted quay
  (priority open stop > itinerary > favorites, cap 120). `RequestBudget` (31 s) persists the last
  request time in DataStore, consumes the slot before the call and re-checks after waking.
- Board per stop: fresh SIRI (≤ 65 s) → `BoardComposer.composeWithSiri` + phantom tagging (SIRI and
  timetable are joined **by trip id**, so an early bus never leaves its own slot behind); else a **cached SIRI snapshot ≤ 5 min old** (`StopBoard.stale`, shown at
  once, no phantom tagging, refreshed at the next slot); else **provisional** (GTFS-RT overlay or bare
  timetable, **never phantom-tagged** — GTFS-RT misses ~27 % of tracked vehicles).
  `StopBoard.realtimePending` = fresher data is on its way (false right after an Okina failure).
- **Network prefetch** (`RealtimeGateway.prefetchNetwork`, from `MainActivity.onStart`): every Naolib
  quay in **one** SIRI request (2,518 quays, 1.24 MB gzipped, 8–10 s, longer OkHttp timeout), at most
  every 10 min (2 min after a failure), so a stop opened next shows real time immediately. Never looped
  (1.2 MB per slot would be ~150 MB/h).
- Stop Detail states the board's real-time status (`RealtimeStatus`): "Temps réel · HH:mm" (with
  the live dot), "Temps réel de HH:mm · actualisation…" (cached, spinner), "Récupération du temps réel…"
  (spinner), "Temps réel indisponible · horaires théoriques", "Horaires théoriques" (bac only).
- **Real-time flag** (`Departure.isRealtime`) = trip listed by SIRI ∧ ≤ 50 min ahead (Sunday study:
  93.8 % agreement with the official `is_rt`, 97–99 % within 20 min). SIRI field values can't reproduce
  `is_rt`; the weekday study (§9b) confirms 50 min (93.1 %, per-line horizons 91.1 %; evening peak 93.9 % vs 94.2 %). Visits whose `DestinationRef` is one of the stop's quays are dropped (terminating trips).
  Unknown trips (newer feed) are still shown from SIRI's own fields.
- SIRI vs official board (weekday): 90–92 % of board RT entries identical within 30 s
  (Sunday 97.9 %); the rest are the same trips 30–120 s apart (re-predictions out of step).
- `Departure` carries `isRealtime`, `scheduledTime`, `tripId` (`"<trip>@<service day>"` or SIRI trip
  id), `destinationName` (short runs: Stop Detail labels the row "→ dest"),
  `source` (`SIRI | GTFS_RT | TIMETABLE`).
- **Real-time horizon & coverage (official board, 3 network sweeps at 18:00):** nothing more
  than **60 min** ahead is real-time; per line: Busway 4 ≈ 12 min, C1/C4 ≈ 25, tram 3 ≈ 30, most buses
  50–59. No real-time at all: TE2, N3, 1B, 118, 131, 137, 147.
- **Phantom buses** (`domain/util/PhantomDepartures.kt`, `tagSuspectedPhantoms`, on complete boards
  only): a theoretical departure on a line with real-time data on that board, ≤ 8 min away or
  sandwiched between RT departures of the same line+direction. Basis (official board): of 11
  Théo slots followed, 9 never went live. Shown greyed/italic, struck through, "probablement
  supprimé". Weekday SIRI study (SOURCES.md §9b): the rule tagged 7 of 46 phantoms with
  **no false alarm** (evening peak: 16 of 63, 2 false alarms = one C8 run sandwiched 20+ min ahead, in
  SIRI minutes later); every looser rule ("absent from SIRI", longer windows) flags real buses. Kept as is
  (ask before changing it).
- No live vehicle positions anywhere (GTFS-RT VP / SIRI VM empty).

### Disruptions (GTFS-RT Alerts)
- `GtfsRtDisruptionRepository` (singleton): fetch ≤ every 5 min (retry after 1 min on failure) when a
  screen calls `refreshIfStale()`, through the **shared GTFS-RT `RequestBudget`** (`@GtfsRtBudget`,
  also used by the TripUpdates overlay); raw message kept in `filesDir/realtime/alerts.pb` (offline,
  restart). `:transit` `ServiceAlerts.clean`: blank twin alerts (half the feed) folded into the titled
  one with the same periods; untargeted alerts get the lines their text names; quays -> StopPlaces.
- Relevance (`domain/util/DisruptionRelevance.kt`): shown = in force or starting within 3 days. Stop:
  "À cet arrêt" (targets a member StopPlace) + "Sur les lignes de cet arrêt" (whole-line targets of a
  served line). Line favorite: that line there/as a whole + every-line-at-this-stop. Itinerary leg:
  its line, or its boarding/alighting stop, overlapping the ride time (intermediate stops ignored).
- UI: Stop Detail boxes + dialog (HTML via `AnnotatedString.fromHtml`), amber dot on badges
  (`LineBadgeWithAlert`), one-line notice on favorite cards ("… et 2 autres"), Accueil's banner "2 perturbations sur vos
  lignes" (distinct notices of the favourites only, `favoritesDisruptions`; never the network's count)
  and its "Perturbations du réseau" link →
  `DisruptionsScreen` (`scope=mine|all`: "Mes lignes · n" = `forFavorites`, the banner's notices /
  "Tout le réseau · n" / "Par ligne" chips; "En ce moment" incident cards, "Travaux et déviations"
  compact rows, "À venir"; `Disruption.kind`, calibrated in SOURCES.md), warnings on journey cards
  and leg cards. A notice opens in a sheet (`DisruptionSheet`).
  SIRI SX is deliberately unused (same content, would spend the SIRI budget).

### Itineraries (`LocalItineraryRepository`, RAPTOR in `:transit`)
- Range RAPTOR (up to 6 options over 2 h), arrive-by = the same engine on a time-reversed timetable,
  ≤ 5 rides, service days D−1..D+1, trips and **routes** can be excluded (`excludedRoutes`: a banned
  route's patterns are never scanned); `RideOptions`: `accessibleOnly` (board/alight only at quays,
  ride only trips, the GTFS marks accessible) and `maxTransferMeters`. ~5 ms/query on the real network.
  Waiting beats a useless detour: a vehicle reachable at several of its stops is boarded where you
  can set off latest for a first ride (bus time minus the walk to it: never walk to the stop behind
  to catch the bus that passes yours), where the transfer walk is shortest after a ride (waiting at
  Commerce rather than walking 300 m to Bouffay for the same tram), and the range keeps only the journeys no other one beats on departure, arrival
  and rides together (`nonDominated`: no ride to a terminus and back while a later search just waits
  for that bus). The access walks don't enter RAPTOR's per-quay best (`best[]`): walking to a quay
  sooner than a bus gets there must not prune the bus's arrival (round 0 is never a result - the
  walk-only option is apart -, so the bus was ridden past the destination and the rest walked back:
  off the 23 at Lemoine for Tortière). In exchange the walk-only option, computed first, is passed
  as `DirectWalk`: a journey as long and with as much walking is dropped (a stop on a bus between
  two walks). `ItineraryRegressionTest` (seed network) keeps the reported cases;
  `ItinerarySweepTest` (seed network, ~20 s) plans 100 random trips (fixed seed, any day of the
  feed, a quarter arrive-by) and fails on any absurd detour: off a stop too late or on a stop too
  early when an intermediate stop is closer on foot and still in time, a line twice in a row, two
  walks in a row, a journey the walk-only option beats (64 of 550 journeys before these fixes).
  Consecutive walks are one walk section (`mergedWalk` in `toJourney`): RAPTOR reaches the
  destination from a transfer's quay too (ride, transfer walk, walk to the destination; arrive-by the
  mirror), shown as the direct street walk when shorter, the times moved by what it saves.
- Walking (real walks inside Nantes Métropole, straight lines outside): the
  **OSM walking graph** `assets/seed/walk_graph.bin` (`:transit` `walk/WalkGraph`, built by
  `:transit:buildSeed` from the **Geofabrik Pays de la Loire extract** - never the live OSM API;
  clipped to the métropole boundary relation `ref:FR:SIREN=244400404`, ways kept whole; pedestrian
  profile in `WalkGraphBuilder.isWalkable`; islands < 2 km dropped; 126 k vertices, 172 k edges,
  7,600 km, ~22 s to build). Undirected, 4 km/h on walked metres, **1 min to board** every vehicle.
  - **A, quay-to-quay** (`Footpaths`, in `network.bin` v2): street distance for
    quays ≤ 500 m crow-fly apart, kept when ≤ 650 m walked (~24.7 k directed pairs); off-graph quays
    and ≤ 50 m pairs the graph can't join keep crow-fly × 1.3. Computed by `buildSeed` and by the
    on-device conversion (the bundled graph); a network without them gets them at router build.
  - **C, points** (`LocalItineraryRepository`): an address is attached to its nearest ways
    (`snapAll`: every edge within 40 m of the closest, ≤ 6 - one nearest way alone can be a dead-end
    path behind a fence) and one Dijkstra gives every quay ≤ 1.5 km × 1.3 = 1,950 m on foot (3 km
    × 1.3 if nothing found) - chosen by the walk, not crow-fly: a crow-fly cut kept Greneraie
    (1,870 m on foot) from Sèvres but not Châtelets further on the 36 (1,622 m); a picked stop is such a point too (from its position) plus its own quays
    at 0 + their footpaths (the footpaths alone stop at 650 m: La Chapelle Centre lost Gilière's other
    side at 663 m and rode the 86 to its terminus and back). Walk-only ≤ 30 min on
    the streets. Walk legs are drawn along the street path. Outside the graph (a point > 200 m from
    any walkable way, a quay > 100 m): crow-fly × 1.3, straight line.
  - Graph vs Géoplateforme pedestrian router (40 random pairs ≤ 1.5 km): median ratio 1.02, 32/40
    within 15 % (crow-fly × 1.3: 21/40); outliers are paths present in only one of OSM / BD TOPO.
- Phantom avoidance (`PlanItineraryUseCase`): legs ≤ 60 min ahead are matched to their boarding
  stop's SIRI board **by trip id** (fallback line+direction+±90 s), tracked legs show the predicted
  time, phantom trips are **excluded and RAPTOR re-run** (≤ 2 retries; all-phantom results are kept
  and flagged). Waits ≤ 12 s per round for the shared SIRI slot - **never blocking the screen**:
  `PlanItineraryUseCase.stream` emits the timetable journeys first (`realtimeCheckPending`, the results
  screen shows a spinner + "Vérification des données temps réel…") and then the checked plan, which
  replaces them in place (an open journey stays open when its trips are still in the list). A search
  with no leg ≤ 60 min ahead emits once. Two latency helpers: the itinerary form registers the Départ's
  stop (or the stops ≤ 700 m of an address) with the SIRI scheduler as soon as it's set, for up to
  3 min, when leaving now / within the hour (`ItineraryFormViewModel.prefetchDepartureBoards`); and
  `TransitNetworkRepository` warms the walking graph, quay attachments and router 2 s after startup
  and after each new network.
- Validation vs the official planner (`LiveLocalVsPlanAppItineraryTest`, 2 × 40 random address trips,
  street walks): a journey every time the official one had one; median arrival Δ −1 / −1 min; 76/80
  within +5 min (remaining: official walks of 18–21 min to a farther stop; the one Indret trip that
  needed the bac now matches the official planner since the bacs were added).
- **Journey detail map** (`presentation/itinerary/map/`): the detail view is the journey on a map
  (`JourneyMap` on `NaolibMapView`) under a non-modal `BottomSheetScaffold` holding
  `JourneyDetailContent` (opens at half height, map pannable underneath). `journeyMapModel` (pure,
  tested) turns a `Journey` into legs (rides along their OSM path in the line colour with a white
  casing and a line badge; walks dotted grey), stops (transfers larger, tappable -> Stop Detail), a
  green start dot and a checkered arrival dot (an icon drawn at runtime: a circle layer can't carry a
  pattern) at the journey's first/last point; the camera fits it above the sheet. **Boarding /
  alighting bubbles** (`journeyBubbles`, `JourneyMapModel.bubbles`): at every ride's boarding and
  alighting **quay** (`ConcernedStop.lat/lon` = the quay's GTFS position) a callout "Montez ici [C6] vers
  direction" / "Descendez ici [C6] stop name" (compact "Montez [C6]" below z16, from z11), pushed away
  from the bubbles nearby (a transfer's two quays) and off the ride's own line; tap = Stop Detail.
  Walk legs already start/end exactly at the quays (`WalkGraph.pathTo` ends on the target's own point).
- **Journey detail content** (`JourneyDetailContent`): header "17:27 → 17:37" + "11 min · direct · 3
  min de marche", calendar and share disc buttons → `JourneyShareSheet` (text, image, calendar: one
  ride = the whole-trip event at once; with a transfer the sheet lists "Trajet complet" + one event
  per ride). Then ONE timeline (`journeyTimeline`, pure, `JourneyTimelineTest`; `JourneyTimelineView`):
  Origin (a first walk) / Board (badge + "vers …", "Temps réel" with the live dot or "Horaire
  théorique" in words, the phantom sentence, one disruption line, "3 arrêts · 8 min" expanding the
  stops, "Ensuite" pills, "Horaires") / Alight (walk "Marche 3 min · 196 m vers le nord-ouest" or
  "Correspondance · 4 min") / Destination (always last; a final ride's alighting is the destination).
  The shared image draws the same timeline expanded. Bubbles: "Montez ici" / "Descendez ici" both
  dark. Detail mode has no top bar: a floating back button over the map (`JourneyDetailScreen.kt`).
- **Results map**: the results list sits in a non-modal sheet (opens at 55 % of the screen, collapses
  to a strip showing the highlighted journey - tap it for the detail) over `ItineraryOptionsMap`.
  The sheet moves **only by its handle** (drag, or tap to toggle; an `AnchoredDraggableState`, not a
  `BottomSheetScaffold`, whose nested scroll let list flings collapse it). Journeys are grouped by
  route (`optionRoutes`: same lines between the same stops = one line on the map), rides drawn in
  their **line colours** (the lines a route takes, at a glance), walks grey; the cards carry no
  route colour (highlighted card = primary border). Routes sharing a path are
  drawn **side by side** (`OptionLanes`, after LOOM - Bast/Brosi/Storandt): bundles within one lane at
  the map's scale with the same heading, 6 dp lanes, one global lane order searched exhaustively
  (≤ 7 routes) minimising join/leave crossings then keeping routes that share most next to each
  other, offsets smoothed, tapered to 0 at the start/arrival dots, loops cut on sharp turns. Computed off the main
  thread in Web Mercator metres per half zoom level (order kept across zooms; ≤ 4,000 samples per
  route, < 30 ms on a desktop JVM). A tap picks the line **closest to the finger** among those in the
  14 dp tap box (`nearestRoute`, screen distance) - lanes are 6 dp apart, so the first feature MapLibre
  lists would always win a shared stretch. Tapping a line highlights its route (`HighlightJourney`, wider, on
  top, others faded, list scrolls to its card); opening a journey highlights it too; the highlight
  survives the real-time recheck like the open journey (`rideKey`). The highlighted route also shows
  its boarding/alighting bubbles (`OptionRoute.bubbles`; only that route's, every route's would pile up).
- Date picker / "plus tôt·plus tard" capped at `min(today+90 d, installed feed's last day)`.
- **Results header** (`ResultsHeader`, pinned above every list state, two rows): back + a from / to
  card (a row opens the search in pick mode: `ChangeEndpoint` rewrites that end under the route-arg
  keys, drops the filters, re-plans, and hands it to the form; swap button inside: `SwapEndpoints`,
  the form swaps too via `Screen.Itinerary.ITINERARY_SWAPPED_RESULT_KEY`, toggled so two swaps cancel
  out); then `‹` time chip `›` (±15 min, `timeChipLabel`; the chip opens `TravelTimeSheet` →
  `ChangeTime`, same keys as the route args, handed back to the form like a shift) and "Filtres · n"
  (`filtersChipLabel`). The list's first line, "4 itinéraires · du plus tardif au plus tôt"
  (`resultsCountLabel`, spinner while the real-time check runs), opens the "Tri" menu
  (`ItinerarySort`, display only; `LATEST_DEPARTURE` only for "Arriver à", where it is the default;
  a chosen sort is kept across shifts and dropped when the time mode changes).
- **Filters** (one "Filtres" sheet, `FiltersSheet`: mode toggle chips, line chips whose content is
  the badge, two option rows; "Voir 4 itinéraires" counts the draft live - `PreviewFilters`, 250 ms
  debounce, `PlanItineraryUseCase.timetableOnly`: never a real-time request -, "Réinitialiser" allows
  everything):
  `ItineraryFilters` (excluded `TransportMode`s + line ids) -> `planJourneys` turns them into excluded
  route indices -> RAPTOR **plans around** them (never just hides results). Passed into every search
  of `PlanItineraryUseCase.stream`, the phantom re-runs included. Modes offered = the network's modes
  (enum order; unticking bus is how "tram only" is asked, even when every result is a bus; the last
  allowed mode can't be unticked); lines offered = every line the screen's results used so far +
  the excluded ones, grouped by mode (`itineraryFilterUiState`, pure, `ItineraryFiltersTest`). A new
  `TransportMode` needs one `when` branch (`ModeLook` in `ItineraryFilterSheets.kt`). Kept across
  shifts, foreground refresh, recheck and process death (`SavedStateHandle`), **not** across
  searches (a line only means something between two places; a forgotten mode filter would silently
  degrade later searches). An empty filtered result offers "Réinitialiser les filtres".
  **Options**: "Accessible en fauteuil roulant" (`accessibleOnly`: GTFS quay `wheelchair_boarding`,
  a platform's 0 inheriting its StopPlace, and trip `wheelchair_accessible`, kept in `network.bin`
  **v5**; unknown = not accessible; a v4 network falls back to the StopPlace flag, every trip
  allowed; `AppendedFeed` carries both flags through when the appended feed has them, but the bacs
  give only `wheelchair_boarding=1` on their landings (no trip flag) and the SNCF GTFS neither, so
  bacs and trains are never used in this mode)
  and "Limiter la marche" (`lessWalking`: access radius 600 m / 1 km instead of 1.5 / 3 km,
  transfers and a picked stop's footpaths ≤ 300 m - its position takes the 600 m radius like an
  address -, walk-only ≤ 15 min).
- **One card per route** (`resultGroups`, pure, `ItineraryResultGroupsTest`): journeys with the same
  `routeKey` (as on the map) are ONE card; its representative = the earliest first ride; the
  group's other journeys **are** its "Puis" times (`TimePill`s, tap = open that journey), completed
  by the first ride's `followingDepartures` that aren't a journey of the group (same trip or minute),
  ≤ 4. "Arriver à" (`arriveBy`): the latest-departing journey stands for the group, the others are
  "Plus tôt" (latest first), no following runs, and the card says "arrivée 6 min avant l'heure
  demandée" (`arrivalMargin`). Card: times large, duration, legs with chevrons, "De Commerce ·
  direct · 3 min de marche" (`cardSummaryLine`). The map highlight outlines the card holding the journey, and scrolls to it (`groupOfJourney`).
- **Following departures**: each ride carries `followingDepartures` (3 next runs of its line from the
  boarding quay that also reach its alighting quay, `:transit` `followingRides`, ≤ 3 h ahead,
  excluded/phantom runs skipped). The real-time check overlays the boarding stop's board on them by
  trip id (`overlayFollowingDepartures`: predicted time, or phantom flag). Card: "10:35 de Commerce,
  puis 10:42, 10:51" for the first ride, merged with the card's group (above; real-time in the
  primary colour, phantoms struck through);
  each leg card in the detail: "Ensuite : …". Cards also show walk minutes beside the walk icons.
- Navibus = GTFS ferry mode (`TransportMode.FERRY`, N1/N2/N3); NC/NN/NO/NS are night buses; NA is the
  airport shuttle (Navette Aéroport, a bus with its own 10 € ticket).
- **Fares** (`domain/util/JourneyFare.kt`, `journeyFare`, pure, `JourneyFareTest`): what a journey
  costs an occasional rider (tickets, no subscription). Prices in `:transit` `fares/NaolibFares`
  (**valid as of 2026-07-01**, they change every 1 July; source
  https://naolib.fr/fr/tarifs/transports-en-commun/tickets and the yearly open dataset
  `244400404_transports-en-commun-naolib-tarifs-<date>`): Ticket 1h 1,80 €, Ticket Navette Aéroport
  10 €. Rides in boarding order: a bac is free; a ride other than NA boarding on Saturday/Sunday
  (Paris time) is free (weekday public holidays are not); a paid ride boarding < 60 min after the
  current ticket's first validation rides on it (the TER / tram-train in the métropole takes the same
  ticket), else a new ticket; NA needs the 10 € ticket, valid 1 h on the whole network, so NA inside
  a 1h ticket's hour turns that ticket into the shuttle's (10 €, not 11,80 €). The hour is checked at
  boarding (the GTFS `transfer_duration`; naolib.fr says no more). A walk has no price (null).
  UI: the card's summary line ends with the price ("De Commerce · direct · 3 min de marche · 1,80 €",
  before the arrive-by margin; the card shortens the stop name until the line fits its two lines, so
  the price is never cut), the detail's "Tarif · 1,80 €" row (`FareRow`, `fareNote` on a second line
  when unusual) opens `FareSheet` (`fareSheetModel`: each ticket and the ride it is validated on, the
  free rides and why, the short rules, a link to naolib.fr's fares). **Price check**: `buildSeed`
  records the GTFS fares in `seed-manifest.json`; `FaresManifestTest` fails when they differ from
  `NaolibFares` or when a line other than NA gets another fare, so the daily seed refresh opens a
  draft PR listing that failure when Naolib changes its prices (the GTFS may lag 1 July by a few weeks).

### Bacs de Loire (B1 Basse-Indre ↔ Indret, B2 Couëron ↔ Le Pellerin)
- Département de Loire-Atlantique, free, used by the official planner, **absent from the Naolib GTFS**.
  Call them "bac" in UI and code comments alike, with no wording note in the code:
  `TransportMode.BAC`, share text "Bac B1", long name "Bac de Loire · Basse-Indre ↔ Indret".
- Badges: boats (Navibus `FERRY` and `BAC`) get a boat outline (`BoatHullShape` in `LineBadge.kt`, bow
  on the right; `res/drawable/badge_boat_hull.xml` tinted for the Glance widget); bus = circle, tram =
  rounded rectangle.
- Source: dataset `224400028_horaires-bacs-loire-en-loire-atlantique-gtfs` on data.loire-atlantique.fr,
  one zip per year listed by `BacsDeLoire.EXPORTS_URL` (never hard-code `gtfs_bac_loire2026.zip`). 4
  stops without parent stations, `frequencies.txt` every 20 min (`exact_times=0`), calendars to 2027.
- `GtfsSource.appending(extra, spec)` folds it into the Naolib feed as the converter reads it: landings
  numbered from `TransitNetwork.EXTERNAL_NUMBER_BASE` (9,000,000; bacs 9,900,000 + n, e.g.
  `FR_NAOLIB:StopPlace:9900003` Basse-Indre), frequencies expanded (end exclusive), calendar **clipped
  to the Naolib range**, a short name Naolib already uses becomes "Bac B1". `buildSeed` fetches the current zip (or `-Pbacs`) and bundles it as `assets/seed/bacs_de_loire.zip`; the
  on-device conversion fetches it again and falls back to that copy.
- Landings are never sent to SIRI (`TransitNetwork.isExternalQuay`): a bac-only stop's board is the
  timetable (not provisional), it registers no real-time interest.

### Trains in the métropole (TER, tram-train)
- Naolib tickets are valid on SNCF trains between two stations of the métropole, and the official
  planner proposes them (SOURCES.md §2.5: TER C2/C4/C42/C6/C10/C11/P2 at Thouaré, Mauves, Couëron,
  Bouaye, Vertou…; tram-train C7 Nantes - Châteaubriant at La Chapelle, Babinière, Haluchère).
  **Absent from the Naolib GTFS.** One mode for both: `RouteMode.RAIL` (GTFS 2) → `TransportMode.TRAIN`;
  lines "TER C4" / "TER C7" (prefix always: C2/C4/C6/C7 are also Chronobus codes), long names
  "TER · Nantes ↔ Ancenis" / "Tram-train · Nantes ↔ Châteaubriant". Badge = square-cornered plate
  (`LineBadge`, widget 60 dp); filters "TER / tram-train"; share text "TER C4".
- Source: `SncfTrains.GTFS_URL` (`eu.ftp.opendatasoft.com/sncf/plandata/Export_OpenData_SNCF_GTFS_NewTripId.zip`,
  same name republished daily, ~6 months ahead; the old `export-ter-gtfs-last.zip` is frozen since 2025-01).
  5.5 MB zip, 82 MB stop_times: `SncfTrains.extract` streams it (stop_times read twice) down to a ~40 KB
  GTFS - train TER / tram-train stop points of the 16 stations in `SncfTrains.STATIONS` (UIC -> name;
  coaches, TGV, Intercités out), trips with ≥ 2 such calls and only those calls, routes merged by short
  name (SNCF reuses codes across regions and has several route ids per line), headsign = the train's
  real terminus (SNCF's is the train number), `route_type` forced to 2 (SNCF types the tram-train 0).
  Deterministic zip (seed). Then `GtfsSource.appending(…, SncfTrains.SPEC)`: stations numbered
  `EXTERNAL_NUMBER_BASE` + UIC without the "87" (`FR_NAOLIB:StopPlace:9481002` = Gare de Nantes).
- Station names copy the Naolib stop at their door where there is one ("Gare de Couëron", "Frêne Rond",
  "Babinière", "Haluchère - Batignolles"…) so same-name merging (≤ 150 m) makes one stop whose board
  lists buses and trains. Clipped trips end at the last métropole station, so a train leaving the
  métropole isn't listed there (terminating at that station, as far as the network knows).
- No accessibility data in the SNCF GTFS (no `wheelchair_*`): stations and trains are unknown = not
  accessible, so the accessible-only itinerary search never uses them (the extract would carry the
  flags through if SNCF ever published them).
- No real time (external quays, never sent to SIRI): the board is the timetable. On the device,
  conversion downloads the SNCF GTFS again and falls back to the bundled `assets/seed/sncf_trains.zip`;
  the trains' timetable is thus the one of the last Naolib conversion. A network installed by a
  version without trains is converted again once (`TransitNetworkRepository.TRAINS_MARKER`).
- Ride paths: `RideShapeBuilder`'s rail graph (`railway=rail`, no relation guide). Line map: **not
  drawn** (`LineStyle.Kind.HIDDEN`, not Naolib lines); stations keep a dot.

### Line map (Plan tab)
The Plan tab draws the network itself, from open data only. **The design and the reason for every
rule are in `transit/src/main/kotlin/com/bustramnantes/transit/lines/README.md`: read it before
changing a rule, and keep it in step with the code.**
- **`:transit` `lines/`** (after LOOM, Bast/Brosi/Storandt): `LineMapBuilder` snaps every drawn
  pattern's OSM ride path into a graph of corridors (trams first; node ranks tram > Busway/Chronobus
  > bus > station), stations (≥ 5 lines, quays spread ≥ 40 m) become one junction, clean-up rounds
  merge twins/bubbles/overlaps, cut knots and contract roundabouts; `LaneOrderer` orders lanes to
  minimise crossings; `LaneGeometry` offsets them for a draw zoom (junction curves, station dashes).
  Hops drawn: no minor variants (< 15 % of the line's busiest hop) or detours (< 50 % of the other
  way) unless they serve a stop of their own; no straight hop > 400 m (boats excepted). Trams merge
  with other lines only within 15°. Two manual adjustments: Pirmil's trams keep the west side
  (`TRAMS_WEST_HUBS`), 88 is drawn via Gare de Bouaye (`DRAWN_DETOURS`).
- **One layout per zoom, z12-z15** (merge distance = bundle widths as drawn at that zoom); z16+ use
  z15. `LineMapSet` / `LineMapFormat` (`NAOLLMAP` v1, ~190 KB): `assets/seed/line_map.bin` from
  `buildSeed`; `LineMapRepository` rebuilds it on the phone (~11 s desktop JVM for four layouts) when
  a downloaded network has none (`filesDir/linemap/<feed id>.bin`), the old one staying on screen.
  Settings › Débogage times it.
- **App**: `presentation/map/LineMapLayers` turns the layout for the camera zoom into GeoJSON
  (lanes already offset, curves, dashes, dots), regenerated off the main thread every half zoom;
  widths are stored at zoom 0 and scaled exponentially in between (like a raster). Layers: white
  casing, buses, boats dashed, one group per Busway/Chronobus line (edge `#6B2359`, body, white
  stripe, 12 % each, so a crossing line hides the stripe), trams, labels (`line-center`), station
  dashes (z14+), stop dots. Markers are ours (on the lines, near the quays); stops served only by
  undrawn lines (school runs, night lines) keep a dot at their GTFS position.
- **Checks**: `LineMapRegressionTest` (crossing budgets 267/288/347/358 at z12-z15, Pirmil, Mellinet,
  line 30, Mont Blanc, Toutes Joies, Place du Cirque, stations, Haluchère); visual comparison with
  the official tiles (dev only, images never committed): `LINEMAP_OUT=/abs/dir ./gradlew
  :transit:test --tests '*LineMapComparisonTest*' --rerun` (`LINEMAP_RANDOM=100` = the reviewed
  100-view sweep, `LINEMAP_ONLY`, `LINEMAP_DEBUG`).
- **Fonts are bundled** (`assets/glyphs/NotoSans-Bold/`, SIL OFL, Latin ranges, `asset://` glyphs
  URL, font stack `MapStyleIds.LABEL_FONT`; no space in the name, it goes into the asset path).
- The official map (plan-app raster/vector tiles, its font server, its stop list) is **not used** any
  more, not even seeded. Don't add it back.
- **Beige map backdrop**: a `BackgroundLayer` (`MapStyleIds.backgroundLayer()`, `#EFE9DD`) is added
  first (bottom of the style) so areas without loaded basemap tiles (while loading, or offline) read
  as a loading map instead of a black void. Lines/stops/labels draw on top. The OSM basemap is the
  map's only network dependency (OkHttp disk cache 50 MB via `@MapTileClient`, plus MapLibre's own
  cache); `MapLibre.setConnected(true)` is no longer called (it only served the bundled tiles).

## Offline-first design
- Everything static works with no network on a fresh install: stops, lines, served lines, timetables
  (trains included, `assets/seed/sncf_trains.zip`) and **itineraries** (with street walks, `assets/seed/walk_graph.bin`) come from the bundled
  `assets/seed/network.bin`; the map's lines, markers and labels from `assets/seed/line_map.bin` and
  the bundled glyphs. Only real-time, address search and the OSM basemap need the network.
- Stop Detail renders badges + every direction block instantly from the network (`GetCachedStopLinesUseCase`),
  then the board (provisional at first if the SIRI budget is busy) fills the times.
- Connectivity errors: `presentation/common/utils/ErrorMessages.kt` maps network exceptions to a
  friendly French message (`CONNECTIVITY_ERROR_MESSAGE`) — never surface raw `Throwable.message`.

## Room
- `AppDatabase` is at **version 7**: only `favorites`, `recent_search` and `recent_trip` (user data);
  stops/lines are never stored (they come from the network). Migrations 1→7 are all additive (v2
  `directionName`, v3 the `recent_search` table, v4 `lineTextColor`, v5 recent-search `lat`/`lon`, v6
  `legacyStopId`, v7 the `recent_trip` table), all registered in `di/DatabaseModule`. `exportSchema = false`. Never use destructive migration (favorites
  are user data).
- `FavoriteRekeyer` (startup, idempotent): a favorite whose StopPlace id a newer GTFS publication
  retired moves to a same-name StopPlace (the one serving its line/direction, else the first) and keeps
  the old id in `legacyStopId`; recent searches and the ends of recent trips are rewritten the same way.

## Stops (search / merge)
- **Search is accent-insensitive**: `normalizeForMatch` (NFD + strip marks + lowercase) on names,
  filtered in memory over a per-network index (substring). Itinerary fields share this path.
  The search compares **search texts** (`domain/util/SearchText.kt`: `searchText`, `searchNeedles`,
  used by stop search, `searchLines`' long names and `highlightRanges`): any non-letter/digit is a
  word break ("St-Jean" = "St  Jean", `’` = `'`), and the abbreviations the names use stand for their
  word, whole words only: St = Saint, Ste = Sainte, Bd/Bvd = Boulevard, Rd Pt/Rdpt = Rond-Point,
  Av, Pl, Rte. A query's last word may be half typed ("st" finds Stade and St-Jacques).
  `normalizeForMatch` itself stays as it was: it is name *equality* (merging, re-keying, directions).
- **Same-name StopPlaces ≤ 150 m apart merge into one marker** (`mergeDuplicateStops`; representative =
  most lines). `Stop.memberIds` lists every member: departures/served lines/timetables use all their
  quays, favorites on any member belong to the stop, and `getStopById` resolves member ids too. Far-apart same-name stops (two "Jean Jaurès", ~9 km) stay separate.
  `normalizeForMatch` collapses whitespace but not punctuation ("duchesse anne - chateau" ≠
  "duchesse anne-chateau").
- Search rows resolve line badges by **short name** (`linkedLines` holds short names).
- **The search screen** (`presentation/search/`, one field for stops and addresses): empty field =
  "Favoris" (favourite stops), "Récents" (≤ 5, never a favourite stop, `recentsNotFavorite`; long-press
  asks before deleting), "À proximité" (3 nearest, with distance); no catalogue dump. Typed = chips
  "Tout / Arrêts / Adresses" (reset on clear), "Arrêts" (repository order; a favourite only when its
  name matches, star disc, `SearchStopsUseCase` no longer pins them) and "Adresses" (Géoplateforme,
  ≥ 3 chars, 300 ms debounce, 5 under "Tout"; offline: "Recherche d'adresses indisponible hors
  connexion", stops stay). Matched part in bold (`highlightRanges`, accent-insensitive, mapped back to
  the name); addresses on two lines (`splitAddressLabel`: street / "44000 Nantes"). Each row has a
  tonal "Itinéraire vers ce lieu" button (the form with it as Arrivée). **Lines** too (chip "Lignes",
  ≤ 4 under "Tout", `searchLines`: short name prefix first, long names from 3 characters, trams
  first); a line opens **the line sheet** (`Screen.LineDetail`, `line/{lineId}`, a `dialog` destination
  like Stop Detail: badge + long name, its notices in force, a chip per direction, the stops of that
  direction - `NetworkIndex.lineStops`, the pattern with most trips, merged stops - each opening Stop
  Detail focused on the line and direction).
- **Pick mode** (`search?pick=DEPART|ARRIVE`, for the itinerary form): placeholder "Départ" /
  "Arrivée", "Ma position" first, no trailing buttons; the chosen place goes back as a
  `PickedEndpoint` (Parcelable) on the Itinerary entry's `SavedStateHandle`
  (`Screen.Itinerary.PICKED_ENDPOINT_KEY`, consumed in `AppNavGraph` → `ItineraryFormViewModel.onEndpointPicked`).

## Navigation
- 3 bottom-nav tabs (`BottomNavTab`): Accueil (`home`), Itinéraire (`Screen.Itinerary`, the form,
  `presentation/itineraryform/`, `ItineraryFormViewModel`), Plan (`map`). The last tab is persisted
  as `"home" / "itinerary" / "map"` (`tabNameOf`); `resolveStartTab` maps the old `"nearby"` /
  `"search"` (and a first launch) to Accueil.
- **Search is not a tab**: `Screen.Search` (`search?query=&pick=`) is a full-screen destination
  opened on top of Accueil or Plan (`NavController.openSearch`, from the read-only `SearchPill` both
  show; the Plan tab has no search of its own); Back returns there. A stop chosen in a search opened
  from Plan pops back to the same map entry (camera kept) with the stop as its preselection
  (`Screen.Map.PRESELECT_STOP_ID_KEY`) and is selected there; from elsewhere it opens the Stop Detail
  dialog. `pick` = `DEPART | ARRIVE` is the pick mode for the itinerary form.
- A stop sheet's "Départ d'ici" / "Arrivée ici" (`StopDetailEffect.NavigateToItinerary`) build a
  `Screen.Itinerary.createRoute(prefill…)` and land on the Itinéraire tab through
  `openItineraryForm` (pops to the start destination, always a fresh entry so the prefill applies).
  The results hand time shifts and swaps back on the Itinerary entry's `SavedStateHandle`
  (`Screen.Itinerary.ITINERARY_*_RESULT_KEY`, consumed in `AppNavGraph`).
- `NavController.navigateToTab` uses `popUpTo(start)` + `launchSingleTop` and **deliberately no
  saveState/restoreState** — with a single graph, cross-tab detours (map→search→stop detail)
  stack on the active tab and `restoreState` would revive them, making a tab tap look dead.
- **Two hosts for the Stop Detail sheet, one shared body** (`StopDetailSheetInner` in
  `StopDetailBottomSheet.kt`, `showMapAction` flag):
  - **Off the map** (Home/Search/Itinerary): a `dialog(...)` destination hosting a `ModalBottomSheet`
    (opens expanded). Shows the **"Voir sur la carte"** action → `NavController.showStopOnMap(stopId)`
    (`NavigationExtensions.kt`): closes the dialog, lands on a single fresh `Map` entry, hands it the
    stop id via that entry's `SavedStateHandle` (`Screen.Map.PRESELECT_STOP_ID_KEY`).
  - **On the map**: `MapScreen` hosts the sheet itself in a **non-modal `BottomSheetScaffold`** (no
    scrim → the map stays pan/zoom-interactive beneath the sheet). Tapping a stop / a search result /
    a preselect calls `selectStopOnMap` → `StopDetailViewModel.selectStop(id)` + ring + camera +
    `partialExpand()`. Tapping away from the stops unselects (ring removed, sheet hidden →
    `clearSelection()`, stops polling); dragging to `Hidden` or Back only hides it (ring persists). A stop with several markers (a StopPlace split by direction, Toutes Joies, or by
    line, Facultés; merged same-name StopPlaces) opens whole from any of them; the ring goes on the
    marker nearest the finger (`StopMarkerPick`, found again in each zoom's layout). Split by
    direction (a line boards at two markers), the directions boarding at the tapped side (its quays =
    those nearest that marker) are highlighted, listed first and named in the header, "Toutes Joies
    (direction …)" (`focusedDirections`).
    The map is full-screen (the old 0.4f "squish" was removed).
  - **Quay bubbles (where to board)**: the selected stop's boarding points are shown at their exact
    GTFS quay positions (the stop's marker sits on the drawn lines, not on the pavement: Rond-Point de
    Rennes 26 vs C2, Bretéché's C6 one way and the other, Talensac's two pavements, Pirmil's 6 quays).
    `NetworkIndex.boardingQuays` (pure, `BoardingQuay`/`QuayLine`): every member StopPlace's quays,
    terminus-aware like `servedLines` (a test checks they board exactly what the stop serves), quays
    ≤ 3 m apart merged. `MapBubbles.forQuays`: one bubble per quay, rows = lines going the same way
    ("[C4] [36] [38] vers Greneraie", ≤ 4 direction rows, then one more "+ n autres directions"), side away from the stop's
    other quays (`awayFromNeighbours`: facing quays get opposite pavements, a big stop spreads like a
    star). Camera: fits the quays above the sheet's peek, zoom clamped 15.5-18 (`cameraForQuays`), on
    each selection (the tapped side's quays for a split stop). Linked through the sheet's focus: a tap
    on a bubble (or its dot) focuses its directions (`selectStop(id, focus)`); "Où monter" (pin icon)
    in an expanded direction row, Plan tab only, focuses it and sends `StopDetailEffect.LocateOnMap` (sheet to
    its peek, camera on its quay). Focused quays' bubbles are outlined in primary (`EMPHASIS_COLOR`),
    always full, never hidden; the selected-stop ring stays orange. The camera's padding leaves room
    for the drawn bubbles on each side (`MapBubbles.paddingFor`), placed again once they are drawn.
    Bubbles go when the ring does (tap away).
- **Map bubbles** (`presentation/common/map/`, shared by the Plan tab and the itinerary maps):
  `MapBubble` (pure model: title, rows of `BubbleBadge` + label, `BubbleSide`, priority, emphasis);
  `MapBubbleIcons` draws each as a bitmap with Android `Canvas` (rounded box + tail on the side facing
  the point, badges shaped like `LineBadge`: bus pill, tram rounded rectangle, train plate, boat hull;
  `ensureAccessibleTextColor`); `MapBubbleLayers` = one GeoJSON source, a dot layer (always), a
  symbol layer whose `icon-image` steps from the compact to the full icon at a zoom (evaluated per
  integer tile zoom), `icon-anchor` = the side, `icon-allow-overlap` false + `symbol-sort-key` =
  priority (colliding bubbles hide until zoomed in, their dots stay), and an emphasised layer on top
  (overlap allowed). Added last, so line labels give way to bubbles. Icons are rendered off the main
  thread; the layers remove the ones no longer used. Symbol text would not do (no coloured badges).
- `StopDetailViewModel` is **re-targetable** (`selectStop`/`clearSelection`; `currentStopId` is a
  `var`) so the map reuses ONE instance across taps — no per-stop instance leak / no piling-up 30s
  pollers. Dialog entry points still seed it once from the `stopId` route arg. (The `lowered` route
  arg + transparent-scrim path is now dormant — kept but unused after the BottomSheetScaffold move.)
  Its selection (stop + focused directions) is written to its `SavedStateHandle`, so a Map tab killed
  in the background comes back with the sheet on the same stop (`MapScreen` then puts the ring and
  the camera back on it); a sheet left open with no stop behind it (none, or not found) is hidden.

## Favorites (Stop Detail star)
- **The sheet body** (`StopDetailSheetInner`): name (24 sp) + "Côté Perray, Jules Verne" for a split
  stop's side (`focusSubtitle`), badges, a star disc and (off the map) a map disc; "Partir d'ici" /
  "Y aller" tonal buttons; ONE disruption line (`disruptionLine`; several → a sheet); "Prochains
  départs" + status (live dot + "Temps réel · 10:59"); one 58 dp row per direction
  (`StopDirectionRow`: badge, direction, a star when a favourite follows it - `isCoveredByFavorite` -,
  next departure large, chevron; tap expands "17:43 · 5 min" lines + "Où monter" / "Horaires").
  Plan tab peek = min(380 dp, 55 % of the screen). Stop dots are small at city zoom
  (`LaneGeometry.MARKER_RADIUS`, `MapStyle`; the tap box is unchanged); the location puck is drawn
  above the markers and bubbles.
- No favorite at the stop: the star ("Mettre en favori") opens the picker (`FavoriteGranularityDialog`,
  a sheet, Add mode; line chips are badges). With some: the filled star opens `StopFavoritesDialog` (a sheet) - "Gérer les favoris à cet arrêt" (a
  row per favorite: Modifier / Retirer) + "Ajouter un favori à cet arrêt". State = `FavoriteDialog`
  (`Manage | Add | Edit`); Annuler in Add/Edit returns to the list when opened from it.
- **Modifier rewrites in place** (`UpdateFavoriteUseCase`): same id (home widgets are bound to it),
  position and `addedAt`. "Favori ajouté" has "Annuler" too (`UndoAddFavoriteClicked`, removes it silently). Retirer is immediate + snackbar "Annuler" (`restoreFavorite`, back at its
  Home position, Home's undo too). The picker's confirm never removes: an exact twin of another saved
  favorite is disabled ("Déjà dans vos favoris"); overlaps (whole stop + a line) are allowed.
- Home card menu "Modifier" (and the pencil of Accueil's edit mode) opens Stop Detail with
  `editFavoriteId` (route arg) -> editor up at once.

## Itinerary form (`presentation/itineraryform/`, the Itinéraire tab)
- From / to card: each row opens the search in pick mode, swap button inside the card. The Départ
  defaults to "Ma position" (`ItineraryEndpoint.CurrentLocation`) with the location permission and
  no prefill, resolved only on "Chercher" (none: snackbar "Position introuvable…").
- Travel time inline: `TravelTimeSelector` (`common/components`, segmented "Maintenant / Partir à /
  Arriver à", date and time buttons, `formatShortFrenchDate`), applied at once. "Chercher" right
  under it. `DepartureTimeMode` lives in `common/utils/TravelTime.kt`.
- "Trajets récents" (`RecentTripRepository`, ≤ 10 kept, 5 shown, same ends = one row, long-press
  deletes; a "Ma position" trip is never recorded, `recentTripOf`) and "Vers un favori" chips.
- Route arguments are encoded by `encodeRouteArg` (pure, same as `Uri.encode`) so route builders run
  in JVM tests.

## Accueil (`presentation/home/`)
- One list: read-only search pill (→ `openSearch`) + settings, the disruption banner, the header
  "Favoris · temps réel à HH:mm" / "· horaires théoriques" / "· hors connexion" (`favoritesHeader`,
  said once instead of per card) + "Modifier", the cards, "À proximité" (3 nearest stops, "240 m ·
  5 min à pied" = crow-fly × 1.3 at 4 km/h, `walkMinutes`), "Perturbations du réseau". Empty state
  when no favourite. No top bar.
- Cards by scope (`FavoriteCard`, rows = `DirectionDepartureRow` / `NextDepartureBlock`): line +
  direction = one row, large time; line = one row per direction (a served direction with nothing to
  come still shows); whole stop = the 4 soonest line + direction rows then "+ n autres directions".
  `GetFavoritesWithDeparturesUseCase` returns `groups` (line + direction, ≤ 4 departures each, a
  phantom can come first; `DepartureGroup` lives in `domain/util/`); the widget flattens them.
- Edit mode (`isEditMode`, "Modifier" or the card menu's "Réorganiser"): compact rows with up/down,
  pencil, delete (+ undo snackbar), "Ajouter un favori"; Back leaves it.
- Nearby: `HomeViewModel` asks `LocationProvider` on each resume (last-known fix, then current);
  without permission one row "Autoriser" (the welcome dialog still owns the first prompt). The old
  "À proximité" tab and its screen are gone.

## Conventions / gotchas
- Match surrounding code style (heavy explanatory KDoc is the norm here).
- UI text: no emoji and no arrow glyphs ("→", "↖", "🚶") - Material icons or words ("vers …",
  "jusqu'au …"); the plain-text share (`JourneyShareText.kt`) is the one exception. Content shows in
  sheets (`AppModalBottomSheet`); `AlertDialog` only for confirmations, the welcome dialog and the
  Material date/time pickers. Colours from `MaterialTheme.colorScheme` / `extendedColors`.
- Line colors: `Line.color` is stored WITHOUT `#`; `Departure.lineColor`/`ServedLine.lineColor` keep
  the `#`. `LineBadge` accepts either.
- Bash tool: control characters in commands are rejected — use a Python script file for those edits.
- **F-Droid, reproducible builds**: the release build is unsigned and must stay byte-identical across
  checkouts (verified: two paths, same sha256): `vcsInfo.include = false`, ArtProfile tasks
  disabled, no `signingConfig`. `fdroid/sign-release.sh` signs with apksigner
  `--alignment-preserved true` (without it F-Droid's apksigcopier check fails) and checks the
  certificate against `AllowedAPKSigningKeys` by hex digest only (apksigner's labels changed in
  build-tools 37; CI runners pick the newest build-tools). The fdroiddata
  recipe (`metadata/com.bustramnantes.app.yml` there) is kept outside this repository; store
  texts/images in `fastlane/metadata/`.
  Release flow in README "Releasing".
- **One APK per ABI** (libmaplibre.so is 8-11 MB per ABI, uncompressed): ABI splits make
  armeabi-v7a / arm64-v8a / x86_64 + universal (GitHub only); x86 is excluded everywhere
  (`packaging.jniLibs`). versionCode = literal base × 10 + `ABI_DIGITS` (1 / 3 / 4, universal 0),
  set in `androidComponents.onVariants` = the recipe's `VercodeOperation` (keep in sync, build
  blocks in the same order). F-Droid builds each ABI alone with `-PtargetAbi=<abi>` (gradleprops);
  verified byte-identical to the split build's APK. Changelogs: one file per real versionCode
  (`<base>1/3/4.txt`, same text), checked by the release workflow. Debug builds split too
  (`app-arm64-v8a-debug.apk` for a phone).
- Persistent env: `/etc/sandbox-persistent.sh` (never put shell completions there — breaks bash).
- **Shared map component**: `presentation/common/map/NaolibMapView` = lifecycle-forwarded `MapView` +
  base style (glyphs, beige backdrop, OSM basemap); a screen adds its own sources/layers in
  `onStyleLoaded(map, style)` (Plan tab: line map + labels + stops; itinerary maps: rides/walks).
- **MapLibre init order at startup.** `HttpRequestUtil.setOkHttpClient()` triggers MapLibre's
  `HttpRequestImpl` static init → `MapLibre.getApplicationContext()`, which throws if
  `MapLibre.getInstance()` hasn't run. `BusEtTramApplication.onCreate` therefore calls
  `MapLibre.getInstance(this)` **before** `setOkHttpClient(...)` (else instant crash on launch,
  before any screen). Any future startup code touching MapLibre HTTP must stay after that init.
- **Map labels need two things.** (1) MapLibre symbol text needs a `glyphs` source; a bare
  `Style.Builder()` has none, so ANY `SymbolLayer` text silently never renders while line/circle
  layers still work: the style starts from `MapStyleIds.baseStyleJson()` (`glyphs` = the bundled
  `asset://glyphs/...`). (2) `symbol-placement: line` places a label only where a feature is longer
  than the label spacing, which short lane pieces never are: use `SYMBOL_PLACEMENT_LINE_CENTER` (one
  label per piece, collision-thinned). Labels show at zoom ≥13, in the line colour + white halo.
- `:transit` is pure JVM: SIRI XML goes through the XmlPullParser API (Android provides it at
  runtime via `android.util.Xml`; kxml2 is only `compileOnly`/`testImplementation`). GTFS-RT uses a
  hand-written protobuf decoder (no Wire/protobuf runtime — F-Droid friendly).

## Feature state (implemented)
Map with our own drawing of the Naolib lines (side by side, from GTFS + OSM, offline) + line-number labels + stops,
and the open stop's quays with "where to board" bubbles (also at every boarding/alighting quay on the itinerary maps);
one-field search (stops, lines and addresses, opened from Accueil and Plan) with a line sheet; stop detail with all lines/directions (terminus-aware),
"Provisoire" boards and short-run labels; theoretical timetables (local); itinerary results and journey detail on a map (street-accurate ride
paths from OSM, side-by-side lanes for shared paths) with each journey's price (tickets, free weekends and bacs); favorites (stop / stop+line /
stop+line+direction) with per-departure line badges; home widget (one awaited SIRI request per refresh
for all widgets); **on-device itinerary planning** (Maintenant / Partir à / Arriver à, "Arriver plus tôt
/ plus tard" ±15 min via `domain/util/shiftItineraryTime`, handed back to the itinerary form through the
Itinerary entry's `SavedStateHandle`); journey share menu (calendar via `ACTION_INSERT`, text, full-height
PNG through the `${applicationId}.fileprovider`; texts from `JourneyShareText.kt`). TER and tram-train between the métropole's stations (timetable only). Suspected phantom
departures are flagged everywhere and near-term itineraries avoid them. Disruption notices (GTFS-RT
Alerts) on stops, favorites, itineraries and a "Perturbations" screen.
Tests (`:transit`): `GtfsConverterTest`, `RaptorTest`, `RealtimeTest`,
`RealNetworkBenchmarkTest` (seed network), `RideShapesTest`, `LineMapRegressionTest`, `LineMapFormatTest`
(opt-in renderer: `LineMapComparisonTest`). Tests (`:app`): `NetworkIndexTest`, `FavoriteRekeyerTest`,
`StopMergeTest`, `RealtimeGatewayTest`, `RequestBudgetTest`, `LocalItineraryRepositoryTest`,
`JourneyPhantomCheckTest`, `JourneyWalkTrimmingTest`, `DepartureGroupingTest`, `PhantomDeparturesTest`, `HomeFormattingTest`, `FavoriteGroupsTest`, `SearchStopsUseCaseTest`, `SearchSectionsTest`, `HighlightRangesTest`, `SplitAddressLabelTest`, `ItineraryFormViewModelTest`, `ResultsLabelsTest`, `JourneyTimelineTest`, `StopSheetModelTest`, `DisruptionKindTest`, `DisruptionsScopesTest`, `SearchLinesTest`, `TokenContrastTest`, `LineStopsTest` (seed network), `RecentTripRepositoryTest`, `ShortFrenchDateTest`, `RouteEncodingTest`,
`LiveApiShapeDecodingTest`, `ErrorMessagesTest`, `ItineraryTimeShiftTest`,
`JourneyShareTextTest`, `TimetableHourBlocksTest`, `StopDetailFavoritesTest`, `GtfsRtDisruptionRepositoryTest`,
`DisruptionRelevanceTest`, `JourneyFareTest`, `StreetWalkPlanningTest`, `ItineraryRegressionTest` + `ItinerarySweepTest` (seed network), `JourneyMapModelTest` (+ `JourneyBubblesTest`), `OptionLanesTest`, `LineMapLayersTest`,
`BoardingQuaysTest` (seed network), `MapBubblesTest`, … (`:transit` also `ServiceAlertsTest`,
`WalkGraphTest`, `BacsDeLoireTest`, `SncfTrainsTest`, `GtfsPublicationTest`, `SeedManifestTest`, `FaresManifestTest`) Live, opt-in: `LiveLocalVsPlanAppItineraryTest` (official planner as a reference only).
