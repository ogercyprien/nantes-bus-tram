package com.bustramnantes.app.presentation.itinerary

import com.bustramnantes.app.domain.model.ConcernedStop
import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.JourneySection
import kotlin.math.roundToInt
import kotlinx.datetime.Instant

/**
 * One node of the journey detail's single timeline (time column, rail, content). Pure model, built
 * by [journeyTimeline]; the detail view and the shared image draw the same list.
 */
sealed interface TimelineNode {
    /** The time shown in the node's time column; `null` = none. */
    val time: Instant?

    /** Stop name, or the searched place. */
    val title: String

    /** The searched start, when the journey begins with a walk: [walk] leads to the first stop. */
    data class Origin(override val time: Instant, override val title: String, val walk: JourneySection.Walking) : TimelineNode

    /**
     * Boarding a ride at [title]: the leg itself (badge, direction, time source, disruption, the
     * following runs), the stops ridden through ([intermediateStops], collapsed to "3 arrêts ·
     * 8 min") and the ride's minutes.
     */
    data class Board(
        override val time: Instant,
        override val title: String,
        val stopId: String?,
        val leg: JourneySection.Transit,
        val intermediateStops: List<ConcernedStop>,
        val rideMinutes: Int,
    ) : TimelineNode

    /**
     * Leaving a ride at [title]; then either a walk ([walkAfter]) or, for a change at the same stop,
     * the wait ([transferMinutes], "Correspondance · 4 min").
     */
    data class Alight(
        override val time: Instant,
        override val title: String,
        val stopId: String?,
        val leg: JourneySection.Transit,
        val walkAfter: JourneySection.Walking?,
        val transferMinutes: Int?,
    ) : TimelineNode

    /** Always last: the searched place ([title]) at the journey's arrival time. */
    data class Destination(override val time: Instant, override val title: String, val stopId: String?) : TimelineNode
}

/**
 * The journey as one timeline: an [TimelineNode.Origin] when it starts with a walk, a
 * [TimelineNode.Board] and an [TimelineNode.Alight] per ride, and the [TimelineNode.Destination]
 * last with the journey's arrival time. A final ride's alighting is the destination itself (no
 * second node saying the same stop and time), titled by the stop.
 */
fun journeyTimeline(journey: Journey, fromLabel: String, toLabel: String): List<TimelineNode> {
    val sections = journey.sections
    val nodes = mutableListOf<TimelineNode>()
    val first = sections.firstOrNull()
    if (first is JourneySection.Walking) nodes += TimelineNode.Origin(journey.departureTime, fromLabel.ifBlank { "Départ" }, first)
    sections.forEachIndexed { i, section ->
        if (section !is JourneySection.Transit) return@forEachIndexed
        val stops = section.concernedStops
        val boarding = stops.firstOrNull()
        val alighting = stops.lastOrNull()
        nodes += TimelineNode.Board(
            time = section.departureTime,
            title = boarding?.name ?: section.directionName,
            stopId = boarding?.stopId?.takeIf { it.isNotBlank() },
            leg = section,
            intermediateStops = if (stops.size > 2) stops.subList(1, stops.size - 1) else emptyList(),
            rideMinutes = ((section.arrivalTime - section.departureTime).inWholeSeconds / 60.0).roundToInt(),
        )
        val rest = sections.drop(i + 1)
        if (rest.isEmpty()) return@forEachIndexed // the destination stands for this alighting
        val walkAfter = rest.first() as? JourneySection.Walking
        val nextRide = rest.firstOrNull { it is JourneySection.Transit } as? JourneySection.Transit
        nodes += TimelineNode.Alight(
            time = section.arrivalTime,
            title = alighting?.name ?: "",
            stopId = alighting?.stopId?.takeIf { it.isNotBlank() },
            leg = section,
            walkAfter = walkAfter,
            transferMinutes = if (walkAfter == null && nextRide != null) {
                ((nextRide.departureTime - section.arrivalTime).inWholeSeconds / 60.0).roundToInt().coerceAtLeast(0)
            } else {
                null
            },
        )
    }
    val last = sections.lastOrNull()
    val endsOnRide = last is JourneySection.Transit
    val endStop = (last as? JourneySection.Transit)?.concernedStops?.lastOrNull()
    nodes += TimelineNode.Destination(
        time = journey.arrivalTime,
        title = if (endsOnRide && endStop != null) endStop.name else toLabel.ifBlank { "Arrivée" },
        stopId = endStop?.stopId?.takeIf { endsOnRide && it.isNotBlank() },
    )
    return nodes
}

/** "3 arrêts · 8 min" / "1 arrêt · 2 min" / "direct · 2 min" on a ride's collapsed stops. */
fun intermediateStopsLabel(count: Int, rideMinutes: Int): String {
    val stops = when (count) {
        0 -> "sans arrêt"
        1 -> "1 arrêt"
        else -> "$count arrêts"
    }
    return "$stops · $rideMinutes min"
}
