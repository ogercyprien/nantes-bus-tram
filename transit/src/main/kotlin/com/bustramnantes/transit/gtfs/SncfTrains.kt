package com.bustramnantes.transit.gtfs

import com.bustramnantes.transit.TransitNetwork
import java.io.OutputStream
import java.time.LocalDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The **trains inside Nantes Métropole** - TER and tram-train (SNCF), on which Naolib tickets are valid
 * between two stations of the métropole, and which the official Naolib planner proposes (Thouaré,
 * Mauves, Couëron, Chantenay, Pont-Rousseau, Bouaye, Vertou, the tram-train at La Chapelle, Babinière…)
 * - but absent from the Naolib GTFS.
 *
 * What the official planner shows (checked live 2026-11-10, SOURCES.md §2.5): SNCF legs on the TER
 * lines C2, C4, C42, C6, C10, C11 and P2 (`importId` `OCETrain TER-<UIC>`) and the tram-train C7
 * Nantes - Châteaubriant (`OCETramTrain-<UIC>`, reported as TRAMWAY) - regional trains, never a TGV,
 * Intercités or Ouigo. Hence the scope: every **train TER and tram-train** stop point of the SNCF GTFS
 * at one of the [STATIONS] (the 16 stations inside the métropole), coaches (`OCECar TER`) excluded.
 *
 * Source (SNCF, ODbL 1.0 - transport.data.gouv.fr dataset `horaires-sncf`, "Réseau SNCF TGV,
 * Intercités et TER"): the national GTFS [GTFS_URL] (~5.5 MB zip, 98 MB inside,
 * 82 MB of stop_times; republished daily under the same, undated name, ~6 months ahead). The older
 * `sncf/gtfs/export-ter-gtfs-last.zip` is frozen since 2025-01: don't use it.
 *
 * The national feed is far too big to append as is ([GtfsSource.appending] materialises the extra
 * feed), so [extract] first streams it down to a small GTFS (~40 KB zipped):
 *  - stops: one stop per station (TER and tram-train stop points of a station merged - Nantes has
 *    both), id `SNCF:<UIC code without the 87 country prefix>` (stable across publications), named as
 *    in [STATIONS];
 *  - trips calling at ≥ 2 of the stations, with only those calls (a ride needs both ends inside; the
 *    rider's ticket is Naolib's), headsign = the train's real terminus (SNCF's `trip_headsign` is the
 *    train number; "Ancenis Bis", a twin station, read as "Ancenis"), direction = SNCF's `direction_id` (consistent per line: checked on every line);
 *  - routes merged by short name (SNCF has several route ids per line: "K1 Orléans - Le Croisic",
 *    "K1 Orléans - Nantes - Le Croisic"), `route_short_name` "TER C4", long name "TER · Nantes ↔
 *    Ancenis" / "Tram-train · Nantes ↔ Châteaubriant" (a line whose stop points are tram-train ones),
 *    `route_type` 2 (rail - SNCF types the tram-train 0, which would make it a Naolib tram);
 *  - `calendar_dates.txt` of the kept services only (the feed has no `calendar.txt`);
 *  - `wheelchair_boarding` / `wheelchair_accessible` carried through when the feed has them - it has
 *    neither (2026-11), so the trains are unknown = not accessible to the accessible-only search.
 * "TER " is in every short name, not only where Naolib already uses the code (C2, C4, C6 and C7 are
 * Chronobus lines too): "C42" next to the Chronobus would read as one of them.
 *
 * Then folded into the Naolib feed with [GtfsSource.appending] and [SPEC]: stations numbered
 * [TransitNetwork.EXTERNAL_NUMBER_BASE] + that code (`FR_NAOLIB:StopPlace:9481002` for Nantes), so
 * never sent to SIRI (no real time: the board is the timetable). [STATIONS] names a station like the
 * Naolib stop at its door where there is one ("Gare de Couëron", "Frêne Rond", "Babinière"): within
 * 150 m, same-name StopPlaces merge into one stop in the app, whose board then lists buses and trains.
 */
