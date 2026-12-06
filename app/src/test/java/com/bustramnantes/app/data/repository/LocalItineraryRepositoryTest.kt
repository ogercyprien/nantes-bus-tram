package com.bustramnantes.app.data.repository

import com.bustramnantes.app.data.network.NetworkIndex
import com.bustramnantes.app.domain.model.ItineraryFilters
import com.bustramnantes.app.domain.model.ItineraryTimePreference
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.app.domain.model.TimeSourceType
import com.bustramnantes.app.presentation.common.utils.parseWktLineString
import com.bustramnantes.transit.gtfs.GtfsConverter
import com.bustramnantes.transit.gtfs.GtfsSource
import java.io.File
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [planJourneys] on the `:transit` mini GTFS fixture (Tuesday 2026-10-13). */
class LocalItineraryRepositoryTest {

    private val index = NetworkIndex(GtfsConverter(GtfsSource.directory(File("../transit/src/test/resources/gtfs-mini"))).convert())
    private val paris = TimeZone.of("Europe/Paris")
    private fun hm(i: Instant) = i.toLocalDateTime(paris).time.toString()
    private val alpha = "FR_NAOLIB:StopPlace:1"
    private val gamma = "FR_NAOLIB:StopPlace:3"
    private val delta = "FR_NAOLIB:StopPlace:4"
    private fun departAt(h: Int, m: Int) = ItineraryTimePreference.DepartAt(LocalDateTime(2026, 10, 13, h, m))

    // The picked stops' own positions (stops.txt): the walk-only option is measured between them,
    // and beats every journey between two points that coincide.
    private val ALPHA_LAT = 47.2000
    private val ALPHA_LON = -1.5600
    private val GAMMA_LAT = 47.2000
    private val GAMMA_LON = -1.5400
    private val DELTA_LAT = 47.2100
    private val DELTA_LON = -1.5300

    @Test
    fun `stop to stop direct ride, no walk legs, GTFS identity on the leg`() {
        val js = planJourneys(index, 47.2, -1.56, 47.2, -1.54, departAt(7, 55), fromStopId = alpha, toStopId = gamma)
        val j = js.first()
        assertEquals("08:00", hm(j.departureTime))
        assertEquals("08:10", hm(j.arrivalTime))
        val ride = j.sections.single() as JourneySection.Transit
        assertEquals("FR_NAOLIB:Line:T1", ride.lineId)
        assertEquals("T1", ride.lineNumber)
        assertEquals("007A45", ride.lineColor)
        assertEquals("Gamma", ride.directionName)
        assertEquals(1, ride.directionId)
        assertEquals(TimeSourceType.THEORICAL, ride.timeSourceType)
        assertEquals(listOf(alpha, "FR_NAOLIB:StopPlace:2", gamma), ride.concernedStops.map { it.stopId })
        assertEquals(alpha, ride.boardingStopId)
        assertTrue(ride.tripId!!.endsWith("@2026-10-13"))
        // Shape slice between the two quays (the fixture's T1A shape has 3 points).
        assertEquals(3, parseWktLineString(ride.tripGeometryWkt).size)
    }

    @Test
    fun `transfer with a walk between quays, from and to addresses`() {
        // From a point next to Alpha to a point next to Delta.
        val j = planJourneys(index, 47.2001, -1.5602, 47.2101, -1.5301, departAt(7, 50)).first { it.sections.any { s -> s is JourneySection.Transit } }
        val kinds = j.sections.map { if (it is JourneySection.Transit) it.lineNumber else "walk" }
        assertEquals(listOf("walk", "T1", "walk", "B3", "walk"), kinds)
        assertEquals("08:28", hm((j.sections[3] as JourneySection.Transit).arrivalTime))
        assertEquals(1, j.transferCount)
        val transfer = j.sections[2] as JourneySection.Walking
        assertTrue(transfer.distanceMeters in 200..350)
        assertTrue("bearing north-ish: ${transfer.magneticDirection}", transfer.magneticDirection < 20 || transfer.magneticDirection > 340)
    }

    @Test
    fun `arrive by returns the latest departures first`() {
        val js = planJourneys(index, ALPHA_LAT, ALPHA_LON, GAMMA_LAT, GAMMA_LON, ItineraryTimePreference.ArriveBy(LocalDateTime(2026, 10, 13, 8, 45)), fromStopId = alpha, toStopId = gamma)
        assertEquals(listOf("08:30", "08:00"), js.filter { it.sections.any { s -> s is JourneySection.Transit } }.map { hm(it.departureTime) })
    }

    @Test
    fun `excluded run is never proposed`() {
        val first = planJourneys(index, ALPHA_LAT, ALPHA_LON, GAMMA_LAT, GAMMA_LON, departAt(7, 55), fromStopId = alpha, toStopId = gamma).first()
        val trip = (first.sections.single() as JourneySection.Transit).tripId!!
        val again = planJourneys(index, ALPHA_LAT, ALPHA_LON, GAMMA_LAT, GAMMA_LON, departAt(7, 55), fromStopId = alpha, toStopId = gamma, excludedTripIds = setOf(trip))
        assertEquals("08:30", hm(again.first().departureTime))
    }

