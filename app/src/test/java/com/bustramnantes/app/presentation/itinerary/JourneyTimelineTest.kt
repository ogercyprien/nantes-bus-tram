package com.bustramnantes.app.presentation.itinerary

import com.bustramnantes.app.domain.model.ConcernedStop
import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.app.domain.model.TimeSourceType
import com.bustramnantes.app.domain.model.TransportMode
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The journey detail's one timeline: which nodes, in which order, with which times. */
class JourneyTimelineTest {

    private fun t(hm: String) = Instant.parse("2026-11-19T$hm:00+01:00")

    private fun ride(line: String, stops: List<String>, dep: String, arr: String) = JourneySection.Transit(
        lineId = "FR_NAOLIB:Line:$line", lineNumber = line, lineColor = "#C8102E", lineTextColor = "#FFFFFF",
        transportMode = TransportMode.BUS, directionName = "Terminus",
        concernedStops = stops.map { ConcernedStop("id-$it", it, 0.0, 0.0, null) },
        tripGeometryWkt = "", timeSourceType = TimeSourceType.THEORICAL, departureTime = t(dep), arrivalTime = t(arr),
    )

    private fun walk(min: Int) = JourneySection.Walking(emptyList(), 315.0, min * 60, min * 70)

    private fun journey(dep: String, arr: String, vararg s: JourneySection) =
        Journey(s.toList(), ((t(arr) - t(dep)).inWholeSeconds).toInt(), t(dep), t(arr), s.count { it is JourneySection.Transit } - 1)

    @Test
    fun `walk, ride, walk`() {
        val nodes = journeyTimeline(
            journey("17:27", "17:40", walk(3), ride("1", listOf("Commerce", "Bouffay", "Duchesse Anne", "Gare Nord"), "17:30", "17:37"), walk(3)),
            "Ma position", "12 avenue Camus",
        )
        assertEquals(listOf("Origin", "Board", "Alight", "Destination"), nodes.map { it::class.simpleName })
        assertEquals(listOf("Ma position", "Commerce", "Gare Nord", "12 avenue Camus"), nodes.map { it.title })
        val board = nodes[1] as TimelineNode.Board
        assertEquals(listOf("Bouffay", "Duchesse Anne"), board.intermediateStops.map { it.name })
        assertEquals(7, board.rideMinutes)
        assertTrue((nodes[2] as TimelineNode.Alight).walkAfter != null)
        assertEquals(t("17:40"), nodes.last().time)
    }

    @Test
    fun `ride then ride at the same stop says the wait, with a walk between it says the walk`() {
        val direct = journeyTimeline(
            journey("17:30", "17:53", ride("C1", listOf("Chanzy", "Commerce"), "17:30", "17:36"), ride("2", listOf("Commerce", "Gare Nord"), "17:40", "17:53")),
            "Chanzy", "Gare Nord",
        )
        assertEquals(listOf("Board", "Alight", "Board", "Destination"), direct.map { it::class.simpleName })
        assertEquals(4, (direct[1] as TimelineNode.Alight).transferMinutes)
        // The last ride's alighting is the destination itself, titled by the stop.
        assertEquals("Gare Nord", direct.last().title)
        assertEquals("id-Gare Nord", (direct.last() as TimelineNode.Destination).stopId)

        val walked = journeyTimeline(
            journey("17:30", "17:53", ride("C1", listOf("Chanzy", "Commerce"), "17:30", "17:36"), walk(2), ride("2", listOf("Duchesse", "Gare Nord"), "17:42", "17:53")),
            "Chanzy", "Gare Nord",
        )
        val alight = walked[1] as TimelineNode.Alight
        assertNull(alight.transferMinutes)
        assertTrue(alight.walkAfter != null)
    }

    @Test
    fun `walk only is the origin and the destination`() {
        val nodes = journeyTimeline(journey("17:00", "17:20", walk(20)), "Ici", "Là")
        assertEquals(listOf("Origin", "Destination"), nodes.map { it::class.simpleName })
        assertEquals(t("17:20"), nodes.last().time)
    }

    @Test
    fun `labels`() {
        assertEquals("3 arrêts · 8 min", intermediateStopsLabel(3, 8))
        assertEquals("1 arrêt · 2 min", intermediateStopsLabel(1, 2))
        assertEquals("Marche 3 min · 210 m vers le nord-ouest", formatWalkingSummary(walk(3)))
    }
}
