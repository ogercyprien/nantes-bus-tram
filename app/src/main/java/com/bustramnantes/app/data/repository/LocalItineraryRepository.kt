package com.bustramnantes.app.data.repository

import com.bustramnantes.app.data.network.NetworkIndex
import com.bustramnantes.app.data.network.TransitNetworkRepository
import com.bustramnantes.app.domain.model.ConcernedStop
import com.bustramnantes.app.domain.model.DataResult
import com.bustramnantes.app.domain.model.FollowingDeparture
import com.bustramnantes.app.domain.model.ItineraryFilters
import com.bustramnantes.app.domain.model.ItineraryTimePreference
import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.app.domain.model.PathLink
import com.bustramnantes.app.domain.model.TimeSourceType
import com.bustramnantes.app.domain.repository.ItineraryRepository
import com.bustramnantes.transit.followingRides
import com.bustramnantes.transit.haversineMeters
import com.bustramnantes.transit.ridePath
import com.bustramnantes.transit.serviceDayStart
import com.bustramnantes.transit.raptor.AccessPoint
import com.bustramnantes.transit.raptor.RaptorJourney
import com.bustramnantes.transit.raptor.RaptorLeg
import com.bustramnantes.transit.raptor.RideOptions
import com.bustramnantes.transit.raptor.TripInstance
import com.bustramnantes.transit.realtime.BoardComposer
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.toJavaLocalDateTime

/**
 * On-device itinerary planning: RAPTOR ([com.bustramnantes.transit.raptor.RaptorRouter]) over the
 * GTFS network - offline, no server involved. Checked against the official planner with a live
 * comparison (`LiveLocalVsPlanAppItineraryTest`).
 *
 * - **Walking**: inside Nantes Métropole, walks follow the streets of the bundled OSM walking graph
 *   ([NetworkIndex.walkGraph]) - so a stop across the Loire or the railway isn't "next door" - at 4 km/h, plus a minute to board; outside it (or when a point is
 *   > 200 m from any walkable way) crow-fly × 1.3 and a straight line.
 * - **Access/egress**: every quay within [ACCESS_RADIUS_M] crow-fly of the point, costed by a street
 *   search from it (≤ radius × 1.3 walked) - widened to [ACCESS_RADIUS_WIDE_M] when that finds no
 *   journey (the nearest quays can belong to a line not running then); a picked stop adds its own
 *   quays at no walk and the quays they reach on foot (the precomputed quay-to-quay walks, ≤ 650 m).
 * - **Walk-only** option when the two points are within [WALK_ONLY_MAX_SECONDS] on foot.
 * - Up to [MAX_JOURNEYS] options over the next two hours (range RAPTOR); "Arriver à" searches back.
 * - **Filters** ([ItineraryFilters]): the excluded modes' and lines' routes are never boarded;
 *   `accessibleOnly` boards/alights at accessible quays on accessible vehicles only; `lessWalking`
 *   shrinks the access radius ([LESS_WALKING_ACCESS_RADIUS_M]), the walking transfers
 *   ([LESS_WALKING_TRANSFER_M]) and the walk-only option ([LESS_WALKING_ONLY_MAX_SECONDS]).
 * - Each ride carries its [FOLLOWING_DEPARTURES] next runs doing the same ride
 *   ([JourneySection.Transit.followingDepartures]).
 */
@Singleton
class LocalItineraryRepository @Inject constructor(
    private val networkRepository: TransitNetworkRepository,
) : ItineraryRepository {

    override suspend fun searchJourneys(
        fromLabel: String,
        fromLat: Double,
        fromLon: Double,
        toLabel: String,
        toLat: Double,
        toLon: Double,
        timePreference: ItineraryTimePreference,
        fromStopId: String?,
        toStopId: String?,
        excludedTripIds: Set<String>,
        filters: ItineraryFilters,
    ): DataResult<List<Journey>> = withContext(Dispatchers.Default) {
        runCatching {
            val index = networkRepository.index()
            planJourneys(index, fromLat, fromLon, toLat, toLon, timePreference, fromStopId, toStopId, excludedTripIds, filters)
        }.toDataResult()
    }

    companion object {
        const val MAX_JOURNEYS = 6
        const val ACCESS_RADIUS_M = 1500.0
        const val ACCESS_RADIUS_WIDE_M = 3000.0
        const val STOP_ACCESS_RADIUS_M = 500.0
        const val WALK_ONLY_MAX_SECONDS = 30 * 60
        /** "Limiter la marche": access/egress radius (crow-fly), then the wider retry. */
        const val LESS_WALKING_ACCESS_RADIUS_M = 600.0
        const val LESS_WALKING_ACCESS_RADIUS_WIDE_M = 1000.0
        /** "Limiter la marche": longest walk between two rides (also from a picked stop's quays). */
        const val LESS_WALKING_TRANSFER_M = 300
        const val LESS_WALKING_ONLY_MAX_SECONDS = 15 * 60
        /** Next runs listed per ride ("puis à 10:42, 10:51, 11:00"). */
        const val FOLLOWING_DEPARTURES = 3
    }
}

