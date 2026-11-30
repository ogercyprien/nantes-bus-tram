package com.bustramnantes.app.presentation.itinerary.map

import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.app.presentation.common.map.BubbleBadge
import com.bustramnantes.app.presentation.common.map.BubbleRow
import com.bustramnantes.app.presentation.common.map.BubbleSide
import com.bustramnantes.app.presentation.common.map.MapBubble
import com.bustramnantes.app.presentation.common.map.MapBubbles
import com.bustramnantes.app.presentation.common.utils.parseWktLineString
import kotlin.math.cos
import kotlin.math.hypot

/** A WGS84 point. */
data class MapPoint(val lat: Double, val lon: Double)

/**
 * One leg of a journey as the itinerary maps draw it: a ride along its street path (in its line
 * colour, `#RRGGBB`) or a walk. [lineNumber]/[textColor] label a ride.
 */
data class JourneyMapLeg(
    val isWalk: Boolean,
    val points: List<MapPoint>,
    val color: String,
    val textColor: String = "#FFFFFF",
    val lineNumber: String? = null,
)

/** A stop a ride serves; [isTransfer] = boarding or alighting (drawn larger, tappable alike). */
data class JourneyMapStop(
    val stopId: String,
    val name: String,
    val point: MapPoint,
    val isTransfer: Boolean,
    val color: String,
)

/**
 * Everything the journey map draws for one [Journey]. [origin]/[destination] = the start and arrival
 * markers; [bubbles] = where to board and alight each ride, at the exact quays ([journeyBubbles]).
 */
data class JourneyMapModel(
    val legs: List<JourneyMapLeg>,
    val stops: List<JourneyMapStop>,
    val origin: MapPoint,
    val destination: MapPoint,
    val bubbles: List<MapBubble> = emptyList(),
) {
    /** Every point drawn, for fitting the camera. */
    val allPoints: List<MapPoint> get() = legs.flatMap { it.points } + origin + destination
}

/** Walks are drawn in this neutral dark grey (dotted). */
const val WALK_COLOR = "#455A64"

/**
 * The map geometry of [journey]: each ride along its path (`tripGeometryWkt`, the OSM street path -
 * see `TransitNetwork.ridePath`), each walk along its street path, every served stop, and the start and
 * arrival markers at the first and last point of the journey (the searched address, or the first/last
 * stop when the search started/ended at a stop). Null when the journey has no drawable geometry at all.
 */
fun journeyMapModel(journey: Journey): JourneyMapModel? {
    val legs = ArrayList<JourneyMapLeg>()
    val stops = ArrayList<JourneyMapStop>()
    for (section in journey.sections) {
        when (section) {
            is JourneySection.Walking -> {
                val points = section.pathLinks.flatMap { parseWktLineString(it.geometryWkt) }.map { (lat, lon) -> MapPoint(lat, lon) }
                if (points.size >= 2) legs += JourneyMapLeg(isWalk = true, points = points, color = WALK_COLOR)
            }
            is JourneySection.Transit -> {
                val color = hexColor(section.lineColor)
                val points = parseWktLineString(section.tripGeometryWkt).map { (lat, lon) -> MapPoint(lat, lon) }
                    .ifEmpty { section.concernedStops.map { MapPoint(it.lat, it.lon) } }
                if (points.size >= 2) {
                    legs += JourneyMapLeg(
                        isWalk = false, points = points, color = color,
                        textColor = hexColor(section.lineTextColor, fallback = "#FFFFFF"), lineNumber = section.lineNumber,
                    )
                }
                section.concernedStops.forEachIndexed { i, s ->
                    stops += JourneyMapStop(s.stopId, s.name, MapPoint(s.lat, s.lon), i == 0 || i == section.concernedStops.lastIndex, color)
                }
            }
        }
    }
    val first = legs.firstOrNull()?.points?.firstOrNull() ?: return null
    val last = legs.last().points.last()
    return JourneyMapModel(legs, stops, first, last, journeyBubbles(journey))
}

/**
 * Title colour of the boarding and alighting bubbles: the bubbles' default dark for both ("Descendez"
 * in red read as an error; the words say which is which).
 */
internal const val BUBBLE_TITLE_COLOR = "#212121"