    @Test
    fun `short distances also get a walk-only option, dates outside the feed get nothing else`() {
        val js = planJourneys(index, 47.2, -1.56, 47.2, -1.55, departAt(7, 55))
        assertTrue(js.any { j -> j.sections.all { it is JourneySection.Walking } })
        val outside = planJourneys(index, 47.2, -1.56, 47.2, -1.54, ItineraryTimePreference.DepartAt(LocalDateTime(2027, 3, 1, 8, 0)))
        assertTrue(outside.all { j -> j.sections.none { it is JourneySection.Transit } })
    }

    @Test
    fun `now uses the given clock`() {
        val now = LocalDateTime(2026, 10, 13, 8, 20).toInstant(paris)
        val j = planJourneys(index, ALPHA_LAT, ALPHA_LON, GAMMA_LAT, GAMMA_LON, ItineraryTimePreference.Now, fromStopId = alpha, toStopId = gamma, now = now).first()
        assertEquals("08:30", hm(j.departureTime))
    }

    @Test
    fun `excluded line or mode is planned around`() {
        // Alpha -> Delta normally rides T1 then B3 (08:28); without B3 the planner takes B2 (08:35),
        // walking to Beta for it (one ride instead of T1 + B2, same arrival, leaving later).
        val noB3 = planJourneys(
            index, ALPHA_LAT, ALPHA_LON, DELTA_LAT, DELTA_LON, departAt(7, 55), fromStopId = alpha, toStopId = delta,
            filters = ItineraryFilters(excludedLineIds = setOf("FR_NAOLIB:Line:B3")),
        ).first()
        val lines = noB3.sections.filterIsInstance<JourneySection.Transit>().map { it.lineNumber }
        assertEquals("B2", lines.last())
        assertTrue(lines.toString(), "B3" !in lines)
        assertEquals("08:35", hm(noB3.arrivalTime))
        // Every bus off: no bus anywhere (the tram to Gamma and a walk on to Delta remain).
        val noBus = planJourneys(
            index, ALPHA_LAT, ALPHA_LON, DELTA_LAT, DELTA_LON, departAt(7, 55), fromStopId = alpha, toStopId = delta,
            filters = ItineraryFilters(excludedModes = setOf(TransportMode.BUS)),
        )
        assertTrue(noBus.flatMap { it.sections }.filterIsInstance<JourneySection.Transit>().all { it.transportMode == TransportMode.TRAM })
    }

    @Test
    fun `each ride lists the next runs doing the same ride`() {
        val ride = planJourneys(index, ALPHA_LAT, ALPHA_LON, GAMMA_LAT, GAMMA_LON, departAt(7, 55), fromStopId = alpha, toStopId = gamma)
            .first().sections.single() as JourneySection.Transit
        assertEquals("08:00", hm(ride.departureTime))
        // 08:30 reaches Gamma; the noon short run (Alpha -> Beta) doesn't; the 00:50 is past the 3 h horizon.
        assertEquals(listOf("08:30"), ride.followingDepartures.map { hm(it.time) })
        assertTrue(ride.followingDepartures.single().tripId!!.endsWith("@2026-10-13"))
        assertTrue(ride.followingDepartures.none { it.isRealtime })
        // An excluded run (a phantom) is never offered as a following one either.
        val banned = ride.followingDepartures.single().tripId!!
        val again = planJourneys(index, ALPHA_LAT, ALPHA_LON, GAMMA_LAT, GAMMA_LON, departAt(7, 55), fromStopId = alpha, toStopId = gamma, excludedTripIds = setOf(banned))
            .first().sections.single() as JourneySection.Transit
        assertTrue(again.followingDepartures.isEmpty())
    }

    @Test
    fun `accessible only rides marked vehicles from marked quays`() {
        fun rides(filters: ItineraryFilters, h: Int, m: Int) =
            planJourneys(index, ALPHA_LAT, ALPHA_LON, GAMMA_LAT, GAMMA_LON, departAt(h, m), fromStopId = alpha, toStopId = gamma, filters = filters)
                .mapNotNull { j -> j.sections.firstNotNullOfOrNull { it as? JourneySection.Transit } }
        val wheelchair = ItineraryFilters(accessibleOnly = true)
        // The 08:30 tram is marked not accessible: none within the two hours, and not offered as a following run either.
        assertEquals(listOf("08:30"), rides(ItineraryFilters(), 8, 5).map { hm(it.departureTime) })
        assertTrue(rides(wheelchair, 8, 5).isEmpty())
        val first = rides(wheelchair, 7, 55).single()
        assertEquals("08:00", hm(first.departureTime))
        assertTrue(first.followingDepartures.isEmpty())
    }

    @Test
    fun `limiting the walk shrinks the walk to the stops`() {
        // ~1.2 km north of Alpha: within the usual 1.5 km, beyond the 600 m / 1 km of "limiter la marche".
        fun transit(filters: ItineraryFilters) = planJourneys(index, 47.2108, -1.56, GAMMA_LAT, GAMMA_LON, departAt(7, 30), toStopId = gamma, filters = filters)
            .filter { j -> j.sections.any { it is JourneySection.Transit } }
        assertTrue(transit(ItineraryFilters()).isNotEmpty())
        assertTrue(transit(ItineraryFilters(lessWalking = true)).isEmpty())
    }
}