object SncfTrains {
    const val GTFS_URL = "https://eu.ftp.opendatasoft.com/sncf/plandata/Export_OpenData_SNCF_GTFS_NewTripId.zip"

    /**
     * The stations inside Nantes Métropole, by UIC code -> rider-facing name. Outside it (Le Cellier,
     * Saint-Étienne-de-Montluc, Sucé-sur-Erdre, La Haie-Fouassière, Port-Saint-Père, Sainte-Pazanne…)
     * a Naolib ticket isn't valid.
     */
    val STATIONS: Map<Int, String> = linkedMapOf(
        87481002 to "Gare de Nantes",
        87481051 to "Gare de Chantenay",
        87481069 to "Gare de Basse-Indre - Saint-Herblain",
        87481804 to "Gare de Couëron",
        87481143 to "Gare de Thouaré",
        87481150 to "Gare de Mauves",
        87481036 to "Gare de Pont Rousseau",
        87481200 to "Gare de Bouaye",
        87354589 to "Gare des Pas Enchantés",
        87354597 to "Frêne Rond",
        87481408 to "Gare de Vertou",
        // Tram-train Nantes - Châteaubriant.
        87590331 to "Haluchère - Batignolles",
        87590349 to "Babinière",
        87590356 to "Erdre Active",
        87481564 to "La Chapelle Centre",
        87590364 to "La Chapelle Aulnay",
    )

    /** Station number inside the appended feed: the UIC code without its country prefix (87). */
    fun stationNumber(uic: Int): Int = uic - 87_000_000

    init {
        // The bacs use EXTERNAL_NUMBER_BASE + 900,000 and up.
        require(STATIONS.keys.all { stationNumber(it) in 1 until 900_000 })
    }

    val SPEC = AppendedFeedSpec(
        prefix = "SNCF",
        numberBase = TransitNetwork.EXTERNAL_NUMBER_BASE,
        color = "0749FF",
        textColor = "FFFFFF",
    )

    private const val TER_PREFIX = "StopPoint:OCETrain TER-"
    private const val TRAM_TRAIN_PREFIX = "StopPoint:OCETramTrain-"

    /** The UIC code of a train TER / tram-train stop point at one of the [STATIONS], else null. */
    private fun stationOf(stopId: String): Int? {
        if (!stopId.startsWith(TER_PREFIX) && !stopId.startsWith(TRAM_TRAIN_PREFIX)) return null
        return stopId.substringAfterLast('-').toIntOrNull()?.takeIf { it in STATIONS }
    }

    private class Call(val seq: Int, val uic: Int, val arrival: String, val departure: String, val tramTrain: Boolean)

    /** Counts of what [extract] kept. */
    class Stats(val trips: Int, val calls: Int, val routes: Int, val services: Int)