/**
 * The planning itself, pure over a [NetworkIndex] (unit-tested on the mini fixture). [now] is used
 * for [ItineraryTimePreference.Now].
 */
internal fun planJourneys(
    index: NetworkIndex,
    fromLat: Double,
    fromLon: Double,
    toLat: Double,
    toLon: Double,
    timePreference: ItineraryTimePreference,
    fromStopId: String? = null,
    toStopId: String? = null,
    excludedTripIds: Set<String> = emptySet(),
    filters: ItineraryFilters = ItineraryFilters(),
    now: Instant = Clock.System.now(),
): List<Journey> {
    val network = index.network
    val zone = ZoneId.of(network.timezone)
    val router = index.router
    val excluded = excludedTripIds.mapNotNull(::parseTripInstance).toSet()
    // Route i is index.lines[i] (bacs already carry their own mode there).
    val excludedRoutes = if (!filters.isActive) emptySet() else {
        index.lines.indices.filterTo(HashSet()) { !filters.allows(index.lines[it].id, index.lines[it].mode) }
    }

    val options = RideOptions(
        accessibleOnly = filters.accessibleOnly,
        maxTransferMeters = if (filters.lessWalking) LocalItineraryRepository.LESS_WALKING_TRANSFER_M else Int.MAX_VALUE,
    )

    fun search(radius: Double): List<RaptorJourney> {
        val access = accessPoints(index, fromLat, fromLon, fromStopId, radius, options.maxTransferMeters)
        val egress = accessPoints(index, toLat, toLon, toStopId, radius, options.maxTransferMeters)
        return when (timePreference) {
            ItineraryTimePreference.Now ->
                router.departAfter(access, egress, now.epochSeconds, LocalItineraryRepository.MAX_JOURNEYS, excluded = excluded, excludedRoutes = excludedRoutes, options = options)
            is ItineraryTimePreference.DepartAt ->
                router.departAfter(access, egress, timePreference.dateTime.toJavaLocalDateTime().atZone(zone).toEpochSecond(), LocalItineraryRepository.MAX_JOURNEYS, excluded = excluded, excludedRoutes = excludedRoutes, options = options)
            is ItineraryTimePreference.ArriveBy ->
                router.arriveBy(access, egress, timePreference.dateTime.toJavaLocalDateTime().atZone(zone).toEpochSecond(), LocalItineraryRepository.MAX_JOURNEYS, excluded = excluded, excludedRoutes = excludedRoutes, options = options)
        }
    }
    val raptor = if (filters.lessWalking) {
        search(LocalItineraryRepository.LESS_WALKING_ACCESS_RADIUS_M)
            .ifEmpty { search(LocalItineraryRepository.LESS_WALKING_ACCESS_RADIUS_WIDE_M) }
    } else {
        search(LocalItineraryRepository.ACCESS_RADIUS_M)
            .ifEmpty { search(LocalItineraryRepository.ACCESS_RADIUS_WIDE_M) }
    }
    val journeys = raptor.map { toJourney(index, it, fromLat, fromLon, toLat, toLon, excluded, filters.accessibleOnly) }.toMutableList()

    // Walk-only option for short distances (the official planner offered one too): along the streets
    // when both points are on the walking graph, else crow-fly.
    val walkOnlyMax = if (filters.lessWalking) LocalItineraryRepository.LESS_WALKING_ONLY_MAX_SECONDS else LocalItineraryRepository.WALK_ONLY_MAX_SECONDS
    val maxWalkMeters = walkOnlyMax * router.walk.speedMetersPerSecond
    val crow = haversineMeters(fromLat, fromLon, toLat, toLon)
    val street = if (crow <= maxWalkMeters) index.streetWalk(fromLat, fromLon, toLat, toLon, maxWalkMeters) else null
    val onGraph = index.walkGraph?.let { g -> g.snap(fromLat, fromLon) != null && g.snap(toLat, toLon) != null } == true
    val walkSeconds = when {
        street != null -> router.walk.walkedSeconds(street.meters)
        onGraph -> Int.MAX_VALUE // both on the streets, but further apart on foot than the walk-only limit
        else -> router.walk.seconds(crow)
    }
    val sameStop = fromStopId != null && fromStopId == toStopId
    if (walkSeconds <= walkOnlyMax && !sameStop) {
        val anchor = when (timePreference) {
            ItineraryTimePreference.Now -> now
            is ItineraryTimePreference.DepartAt -> Instant.fromEpochSeconds(timePreference.dateTime.toJavaLocalDateTime().atZone(zone).toEpochSecond())
            is ItineraryTimePreference.ArriveBy -> Instant.fromEpochSeconds(timePreference.dateTime.toJavaLocalDateTime().atZone(zone).toEpochSecond() - walkSeconds)
        }
        val walk = walking(
            street?.path ?: straight(fromLat, fromLon, toLat, toLon),
            walkSeconds,
            street?.meters?.toInt() ?: router.walk.walkMeters(crow),
        )
        journeys += Journey(listOf(walk), walkSeconds, anchor, Instant.fromEpochSeconds(anchor.epochSeconds + walkSeconds), 0)
    }
    return journeys
}

