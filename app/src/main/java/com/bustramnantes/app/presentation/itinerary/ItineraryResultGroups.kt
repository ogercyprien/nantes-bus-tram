package com.bustramnantes.app.presentation.itinerary

import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.app.domain.model.TimeSourceType
import com.bustramnantes.app.presentation.itinerary.map.routeKey
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone

/** How the results list is ordered (the "Tri" chip). Display only: never re-plans. */
enum class ItinerarySort(val label: String) {
    DEPARTURE("Heure de départ"),
    /** Arrive-by searches only (their default): the run that lets you leave last comes first. */
    LATEST_DEPARTURE("Départ le plus tard"),
    FASTEST("Plus rapide"),
    FEWEST_TRANSFERS("Moins de correspondances"),
    LEAST_WALKING("Moins de marche"),
}

/** The sorts the "Tri" menu offers: [ItinerarySort.LATEST_DEPARTURE] only for an arrive-by search. */
fun sortsFor(arriveBy: Boolean): List<ItinerarySort> =
    if (arriveBy) ItinerarySort.entries.filter { it != ItinerarySort.DEPARTURE } else ItinerarySort.entries.filter { it != ItinerarySort.LATEST_DEPARTURE }

/** The default order: latest departure first for "Arriver à", by departure otherwise. */
fun defaultSort(arriveBy: Boolean): ItinerarySort = if (arriveBy) ItinerarySort.LATEST_DEPARTURE else ItinerarySort.DEPARTURE

/** At most this many "puis …" times on a result card. */
const val MAX_GROUP_FOLLOWING_TIMES = 4

/**
 * One card of the results list: every journey taking the same route ([routeKey] - the same lines
 * between the same stops, as on the results map) is ONE card. Its [representative] (the earliest
 * first ride) is the card's journey - times, duration, legs, a tap opens it - and the group's other
 * journeys **are** its "puis …" times ([departures]`.following`, each with its
 * [DepartureTimeLabel.journeyIndex] so a tap opens that journey), completed by the first ride's own
 * following runs ([JourneySection.Transit.followingDepartures], no journey of their own) - one
 * concept, not two lists saying the same thing.
 *
 * @property journeyIndices the group's journeys (indices into the plan's list), in list order.
 * @property departures null for a walk-only journey.
 */
data class ResultGroup(
    val journeyIndices: List<Int>,
    val representative: Int,
    val departures: RideDepartures?,
)

/**
 * The results list as cards: [journeys] grouped by route, ordered by [sort] (ties: earlier arrival,
 * then the plan's order).
 *
 * [arriveBy] ("Arriver à"): a group's representative is its **latest-departing** journey (the one to
 * take to leave as late as possible), its other journeys are listed latest first (as "Plus tôt"),
 * and the first ride's following runs are left out (they would arrive after the requested time).
 */
fun resultGroups(
    journeys: List<Journey>,
    sort: ItinerarySort,
    zone: TimeZone = TimeZone.currentSystemDefault(),
    arriveBy: Boolean = false,
): List<ResultGroup> {
    val byRoute = LinkedHashMap<List<String>, MutableList<Int>>()
    journeys.forEachIndexed { i, j -> byRoute.getOrPut(routeKey(j)) { ArrayList() } += i }
    val groups = byRoute.values.map { indices -> if (arriveBy) latestGroup(journeys, indices, zone) else group(journeys, indices, zone) }
    val key: Comparator<Journey> = when (sort) {
        ItinerarySort.DEPARTURE -> compareBy { it.departureTime }
        ItinerarySort.LATEST_DEPARTURE -> compareByDescending { it.departureTime }
        ItinerarySort.FASTEST -> compareBy { it.totalDurationSeconds }
        ItinerarySort.FEWEST_TRANSFERS -> compareBy { it.transferCount }
        ItinerarySort.LEAST_WALKING -> compareBy { totalWalkingMinutes(it.sections) }
    }
    val order = key.thenBy { it.arrivalTime }
    // sortedWith is stable: equal groups keep the plan's order.
    return groups.sortedWith { a, b -> order.compare(journeys[a.representative], journeys[b.representative]) }
}

private fun Journey.firstRide(): JourneySection.Transit? = sections.firstNotNullOfOrNull { it as? JourneySection.Transit }

private fun group(journeys: List<Journey>, indices: List<Int>, zone: TimeZone): ResultGroup {
    val rep = indices.minWith(
        compareBy<Int>({ journeys[it].firstRide()?.departureTime ?: journeys[it].departureTime }, { journeys[it].arrivalTime }),
    )
    val ride = journeys[rep].firstRide() ?: return ResultGroup(indices, rep, null)
    val base = rideDepartures(ride, zone)
    // The group's other journeys: their first ride's run at the same stop.
    val others = indices.filter { it != rep }.mapNotNull { i ->
        val r = journeys[i].firstRide() ?: return@mapNotNull null
        Timed(r.departureTime, r.tripId, DepartureTimeLabel(formatClockTime(r.departureTime, zone), r.timeSourceType == TimeSourceType.REALTIME, r.isSuspectedPhantom, journeyIndex = i))
    }
    // The first ride's following runs not already a journey of the group (same run, or same minute).
    val extra = ride.followingDepartures.filter { f ->
        others.none { o -> (f.tripId != null && o.tripId == f.tripId) || o.label.time == formatClockTime(f.time, zone) }
    }.map { f -> Timed(f.time, f.tripId, DepartureTimeLabel(formatClockTime(f.time, zone), f.isRealtime, f.isSuspectedPhantom)) }
    val following = (others + extra).sortedBy { it.time }.take(MAX_GROUP_FOLLOWING_TIMES).map { it.label }
    return ResultGroup(indices, rep, base.copy(own = base.own.copy(journeyIndex = rep), following = following))
}

/** Arrive-by: the latest-departing journey stands for the group, the others latest first, no following runs. */
private fun latestGroup(journeys: List<Journey>, indices: List<Int>, zone: TimeZone): ResultGroup {
    fun leaves(i: Int) = journeys[i].firstRide()?.departureTime ?: journeys[i].departureTime
    val rep = indices.maxWith(compareBy<Int> { leaves(it) }.thenByDescending { journeys[it].arrivalTime })
    val ride = journeys[rep].firstRide() ?: return ResultGroup(indices, rep, null)
    val base = rideDepartures(ride, zone)
    val earlier = indices.filter { it != rep }.mapNotNull { i ->
        val r = journeys[i].firstRide() ?: return@mapNotNull null
        Timed(r.departureTime, r.tripId, DepartureTimeLabel(formatClockTime(r.departureTime, zone), r.timeSourceType == TimeSourceType.REALTIME, r.isSuspectedPhantom, journeyIndex = i))
    }.sortedByDescending { it.time }.take(MAX_GROUP_FOLLOWING_TIMES).map { it.label }
    return ResultGroup(indices, rep, base.copy(own = base.own.copy(journeyIndex = rep), following = earlier))
}

private class Timed(val time: Instant, val tripId: String?, val label: DepartureTimeLabel)

/** Journey index -> position of its card in [groups] (scrolling the list to a journey highlighted on the map). */
fun groupOfJourney(groups: List<ResultGroup>): Map<Int, Int> =
    groups.flatMapIndexed { g, group -> group.journeyIndices.map { it to g } }.toMap()