    /**
     * Streams the national SNCF GTFS [national] down to the small GTFS described above, written as a
     * zip to [out]. Deterministic: same input, same bytes (fixed entry times, sorted rows).
     */
    fun extract(national: GtfsSource, out: OutputStream): Stats {
        // 1. Calls at the stations (stop_times is read twice, never held).
        val calls = HashMap<String, MutableList<Call>>()
        forEach(national, "stop_times.txt") { r ->
            val trip = r.requireColumn("trip_id"); val stop = r.requireColumn("stop_id"); val seq = r.requireColumn("stop_sequence")
            val arr = r.requireColumn("arrival_time"); val dep = r.requireColumn("departure_time")
            r.forEachRow { row ->
                val uic = stationOf(row[stop]) ?: return@forEachRow
                calls.getOrPut(row[trip]) { ArrayList(4) } +=
                    Call(row[seq].toInt(), uic, row[arr].ifBlank { row[dep] }, row[dep].ifBlank { row[arr] }, row[stop].startsWith(TRAM_TRAIN_PREFIX))
            }
        }
        calls.values.removeAll { it.size < 2 }
        calls.values.forEach { it.sortBy(Call::seq) }

        // 2. The terminus of every kept trip (its headsign).
        val lastStop = HashMap<String, Pair<Int, String>>()
        forEach(national, "stop_times.txt") { r ->
            val trip = r.requireColumn("trip_id"); val stop = r.requireColumn("stop_id"); val seq = r.requireColumn("stop_sequence")
            r.forEachRow { row ->
                val id = row[trip]
                if (id !in calls) return@forEachRow
                val s = row[seq].toInt()
                val cur = lastStop[id]
                if (cur == null || s > cur.first) lastStop[id] = s to row[stop]
            }
        }
        val stopNames = HashMap<String, String>()
        val stationPositions = HashMap<Int, Pair<String, String>>()
        val stationWheelchair = HashMap<Int, String>()
        val wantedNames = lastStop.values.mapTo(HashSet()) { it.second }
        forEach(national, "stops.txt") { r ->
            val id = r.requireColumn("stop_id"); val name = r.requireColumn("stop_name")
            val lat = r.requireColumn("stop_lat"); val lon = r.requireColumn("stop_lon")
            val wheelchair = r.column("wheelchair_boarding") // absent from the SNCF feed (2026-11)
            r.forEachRow { row ->
                if (row[id] in wantedNames) stopNames[row[id]] = row[name]
                // A station is accessible only if all its kept stop points say so.
                if (wheelchair >= 0) stationOf(row[id])?.let { uic ->
                    val w = row[wheelchair]
                    stationWheelchair[uic] = if (uic !in stationWheelchair || stationWheelchair[uic] == w) w else ""
                }
                // Prefer the TER stop point's position (the tram-train one at Nantes is the same).
                stationOf(row[id])?.let { uic -> if (uic !in stationPositions || row[id].startsWith(TER_PREFIX)) stationPositions[uic] = row[lat] to row[lon] }
            }
        }

        // 3. Trips.
        class Trip(val id: String, val route: String, val service: String, val direction: String, val wheelchair: String)
        val trips = ArrayList<Trip>()
        forEach(national, "trips.txt") { r ->
            val id = r.requireColumn("trip_id"); val route = r.requireColumn("route_id")
            val service = r.requireColumn("service_id"); val dir = r.column("direction_id")
            val wheelchair = r.column("wheelchair_accessible") // absent from the SNCF feed (2026-11)
            r.forEachRow { row ->
                if (row[id] in calls) trips += Trip(row[id], row[route], row[service], if (dir >= 0) row[dir] else "", if (wheelchair >= 0) row[wheelchair] else "")
            }
        }
        trips.sortBy { it.id }

        // 4. Routes, merged by short name.
        class Route(val short: String, val long: String, val color: String, val text: String)
        val routes = HashMap<String, Route>()
        forEach(national, "routes.txt") { r ->
            val id = r.requireColumn("route_id"); val short = r.column("route_short_name"); val long = r.column("route_long_name")
            val color = r.column("route_color"); val text = r.column("route_text_color")
            r.forEachRow { row ->
                routes[row[id]] = Route(
                    if (short >= 0) row[short] else "", if (long >= 0) row[long] else "",
                    if (color >= 0) row[color] else "", if (text >= 0) row[text] else "",
                )
            }
        }
        val tripsByLine = trips.groupBy { routes.getValue(it.route).short }
        val lineRows = tripsByLine.keys.sorted().map { short ->
            val lineTrips = tripsByLine.getValue(short)
            // The SNCF route with most kept trips names and colours the line.
            val main = routes.getValue(lineTrips.groupingBy { it.route }.eachCount().maxWith(compareBy({ it.value }, { it.key })).key)
            val tramTrain = lineTrips.any { t -> calls.getValue(t.id).any(Call::tramTrain) }
            val long = (if (tramTrain) "Tram-train · " else "TER · ") + main.long.replace(Regex("\\s+-\\s+"), " ↔ ").replace(Regex("\\s+"), " ").trim()
            mapOf(
                "route_id" to short, "agency_id" to "SNCF", "route_short_name" to "TER $short", "route_long_name" to long,
                "route_type" to "2", "route_color" to main.color, "route_text_color" to main.text,
            )
        }

        // 5. Services.
        val services = trips.mapTo(HashSet()) { it.service }
        val dates = ArrayList<List<String>>()
        forEach(national, "calendar_dates.txt") { r ->
            val s = r.requireColumn("service_id"); val d = r.requireColumn("date"); val t = r.requireColumn("exception_type")
            r.forEachRow { row -> if (row[s] in services) dates += listOf(row[s], row[d], row[t]) }
        }
        dates.sortWith(compareBy({ it[0] }, { it[1] }))

        // 6. Write.
        val zip = ZipOutputStream(out)
        fun entry(name: String, header: List<String>, rows: List<List<String>>) {
            zip.putNextEntry(ZipEntry(name).apply { setTimeLocal(ZIP_TIME) })
            val sb = StringBuilder(header.joinToString(",")).append('\n')
            for (row in rows) sb.append(row.joinToString(",", transform = ::quote)).append('\n')
            zip.write(sb.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        val usedStations = calls.values.flatMapTo(sortedSetOf()) { c -> c.map(Call::uic) }
        entry("agency.txt", listOf("agency_id", "agency_name", "agency_url", "agency_timezone"), listOf(listOf("SNCF", "SNCF", "https://www.sncf.com", "Europe/Paris")))
        entry(
            "stops.txt", listOf("stop_id", "stop_name", "stop_lat", "stop_lon", "location_type", "wheelchair_boarding"),
            usedStations.map { uic ->
                listOf(stationId(uic), STATIONS.getValue(uic), stationPositions.getValue(uic).first, stationPositions.getValue(uic).second, "0", stationWheelchair[uic].orEmpty())
            },
        )
        val routeColumns = listOf("route_id", "agency_id", "route_short_name", "route_long_name", "route_type", "route_color", "route_text_color")
        entry("routes.txt", routeColumns, lineRows.map { r -> routeColumns.map { r.getValue(it) } })
        entry(
            "trips.txt", listOf("route_id", "service_id", "trip_id", "trip_headsign", "direction_id", "wheelchair_accessible"),
            trips.map { t ->
                // SNCF has a twin station "Ancenis Bis" (same place, other UIC) for some terminating trains.
                val terminus = lastStop[t.id]?.second?.let(stopNames::get).orEmpty().removeSuffix(" Bis")
                listOf(routes.getValue(t.route).short, t.service, t.id, terminus, t.direction, t.wheelchair)
            },
        )
        entry(
            "stop_times.txt", listOf("trip_id", "arrival_time", "departure_time", "stop_id", "stop_sequence"),
            trips.flatMap { t -> calls.getValue(t.id).map { c -> listOf(t.id, c.arrival, c.departure, stationId(c.uic), c.seq.toString()) } },
        )
        entry("calendar_dates.txt", listOf("service_id", "date", "exception_type"), dates)
        zip.finish()
        return Stats(trips.size, calls.values.sumOf { it.size }, lineRows.size, services.size)
    }

    private fun stationId(uic: Int) = "SNCF:${stationNumber(uic)}"

    private val ZIP_TIME = LocalDateTime.of(2000, 1, 1, 0, 0)

    private fun quote(v: String) = if (v.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + v.replace("\"", "\"\"") + "\"" else v

    private inline fun forEach(source: GtfsSource, name: String, block: (CsvReader) -> Unit) {
        val stream = source.open(name) ?: throw GtfsFormatException("SNCF feed without $name")
        stream.buffered().use { block(CsvReader.of(it)) }
    }
}