/**
 * The quays a search starts (or ends) at. Around the point, every quay the streets reach within
 * [radius] ([streetAccess], crow-fly off the walking graph). A picked stop adds its own quays at no
 * walk and the quays they reach by the precomputed quay-to-quay walks (≤ [maxStopWalkMeters]): those
 * start from each quay, finer than the stop's one point on a big stop. The radius matters for a stop
 * too: the quay-to-quay walks stop at 650 m, which left Gilière's quays towards Bout des Pavés
 * (663 m) out of La Chapelle Centre's reach - a station with no train then - so the only way to
 * them was the 86 to its terminus and back.
 */
private fun accessPoints(index: NetworkIndex, lat: Double, lon: Double, stopId: String?, radius: Double, maxStopWalkMeters: Int): List<AccessPoint> {
    val around = streetAccess(index, lat, lon, radius) ?: index.router.quaysNear(lat, lon, radius)
    val own = stopId?.let(index::quays)?.takeIf { it.isNotEmpty() } ?: return around
    return cheapestPerQuay(own.map { AccessPoint(it, 0, 0) } + stopFootpaths(index, own, maxStopWalkMeters) + around)
}

/** The quays [own] quays reach by the precomputed quay-to-quay walks of ≤ [maxMeters], at the shortest. */
private fun stopFootpaths(index: NetworkIndex, own: IntArray, maxMeters: Int): List<AccessPoint> {
    val router = index.router
    val footpaths = router.footpaths
    val best = HashMap<Int, Int>()
    for (q in own) for (i in footpaths.of(q)) {
        val to = footpaths.to[i]
        if (to in own || footpaths.meters[i] > maxMeters) continue
        if (footpaths.meters[i] < (best[to] ?: Int.MAX_VALUE)) best[to] = footpaths.meters[i]
    }
    return best.map { (q, m) -> AccessPoint(q, router.walk.walkedSeconds(m.toDouble()), m) }
}

/** One access point per quay, the shortest walk, in first-seen order. */
private fun cheapestPerQuay(points: List<AccessPoint>): List<AccessPoint> =
    points.groupBy { it.quay }.map { (_, same) -> same.minBy { it.walkSeconds } }

/**
 * Quays within [radius] crow-fly of a point, costed by one street search from it; null when the point
 * is off the walking graph. A quay off the graph (outside the métropole) keeps its crow-fly cost; one
 * the streets don't reach within radius × 1.3 is left out (across the river, behind the railway).
 */
