package com.bustramnantes.app.data.repository

import com.bustramnantes.app.data.network.NetworkIndex
import com.bustramnantes.app.domain.model.ItineraryTimePreference
import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.transit.NetworkFormat
import com.bustramnantes.transit.walk.WalkGraphFormat
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Journeys reported as absurd, planned on the seed network (stop to stop, as picked in the search):
 * each test states what the planner must not propose again.
 */
class ItineraryRegressionTest {
    private val index = NetworkIndex(File("src/main/assets/seed/network.bin").inputStream().use(NetworkFormat::read)) {
        File("src/main/assets/seed/walk_graph.bin").inputStream().use(WalkGraphFormat::read)
    }

    private fun plan(from: String, to: String, at: LocalDateTime): List<Journey> {
        val a = index.stops.first { it.name == from }
        val b = index.stops.first { it.name == to }
        return planJourneys(index, a.lat, a.lon, b.lat, b.lon, ItineraryTimePreference.DepartAt(at), a.id, b.id)
            .filter { j -> j.sections.any { it is JourneySection.Transit } }
            .also { assertTrue("no journey", it.isNotEmpty()) }
    }

    private fun planArrivingBy(from: String, to: String, at: LocalDateTime): List<Journey> {
        val a = index.stops.first { it.name == from }
        val b = index.stops.first { it.name == to }
        return planJourneys(index, a.lat, a.lon, b.lat, b.lon, ItineraryTimePreference.ArriveBy(at), a.id, b.id)
            .also { assertTrue("no journey", it.isNotEmpty()) }
    }

    private fun assertNoWalksInARow(js: List<Journey>) {
        for (j in js) assertTrue(j.describe(), j.sections.zipWithNext().none { (a, b) -> a is JourneySection.Walking && b is JourneySection.Walking })
    }

    private fun Journey.describe() = sections.joinToString(" / ") {
        when (it) {
            is JourneySection.Transit -> "${it.lineNumber} ${it.concernedStops.first().name} -> ${it.concernedStops.last().name}"
            is JourneySection.Walking -> "walk ${it.distanceMeters} m"
            else -> it.toString()
        }
    }

    @Test
    fun `from a stop, the bus is waited for there rather than caught at the stop behind`() {
        // Lines 10 and 23 pass Lemoine then Tortière a minute later: walking 150 m back to Lemoine
        // to board the same bus was proposed beside waiting at Tortière.
        val js = plan("Tortière", "St-Jean-Baptiste de la Salle", LocalDateTime(2026, 12, 12, 16, 30))
        val onTheLines = js.filter { j -> j.sections.filterIsInstance<JourneySection.Transit>().first().lineNumber in setOf("10", "23") }
        assertTrue(js.joinToString("\n") { it.describe() }, onTheLines.size >= 4)
        for (j in onTheLines) {
            val first = j.sections.first()
            assertTrue(j.describe(), first is JourneySection.Transit && first.concernedStops.first().name == "Tortière")
        }
    }

    @Test
    fun `from a stop, the bus is caught at a stop nearby rather than ridden to its terminus and back`() {
        // La Chapelle Centre (the tram-train station, no train then) is 663 m on foot from Gilière's
        // quay towards Bout des Pavés, 635 m from the one towards La Chapelle Aulnay: only the latter
        // was in reach, so every journey rode the 86 to La Chapelle Aulnay and back past Gilière.
        val js = plan("La Chapelle Centre", "Berlin", LocalDateTime(2026, 12, 7, 21, 15))
        for (j in js) {
            val rides = j.sections.filterIsInstance<JourneySection.Transit>().map { it.lineNumber }
            assertTrue(j.describe(), rides.zipWithNext().none { (a, b) -> a == b })
        }
        assertTrue(js.joinToString("\n") { it.describe() }, js.any { j ->
            val first = j.sections.filterIsInstance<JourneySection.Transit>().first()
            first.lineNumber == "86" && first.concernedStops.first().name == "Gilière" && first.concernedStops.last().name != "La Chapelle Aulnay"
        })
    }

    @Test
    fun `a journey never shows two walks in a row`() {
        // Ride 2 to St-Mihiel, a 144 m transfer walk to another quay, then 1.7 km to Berlin: the
        // transfer walk only led to the quay the walk to the destination happened to start from.
        val js = plan("La Chapelle Centre", "Berlin", LocalDateTime(2026, 12, 7, 21, 15))
        assertNoWalksInARow(js)
        assertNoWalksInARow(planArrivingBy("Berlin", "La Chapelle Centre", LocalDateTime(2026, 12, 7, 23, 30)))
        // Every walk's minutes still add up to the journey: the times move with a shorter walk.
        for (j in js) {
            val rides = j.sections.filterIsInstance<JourneySection.Transit>()
            val lastWalk = j.sections.last() as? JourneySection.Walking ?: continue
            assertTrue(j.describe(), j.arrivalTime.epochSeconds == rides.last().arrivalTime.epochSeconds + lastWalk.durationSeconds)
        }
    }

    @Test
    fun `after a ride, the next one is caught at the nearest stop rather than walked along to`() {
        // Off the 2 at Commerce, tram 1 boards at Commerce (108 m), not at Bouffay 319 m on, for the
        // same tram a few minutes later.
        val js = plan("La Chapelle Centre", "Berlin", LocalDateTime(2026, 12, 7, 21, 15))
        val viaTram = js.mapNotNull { j ->
            j.sections.filterIsInstance<JourneySection.Transit>().zipWithNext().firstOrNull { (a, b) -> a.lineNumber == "2" && b.lineNumber == "1" }
        }
        assertTrue(js.joinToString("\n") { it.describe() }, viaTram.isNotEmpty())
        for ((two, one) in viaTram) assertTrue("${two.concernedStops.last().name} -> ${one.concernedStops.first().name}", one.concernedStops.first().name == two.concernedStops.last().name)
    }

    @Test
    fun `a ride gets off at the destination rather than a stop past it`() {
        // The 23 serves Tortière then Lemoine; walking to Tortière (13 min) beat the bus there, which
        // pruned the bus's own arrival: off at Lemoine, 171 m back on foot.
        for (j in plan("St-Jean-Baptiste de la Salle", "Tortière", LocalDateTime(2026, 12, 12, 16, 25))) {
            val last = j.sections.last()
            assertTrue(j.describe(), last is JourneySection.Transit && last.concernedStops.last().name == "Tortière")
        }
    }
}
