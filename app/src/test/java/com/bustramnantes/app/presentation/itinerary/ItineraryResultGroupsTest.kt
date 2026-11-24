package com.bustramnantes.app.presentation.itinerary

import com.bustramnantes.app.domain.model.ConcernedStop
import com.bustramnantes.app.domain.model.FollowingDeparture
import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.app.domain.model.TimeSourceType
import com.bustramnantes.app.domain.model.TransportMode
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** One card per route, its other journeys as the "puis …" times ([resultGroups]), and the sorts. */
class ItineraryResultGroupsTest {

    private val paris = TimeZone.of("Europe/Paris")
    private fun t(hm: String) = Instant.parse("2026-10-13T$hm:00+02:00")

    private fun ride(line: String, from: String, to: String, dep: String, arr: String, trip: String, following: List<FollowingDeparture> = emptyList(), rt: Boolean = false) =
        JourneySection.Transit(
            lineId = "FR_NAOLIB:Line:$line", lineNumber = line, lineColor = "", lineTextColor = "", transportMode = TransportMode.BUS,
            directionName = "", concernedStops = listOf(ConcernedStop(from, from, 0.0, 0.0, null), ConcernedStop(to, to, 0.0, 0.0, null)),
            tripGeometryWkt = "", timeSourceType = if (rt) TimeSourceType.REALTIME else TimeSourceType.THEORICAL,
            departureTime = t(dep), arrivalTime = t(arr), tripId = trip, followingDepartures = following,
        )

    private fun walk(min: Int) = JourneySection.Walking(emptyList(), 0.0, min * 60, min * 70)

    private fun journey(dep: String, arr: String, transfers: Int, vararg s: JourneySection): Journey {
        val d = t(dep); val a = t(arr)
        return Journey(s.toList(), (a - d).inWholeSeconds.toInt(), d, a, transfers)
    }

    // C1 Commerce -> Gare at 10:35, 10:50 (realtime), 11:05; then a C1+23 route; then a walk.
    private val c1a = journey("10:30", "10:55", 0, walk(5), ride("C1", "Commerce", "Gare", "10:35", "10:50", "1@d", listOf(FollowingDeparture(t("10:50"), "2@d"), FollowingDeparture(t("11:20"), "4@d"))))
    private val c1b = journey("10:45", "11:10", 0, walk(5), ride("C1", "Commerce", "Gare", "10:50", "11:05", "2@d", rt = true))
    private val other = journey("10:32", "11:00", 1, walk(2), ride("C1", "Commerce", "Duchesse", "10:35", "10:40", "1@d"), ride("23", "Duchesse", "Gare", "10:45", "10:58", "9@d"))
    private val c1c = journey("11:00", "11:25", 0, walk(5), ride("C1", "Commerce", "Gare", "11:05", "11:20", "3@d"))
    private val walkOnly = journey("10:30", "11:10", 0, walk(40))
    private val journeys = listOf(c1a, other, c1b, c1c, walkOnly)

    @Test
    fun `one card per route, its other journeys are the following times`() {
        val groups = resultGroups(journeys, ItinerarySort.DEPARTURE, paris)
        // Sorted by departure: C1 (10:30), the walk (10:30, later arrival), C1+23 (10:32).
        assertEquals(listOf(listOf(0, 2, 3), listOf(4), listOf(1)), groups.map { it.journeyIndices })
        val c1 = groups[0]
        assertEquals(0, c1.representative)
        val d = c1.departures!!
        assertEquals("10:35", d.own.time)
        assertEquals(0, d.own.journeyIndex)
        // 10:50 is journey 2 (its own trip, real time), 11:05 journey 3; the ride's following 11:20 has no journey.
        assertEquals(listOf("10:50", "11:05", "11:20"), d.following.map { it.time })
        assertEquals(listOf(2, 3, null), d.following.map { it.journeyIndex })
        assertEquals(listOf(true, false, false), d.following.map { it.isRealtime })
        assertNull(groups[1].departures)
        assertEquals(mapOf(0 to 0, 2 to 0, 3 to 0, 4 to 1, 1 to 2), groupOfJourney(groups))
    }

    @Test
    fun `sorts order the cards by their representative journey`() {
        fun order(sort: ItinerarySort) = resultGroups(journeys, sort, paris).map { it.representative }
        // Departure: 10:30 (C1, walk-only tie -> earlier arrival first), 10:32.
        assertEquals(listOf(0, 4, 1), order(ItinerarySort.DEPARTURE))
        // Fastest: C1 25 min, 23 28 min, walk 40 min.
        assertEquals(listOf(0, 1, 4), order(ItinerarySort.FASTEST))
        // Fewest transfers: the two direct ones (earlier arrival first), then the change.
        assertEquals(listOf(0, 4, 1), order(ItinerarySort.FEWEST_TRANSFERS))
        // Least walking: 2 min, 5 min, 40 min.
        assertEquals(listOf(1, 0, 4), order(ItinerarySort.LEAST_WALKING))
    }

    @Test
    fun `arrive-by, the latest run stands for its route, the earlier ones follow latest first, no later runs`() {
        val groups = resultGroups(journeys, ItinerarySort.LATEST_DEPARTURE, paris, arriveBy = true)
        // Latest departure first: C1 at 11:00 (its latest run), the C1+23 at 10:32, the walk at 10:30.
        assertEquals(listOf(3, 1, 4), groups.map { it.representative })
        val c1 = groups.first().departures!!
        assertEquals("11:05", c1.own.time)
        // Journeys 2 (10:50) and 0 (10:35) as "Plus tôt", latest first; c1a's following 11:20 is not added.
        assertEquals(listOf("10:50", "10:35"), c1.following.map { it.time })
        assertEquals(listOf(2, 0), c1.following.map { it.journeyIndex })
    }

    @Test
    fun `the sort menu and its default follow the time mode`() {
        assertEquals(ItinerarySort.LATEST_DEPARTURE, defaultSort(arriveBy = true))
        assertEquals(ItinerarySort.DEPARTURE, defaultSort(arriveBy = false))
        assertEquals(false, ItinerarySort.LATEST_DEPARTURE in sortsFor(arriveBy = false))
        assertEquals(false, ItinerarySort.DEPARTURE in sortsFor(arriveBy = true))
    }

    @Test
    fun `the representative is the earliest first ride, whatever the list order`() {
        val groups = resultGroups(listOf(c1c, c1a), ItinerarySort.DEPARTURE, paris)
        assertEquals(1, groups.single().representative)
        // c1a's following 10:50 has no journey here; 11:05 is c1c.
        val following = groups.single().departures!!.following
        assertEquals(listOf("10:50", "11:05", "11:20"), following.map { it.time })
        assertEquals(listOf(null, 0, null), following.map { it.journeyIndex })
    }
}