/**
 * Where to board and alight each ride of [journey], as map bubbles at the **exact quays**
 * (`ConcernedStop.lat/lon` are the quay's GTFS position, not the stop's): "Montez ici" + the line's
 * badge + "vers direction" at the boarding quay, "Descendez ici" + the badge + the stop name at the
 * alighting one - at the departure, at every transfer (the quay you get off at and the one you get on
 * at, which can be across the street or around the corner) and at the arrival. Compact at low zoom:
 * "Montez [C6]" / "Descendez [C6]".
 *
 * Each bubble is pushed away from the other bubbles nearby (a transfer's two quays: opposite sides)
 * and off its ride's own line: a boarding bubble opposite to where the ride sets off, an alighting
 * one beyond where it ends. Priorities follow the journey (its first boarding first). Taps open the stop.
 */
fun journeyBubbles(journey: Journey): List<MapBubble> {
    class Spec(val key: String, val lat: Double, val lon: Double, val bias: Pair<Double, Double>, val make: (BubbleSide, Int) -> MapBubble)
    val specs = ArrayList<Spec>()
    val rides = journey.sections.filterIsInstance<JourneySection.Transit>()
    for ((k, ride) in rides.withIndex()) {
        val board = ride.concernedStops.firstOrNull() ?: continue
        val alight = ride.concernedStops.last()
        val badge = BubbleBadge(ride.lineNumber, hexColor(ride.lineColor), hexColor(ride.lineTextColor, fallback = "#FFFFFF"), ride.transportMode)
        val path = parseWktLineString(ride.tripGeometryWkt).map { (lat, lon) -> MapPoint(lat, lon) }
            .ifEmpty { ride.concernedStops.map { MapPoint(it.lat, it.lon) } }
        // Off the ride's line: away from where it sets off, beyond where it ends.
        val setsOff = heading(path)
        val ends = heading(path.asReversed())
        specs += Spec("b$k", board.lat, board.lon, -setsOff.first * BIAS to -setsOff.second * BIAS) { side, priority ->
            MapBubble(
                key = "b$k", lat = board.lat, lon = board.lon, side = side,
                rows = listOf(BubbleRow(listOf(badge), ride.directionName.takeIf { it.isNotBlank() }?.let { "vers $it" })),
                title = "Montez ici", compactTitle = "Montez", titleColor = BUBBLE_TITLE_COLOR,
                priority = priority, stopId = board.stopId,
            )
        }
        specs += Spec("a$k", alight.lat, alight.lon, -ends.first * BIAS to -ends.second * BIAS) { side, priority ->
            MapBubble(
                key = "a$k", lat = alight.lat, lon = alight.lon, side = side,
                rows = listOf(BubbleRow(listOf(badge), alight.name.takeIf { it.isNotBlank() })),
                title = "Descendez ici", compactTitle = "Descendez", titleColor = BUBBLE_TITLE_COLOR,
                priority = priority, stopId = alight.stopId,
            )
        }
    }
    val points = specs.map { it.lat to it.lon }
    return specs.mapIndexed { i, spec ->
        val (dx, dy) = MapBubbles.awayFromNeighbours(points, i, spec.bias)
        spec.make(MapBubbles.sideToward(dx, dy), i)
    }
}

/** Weight of the "off the ride's line" push against the neighbours' (each up to 1). */
private const val BIAS = 0.75

/**
 * The unit direction (east, north) [path] sets off in, from its first point to the first one at least
 * 15 m away (the end of a short hop otherwise); (0, 0) for a path that doesn't move.
 */
internal fun heading(path: List<MapPoint>): Pair<Double, Double> {
    val start = path.firstOrNull() ?: return 0.0 to 0.0
    val k = cos(Math.toRadians(start.lat))
    var dx = 0.0
    var dy = 0.0
    for (p in path) {
        dx = (p.lon - start.lon) * k * 111_320.0
        dy = (p.lat - start.lat) * 111_320.0
        if (hypot(dx, dy) >= 15.0) break
    }
    val d = hypot(dx, dy)
    return if (d < 0.5) 0.0 to 0.0 else dx / d to dy / d
}

/** `"007A45"` or `"#007A45"` -> `"#007A45"`; blank/invalid -> [fallback]. */
internal fun hexColor(raw: String, fallback: String = "#5C6BC0"): String {
    val hex = raw.trim().removePrefix("#")
    return if (hex.length == 6 && hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) "#${hex.uppercase()}" else fallback
}