private fun streetAccess(index: NetworkIndex, lat: Double, lon: Double, radius: Double): List<AccessPoint>? {
    val graph = index.walkGraph ?: return null
    val origin = graph.snapAll(lat, lon).ifEmpty { return null }
    val router = index.router
    val network = index.network
    val search = graph.search(origin, radius * router.walk.detourFactor)
    val snaps = index.quaySnaps
    return (0 until network.quayCount).mapNotNull { q ->
        val crow = haversineMeters(lat, lon, network.quayLat[q], network.quayLon[q])
        if (crow > radius) return@mapNotNull null
        val snap = snaps[q].ifEmpty { return@mapNotNull AccessPoint(q, router.walk.seconds(crow), router.walk.walkMeters(crow)) }
        val walked = search.distanceTo(snap) ?: return@mapNotNull null
        AccessPoint(q, router.walk.walkedSeconds(walked), walked.toInt())
    }
}

/** `"<trip>@<yyyy-MM-dd>"` -> [TripInstance]. */
private fun parseTripInstance(key: String): TripInstance? {
    val at = key.indexOf('@')
    if (at < 0) return null
    val trip = key.substring(0, at).toIntOrNull() ?: return null
    val day = runCatching { LocalDate.parse(key.substring(at + 1)) }.getOrNull() ?: return null
    return TripInstance(trip, day)
}

private fun toJourney(
    index: NetworkIndex,
    j: RaptorJourney,
    fromLat: Double,
    fromLon: Double,
    toLat: Double,
    toLon: Double,
    excluded: Set<TripInstance>,
    accessibleOnly: Boolean,
): Journey {
    val network = index.network
    val sections = ArrayList<JourneySection>()
    for (leg in j.legs) {
        when (leg) {
            is RaptorLeg.Access -> if (leg.toEpochSecond > leg.fromEpochSecond) {
                sections += walking(
                    walkPath(index, fromLat, fromLon, network.quayLat[leg.quay], network.quayLon[leg.quay], leg.meters),
                    (leg.toEpochSecond - leg.fromEpochSecond).toInt(), leg.meters,
                )
            }
            is RaptorLeg.Egress -> if (leg.toEpochSecond > leg.fromEpochSecond) {
                sections += walking(
                    walkPath(index, network.quayLat[leg.quay], network.quayLon[leg.quay], toLat, toLon, leg.meters),
                    (leg.toEpochSecond - leg.fromEpochSecond).toInt(), leg.meters,
                )
            }
            is RaptorLeg.Transfer -> sections += walking(
                walkPath(index, network.quayLat[leg.fromQuay], network.quayLon[leg.fromQuay], network.quayLat[leg.toQuay], network.quayLon[leg.toQuay], leg.meters),
                (leg.toEpochSecond - leg.fromEpochSecond).toInt(), leg.meters,
            )
            is RaptorLeg.Ride -> sections += ride(index, leg, excluded, accessibleOnly)
        }
    }
    val departure = Instant.fromEpochSeconds(j.departureEpochSecond)
    val arrival = Instant.fromEpochSeconds(j.arrivalEpochSecond)
    return Journey(
        sections = sections,
        totalDurationSeconds = (j.arrivalEpochSecond - j.departureEpochSecond).toInt(),
        departureTime = departure,
        arrivalTime = arrival,
        transferCount = j.transfers,
    )
}

private fun ride(index: NetworkIndex, leg: RaptorLeg.Ride, excluded: Set<TripInstance>, accessibleOnly: Boolean): JourneySection.Transit {
    val network = index.network
    val trip = leg.trip.trip
    val pattern = network.patterns[leg.pattern]
    val line = index.lines[pattern.route]
    val serviceStart = network.serviceDayStart(leg.trip.serviceDay)
    val stops = (leg.boardPosition..leg.alightPosition).map { pos ->
        val quay = pattern.quays[pos]
        val sp = network.stopPlaces[network.quayStopPlace[quay]]
        ConcernedStop(
            stopId = index.stop(sp.id)?.id ?: sp.id,
            name = sp.name,
            lat = network.quayLat[quay],
            lon = network.quayLon[quay],
            departureTime = Instant.fromEpochSeconds(serviceStart + network.departureAt(trip, pos)),
        )
    }
    val headsign = network.headsigns[network.tripHeadsign[trip]]
    return JourneySection.Transit(
        lineId = line.id,
        lineNumber = line.shortName,
        lineColor = line.color,
        lineTextColor = line.textColor,
        transportMode = line.mode,
        directionName = headsign.ifBlank { line.directions.firstOrNull { it.code == pattern.directionId.toString() }?.name.orEmpty() },
        concernedStops = stops,
        tripGeometryWkt = rideGeometry(index, leg),
        timeSourceType = TimeSourceType.THEORICAL,
        departureTime = Instant.fromEpochSeconds(leg.fromEpochSecond),
        arrivalTime = Instant.fromEpochSeconds(leg.toEpochSecond),
        directionId = pattern.directionId + 1,
        boardingStopId = stops.first().stopId,
        scheduledDepartureTime = Instant.fromEpochSeconds(leg.fromEpochSecond),
        tripId = BoardComposer.tripKey(trip, leg.trip.serviceDay),
        followingDepartures = followingDepartures(index, leg, excluded, accessibleOnly),
    )
}

