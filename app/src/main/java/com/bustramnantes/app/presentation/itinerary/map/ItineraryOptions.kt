package com.bustramnantes.app.presentation.itinerary.map

import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.app.presentation.common.map.MapBubble

/**
 * Options colours on the results map (and the matching bar on each result card): distinct hues,
 * readable on the light basemap and against each other; cycled past eight.
 */
val OPTION_COLORS = listOf("#1E6FD9", "#E8590C", "#2F9E44", "#9C36B5", "#C92A2A", "#0C8599", "#5C940D", "#D6336C")

/**
 * One route on the results map: the journeys of the list that take it ([journeyIndices], list order
 * - the same lines between the same stops, at different times), drawn once, in [color].
 */
data class OptionRoute(
    val journeyIndices: List<Int>,
    val color: String,
    val legs: List<JourneyMapLeg>,
    val origin: MapPoint,
    val destination: MapPoint,
    /** Where to board and alight, at the quays ([journeyBubbles]): shown while the route is highlighted. */
    val bubbles: List<MapBubble> = emptyList(),
)

/**
 * The results list's journeys grouped by route ([routeKey]) in list order, each route with its colour
 * (its rides drawn in it, walks in [WALK_COLOR]) and geometry ([journeyMapModel]). Journeys without drawable geometry are left out.
 */
fun optionRoutes(journeys: List<Journey>): List<OptionRoute> {
    val groups = LinkedHashMap<List<String>, MutableList<Int>>()
    journeys.forEachIndexed { i, j -> groups.getOrPut(routeKey(j)) { ArrayList() } += i }
    return groups.values.mapNotNull { indices -> journeyMapModel(journeys[indices.first()])?.let { indices to it } }
        .mapIndexed { k, (indices, model) ->
            val color = OPTION_COLORS[k % OPTION_COLORS.size]
            // Rides in the route's colour (its card bar's), walks keep theirs: the line identity is on
            // the cards' badges and the highlighted route's bubbles. The journey detail map keeps
            // the line colours.
            val legs = model.legs.map { leg -> if (leg.isWalk) leg else leg.copy(color = color) }
            OptionRoute(indices, color, legs, model.origin, model.destination, model.bubbles)
        }
}

/** What makes two journeys the same route on the map: their rides (line, boarding and alighting stop). */
internal fun routeKey(journey: Journey): List<String> {
    val rides = journey.sections.filterIsInstance<JourneySection.Transit>()
        .map { "${it.lineNumber}|${it.concernedStops.firstOrNull()?.stopId}|${it.concernedStops.lastOrNull()?.stopId}" }
    return rides.ifEmpty { listOf("walk") }
}

/** The route (index into [routes]) each journey index belongs to. */
fun routeOfJourney(routes: List<OptionRoute>): Map<Int, Int> =
    routes.flatMapIndexed { r, route -> route.journeyIndices.map { it to r } }.toMap()

/**
 * The route whose line passes closest to the screen point ([x], [y]) among [candidates] (route index,
 * line parts as screen-pixel points), or null when there is none.
 */
internal fun nearestRoute(x: Double, y: Double, candidates: List<Pair<Int, List<List<DoubleArray>>>>): Int? {
    var best: Int? = null
    var bestDistance = Double.MAX_VALUE
    for ((route, parts) in candidates) for (part in parts) {
        for (k in 0 until part.size - 1) {
            val d = pointSegmentDistance(x, y, part[k][0], part[k][1], part[k + 1][0], part[k + 1][1])
            if (d < bestDistance) { bestDistance = d; best = route }
        }
        if (part.size == 1) {
            val d = kotlin.math.hypot(part[0][0] - x, part[0][1] - y)
            if (d < bestDistance) { bestDistance = d; best = route }
        }
    }
    return best
}

private fun pointSegmentDistance(px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double): Double {
    val dx = bx - ax; val dy = by - ay
    val l2 = dx * dx + dy * dy
    val t = if (l2 == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / l2).coerceIn(0.0, 1.0)
    return kotlin.math.hypot(ax + t * dx - px, ay + t * dy - py)
}
