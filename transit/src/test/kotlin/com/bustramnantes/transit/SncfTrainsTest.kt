package com.bustramnantes.transit

import com.bustramnantes.transit.gtfs.BacsDeLoire
import com.bustramnantes.transit.gtfs.GtfsConverter
import com.bustramnantes.transit.gtfs.GtfsSource
import com.bustramnantes.transit.gtfs.SncfTrains
import com.bustramnantes.transit.gtfs.appending
import com.bustramnantes.transit.raptor.AccessPoint
import com.bustramnantes.transit.raptor.RaptorLeg
import com.bustramnantes.transit.raptor.RaptorRouter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * The SNCF trains in the métropole: `sncf-mini` is seven real trips carved from the national SNCF GTFS
 * of 2026-11-09 (a C4 each way through Thouaré and Mauves, the tram-train C7 from Nort-sur-Erdre, a
 * P2 to Le Croisic via Couëron, and three that must go: a TGV calling only at Nantes, and a C42 and a
 * coach C10 of other regions - SNCF reuses line codes), extracted then appended to `gtfs-mini`.
 */
class SncfTrainsTest {

    private fun dir(name: String) = File(javaClass.getResource("/$name/routes.txt")!!.toURI()).parentFile
    private fun extract(): Pair<ByteArray, SncfTrains.Stats> {
        val out = ByteArrayOutputStream()
        val stats = SncfTrains.extract(GtfsSource.directory(dir("sncf-mini")), out)
        return out.toByteArray() to stats
    }
    private val extracted = extract()
    private val zip = File.createTempFile("sncf_trains", ".zip").apply { deleteOnExit(); writeBytes(extracted.first) }
    private val mini = GtfsConverter(GtfsSource.directory(dir("gtfs-mini"))).convert()
    private val net = GtfsConverter(
        GtfsSource.directory(dir("gtfs-mini"))
            .appending(GtfsSource.directory(dir("bacs-loire")), BacsDeLoire.SPEC)
            .appending(GtfsSource.zip(zip), SncfTrains.SPEC),
    ).convert()
    private val zone = ZoneId.of(net.timezone)
    private val thursday = LocalDate.of(2026, 11, 12)

    @Test
    fun `only regional trains calling at two stations of the métropole are kept, with only those calls`() {
        val stats = extracted.second
        assertEquals(4, stats.trips)
        assertEquals(3, stats.routes)
        assertEquals(3 + 3 + 6 + 2, stats.calls) // C4 ×2: Nantes, Thouaré, Mauves; C7: Aulnay..Nantes; P2: Nantes, Couëron
        assertArrayEquals("deterministic", extracted.first, extract().first)
    }

    @Test
    fun `lines TER C4, TER C7 and TER P2 are rail, not Naolib, and leave the Naolib data untouched`() {
        assertEquals(mini.validFrom, net.validFrom)
        assertEquals(mini.dayCount, net.dayCount)
        val c4 = net.routes.single { it.shortName == "TER C4" }
        assertEquals("FR_NAOLIB:Line:TER C4", c4.id)
        assertEquals("TER · Nantes ↔ Ancenis", c4.longName)
        assertEquals(RouteMode.RAIL, c4.mode)
        assertEquals("0749FF", c4.color)
        assertEquals(setOf("Ancenis", "Nantes"), c4.directionNames.filterNotNull().toSet())
        val c7 = net.routes.single { it.shortName == "TER C7" }
        assertEquals("Tram-train · Nantes ↔ Châteaubriant", c7.longName)
        assertEquals(RouteMode.RAIL, c7.mode) // SNCF types it 0, a tram
        assertEquals("0749FF", c7.color) // no colour in the feed
        assertEquals("006600", net.routes.single { it.shortName == "TER P2" }.color)
        assertTrue(net.routes.none { it.shortName.contains("411C") || it.shortName.contains("C42") || it.shortName.contains("C10") })
        val trainRoutes = net.routes.indices.filter { net.routes[it].mode == RouteMode.RAIL }.toSet()
        assertTrue(net.externalRoutes.containsAll(trainRoutes))
        assertEquals(mini.tripCount, (0 until net.tripCount).count { net.patterns[net.tripPattern[it]].route !in net.externalRoutes })
    }

    @Test
    fun `stations are external stop places numbered from their UIC code, named like the Naolib stop at their door`() {
        val stations = net.stopPlaces.filter { sp -> sp.quays.any { q -> net.patterns.any { p -> net.routes[p.route].mode == RouteMode.RAIL && q in p.quays } } }
        assertEquals(
            listOf(
                "Gare de Nantes", "Gare de Couëron", "Gare de Thouaré", "Gare de Mauves", "La Chapelle Centre",
                "Haluchère - Batignolles", "Babinière", "Erdre Active", "La Chapelle Aulnay",
            ).sorted(),
            stations.map { it.name }.sorted(),
        )
        val nantes = stations.single { it.name == "Gare de Nantes" }
        assertEquals("FR_NAOLIB:StopPlace:9481002", nantes.id)
        assertEquals(1, nantes.quays.size) // TER and tram-train stop points merged
        assertTrue(stations.all { sp -> sp.quays.all(net::isExternalQuay) })
        // The SNCF GTFS has no accessibility data: unknown = not accessible.
        assertTrue(stations.none { sp -> sp.quays.any(net::isQuayAccessible) })
        assertTrue((0 until net.tripCount).filter { net.routes[net.patterns[net.tripPattern[it]].route].mode == RouteMode.RAIL }.none(net::isTripAccessible))
        assertFalse(net.stopPlaces.any { it.name.contains("Cellier") || it.name.contains("Sucé") || it.name.contains("Ancenis") })
    }

    @Test
    fun `the board of Thouaré is the timetable, headsigns are the trains' real termini, and dates are clipped`() {
        val thouare = net.stopPlaces.single { it.name == "Gare de Thouaré" }.quays
        val from = thursday.atStartOfDay(zone).toEpochSecond()
        val calls = net.scheduledCalls(thouare, from, from + 86_400).filter { it.serviceDay == thursday }
        assertEquals(listOf(8 * 3600 + 2 * 60, 8 * 3600 + 29 * 60), calls.map { (it.departureEpochSecond - from).toInt() }.sorted())
        assertEquals(setOf("Nantes", "Ancenis"), calls.map { it.headsign }.toSet())
        // The SNCF services run into December; the network still ends with the Naolib feed.
        assertEquals(mini.validUntil, net.validUntil)
    }

    @Test
    fun `RAPTOR takes the TER from Thouaré to Nantes`() {
        val q = { name: String -> net.stopPlaces.single { it.name == name }.quays.single() }
        val t = thursday.atTime(7, 55).atZone(zone).toEpochSecond()
        val j = RaptorRouter(net).departAfter(listOf(AccessPoint(q("Gare de Thouaré"), 0)), listOf(AccessPoint(q("Gare de Nantes"), 0)), t).first()
        val ride = j.legs.filterIsInstance<RaptorLeg.Ride>().single()
        assertEquals("TER C4", net.routes[net.patterns[ride.pattern].route].shortName)
        assertEquals(thursday.atTime(8, 2).atZone(zone).toEpochSecond(), ride.fromEpochSecond)
        assertEquals(8 * 60, ride.toEpochSecond - ride.fromEpochSecond)
    }
}