/**
 * The next [LocalItineraryRepository.FOLLOWING_DEPARTURES] runs of the ride's line from its boarding
 * quay that also reach its alighting quay, after the ride's own bus (excluded runs - suspected
 * phantoms - left out; only accessible vehicles when [accessibleOnly]). Timetable times; the real-time
 * check overlays the board's.
 */
private fun followingDepartures(index: NetworkIndex, leg: RaptorLeg.Ride, excluded: Set<TripInstance>, accessibleOnly: Boolean): List<FollowingDeparture> {
    val network = index.network
    val pattern = network.patterns[leg.pattern]
    val skip = excluded.mapTo(HashSet()) { it.trip to it.serviceDay } + (leg.trip.trip to leg.trip.serviceDay)
    return network.followingRides(
        route = pattern.route,
        fromQuay = pattern.quays[leg.boardPosition],
        toQuay = pattern.quays[leg.alightPosition],
        afterEpochSecond = leg.fromEpochSecond,
        count = LocalItineraryRepository.FOLLOWING_DEPARTURES,
        excluded = skip,
        accessibleOnly = accessibleOnly,
    ).map { FollowingDeparture(Instant.fromEpochSeconds(it.departureEpochSecond), BoardComposer.tripKey(it.trip, it.serviceDay)) }
}

/**
 * The ride's path: the street path of each stop-to-stop hop from the boarding to the alighting quay
 * ([com.bustramnantes.transit.RideShapes], from OSM), or a straight line for a hop without one (ferries,
 * a hop newer than the shapes). The GTFS shapes are not used: Naolib's are one point per stop.
 */
private fun rideGeometry(index: NetworkIndex, leg: RaptorLeg.Ride): String {
    val network = index.network
    val path = network.ridePath(network.patterns[leg.pattern], leg.boardPosition, leg.alightPosition)
    return lineString(path.map { it[0] to it[1] })
}

/**
 * A walk leg's geometry: the street path when both ends are on the walking graph (searched a little
 * beyond the leg's own [meters] so the same path is found), else the straight line.
 */
private fun walkPath(index: NetworkIndex, lat1: Double, lon1: Double, lat2: Double, lon2: Double, meters: Int): List<DoubleArray> =
    index.streetWalk(lat1, lon1, lat2, lon2, meters * 1.2 + 100)?.path ?: straight(lat1, lon1, lat2, lon2)

private fun straight(lat1: Double, lon1: Double, lat2: Double, lon2: Double) = listOf(doubleArrayOf(lat1, lon1), doubleArrayOf(lat2, lon2))

/** A walking section along [path] (lat, lon pairs); its compass hint is the overall start -> end bearing. */
private fun walking(path: List<DoubleArray>, seconds: Int, meters: Int) = JourneySection.Walking(
    pathLinks = listOf(PathLink(lineString(path.map { it[0] to it[1] }))),
    magneticDirection = bearing(path.first()[0], path.first()[1], path.last()[0], path.last()[1]),
    durationSeconds = seconds,
    distanceMeters = meters,
)

/** WKT `LINESTRING (lon lat, …)` from (lat, lon) pairs. */
private fun lineString(points: List<Pair<Double, Double>>): String =
    points.joinToString(prefix = "LINESTRING (", postfix = ")") { (lat, lon) -> "$lon $lat" }

/** Initial compass bearing (degrees, 0 = north) from point 1 to point 2. */
private fun bearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val p1 = Math.toRadians(lat1)
    val p2 = Math.toRadians(lat2)
    val dl = Math.toRadians(lon2 - lon1)
    val y = sin(dl) * cos(p2)
    val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
    return (Math.toDegrees(atan2(y, x)) + 360) % 360
}
