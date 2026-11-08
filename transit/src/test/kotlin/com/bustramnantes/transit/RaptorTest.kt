package com.bustramnantes.transit

import com.bustramnantes.transit.gtfs.GtfsConverter
import com.bustramnantes.transit.gtfs.GtfsSource
import com.bustramnantes.transit.raptor.AccessPoint
import com.bustramnantes.transit.raptor.RaptorLeg
import com.bustramnantes.transit.raptor.RaptorRouter
import com.bustramnantes.transit.raptor.RideOptions
import com.bustramnantes.transit.raptor.TripInstance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class RaptorTest {

    private val net = GtfsConverter(
        GtfsSource.directory(File(javaClass.getResource("/gtfs-mini/routes.txt")!!.toURI()).parentFile),
    ).convert()
    private val router = RaptorRouter(net)
    private val zone = ZoneId.of("Europe/Paris")
    private val tuesday = LocalDate.of(2026, 10, 13)

    private fun at(date: LocalDate, h: Int, m: Int) = LocalDateTime.of(date, java.time.LocalTime.of(h, m)).atZone(zone).toEpochSecond()
    private fun quays(stopPlace: Int) = net.stopPlaces[net.stopPlaceIndexByNumber(stopPlace)!!].quays.map { AccessPoint(it, 0) }
    private fun hm(epoch: Long) = java.time.Instant.ofEpochSecond(epoch).atZone(zone).toLocalTime().toString()

    @Test
    fun `direct trip`() {
        val js = router.departAfter(quays(1), quays(3), at(tuesday, 7, 55), maxJourneys = 1)
        assertEquals(1, js.size)
        val j = js[0]
        assertEquals("08:00", hm(j.departureEpochSecond))
        assertEquals("08:10", hm(j.arrivalEpochSecond))
        assertEquals(0, j.transfers)
        val ride = j.rides.single()
        assertEquals(TripInstance(net.tripsForVehicleJourney(100).single(), tuesday), ride.trip)
        assertEquals(0, ride.boardPosition)
        assertEquals(2, ride.alightPosition)
    }

    @Test
    fun `range search returns the following departures too`() {
        val js = router.departAfter(quays(1), quays(3), at(tuesday, 7, 55), maxJourneys = 3)
        assertEquals(listOf("08:00", "08:30"), js.map { hm(it.departureEpochSecond) })
    }

    @Test
    fun `walking transfer beats a same-quay transfer`() {
        // T1 to Gamma 08:10, walk ~200 m to Epsilon, B3 08:20 -> Delta 08:28; the B2 change at Beta
        // only reaches Delta at 08:35.
        val j = router.departAfter(quays(1), quays(4), at(tuesday, 7, 55), maxJourneys = 1).single()
        assertEquals("08:28", hm(j.arrivalEpochSecond))
        assertEquals(1, j.transfers)
        val transfer = j.legs.filterIsInstance<RaptorLeg.Transfer>().single()
        assertEquals(net.quayIndex("FR_NAOLIB:Quay:31"), transfer.fromQuay)
        assertEquals(net.quayIndex("FR_NAOLIB:Quay:51"), transfer.toQuay)
        assertTrue(transfer.toEpochSecond - transfer.fromEpochSecond in 150..300)
    }

    @Test
    fun `same-quay transfer when no walk is shorter`() {
        // To Delta from Beta's other side: only B2 from quay 21 works.
        val j = router.departAfter(quays(1), listOf(AccessPoint(net.quayIndex("FR_NAOLIB:Quay:41")!!, 0)), at(tuesday, 7, 55), excluded = setOf(TripInstance(net.tripsForVehicleJourney(300).single(), tuesday))).first()
        assertEquals("08:35", hm(j.arrivalEpochSecond))
        assertTrue(j.legs.none { it is RaptorLeg.Transfer })
    }

    @Test
    fun `arrive by picks the latest departure`() {
        val js = router.arriveBy(quays(1), quays(3), at(tuesday, 8, 45), maxJourneys = 2)
        assertEquals(listOf("08:30", "08:00"), js.map { hm(it.departureEpochSecond) })
        assertEquals("08:42", hm(js[0].arrivalEpochSecond))
        assertTrue(js[0].legs.first() is RaptorLeg.Access)
        assertTrue(js[0].legs.last() is RaptorLeg.Egress)
    }

    @Test
    fun `arrive by with a walking transfer`() {
        val j = router.arriveBy(quays(1), quays(4), at(tuesday, 8, 30), maxJourneys = 1).single()
        assertEquals("08:00", hm(j.departureEpochSecond))
        assertEquals("08:28", hm(j.arrivalEpochSecond))
        val transfer = j.legs.filterIsInstance<RaptorLeg.Transfer>().single()
        assertEquals(net.quayIndex("FR_NAOLIB:Quay:31"), transfer.fromQuay)
    }

    @Test
    fun `after-midnight run belongs to the previous service day`() {
        val wednesday = tuesday.plusDays(1)
        val j = router.departAfter(quays(1), quays(3), at(wednesday, 0, 40), maxJourneys = 1).single()
        assertEquals("00:50", hm(j.departureEpochSecond))
        assertEquals("01:10", hm(j.arrivalEpochSecond))
        assertEquals(tuesday, j.rides.single().trip.serviceDay)
    }

    @Test
    fun `holiday runs the Sunday service and dates outside the feed have none`() {
        val holiday = LocalDate.of(2026, 10, 12)
        val j = router.departAfter(quays(1), quays(3), at(holiday, 7, 55), maxJourneys = 1).single()
        assertEquals("09:00", hm(j.departureEpochSecond))
        assertTrue(router.departAfter(quays(1), quays(3), at(LocalDate.of(2027, 1, 5), 7, 55)).isEmpty())
    }

    @Test
    fun `excluded trip is never boarded`() {
        val banned = TripInstance(net.tripsForVehicleJourney(100).single(), tuesday)
        val j = router.departAfter(quays(1), quays(3), at(tuesday, 7, 55), maxJourneys = 1, excluded = setOf(banned)).single()
        assertEquals("08:30", hm(j.departureEpochSecond))
    }

    @Test
    fun `access walk starts just in time for the first ride`() {
        val access = listOf(AccessPoint(net.quayIndex("FR_NAOLIB:Quay:11")!!, 300, 400))
        val j = router.departAfter(access, quays(3), at(tuesday, 7, 0), maxJourneys = 1).single()
        assertEquals("07:55", hm(j.departureEpochSecond))
        assertEquals(400, (j.legs.first() as RaptorLeg.Access).meters)
    }

    @Test
    fun `excluded route is planned around, not just hidden`() {
        // Alpha -> Delta normally takes T1 then B3 (08:28); without B3 the planner finds the B2 change (08:35).
        val b3 = net.routeIndex("B3")!!
        val j = router.departAfter(quays(1), quays(4), at(tuesday, 7, 55), maxJourneys = 1, excludedRoutes = setOf(b3)).single()
        assertEquals("08:35", hm(j.arrivalEpochSecond))
        assertTrue(j.rides.none { net.patterns[it.pattern].route == b3 })
        // Arrive-by honours it too: B2 needs the 08:00 tram to reach Delta by 08:40.
        val back = router.arriveBy(quays(1), quays(4), at(tuesday, 8, 40), maxJourneys = 1, excludedRoutes = setOf(b3)).single()
        assertEquals("08:35", hm(back.arrivalEpochSecond))
        assertTrue(back.rides.none { net.patterns[it.pattern].route == b3 })
    }

    @Test
    fun `excluding the only line leaves no journey`() {
        val t1 = net.routeIndex("T1")!!
        assertTrue(router.departAfter(quays(1), quays(3), at(tuesday, 7, 55), excludedRoutes = setOf(t1)).isEmpty())
        assertTrue(router.arriveBy(quays(1), quays(3), at(tuesday, 9, 0), excludedRoutes = setOf(t1)).isEmpty())
    }

    @Test
    fun `following rides only count runs that reach the alighting quay`() {
        val t1 = net.routeIndex("T1")!!
        val alpha = net.quayIndex("FR_NAOLIB:Quay:11")!!
        val beta = net.quayIndex("FR_NAOLIB:Quay:21")!!
        val gamma = net.quayIndex("FR_NAOLIB:Quay:31")!!
        val day = 24L * 3600
        // To Gamma: the 12:00 short run (Alpha -> Beta) is not offered; the after-midnight run is, on Tuesday's service day.
        val toGamma = net.followingRides(t1, alpha, gamma, at(tuesday, 8, 0), count = 2, horizonSeconds = day)
        assertEquals(listOf("08:30", "00:50"), toGamma.map { hm(it.departureEpochSecond) })
        assertEquals("08:42", hm(toGamma[0].arrivalEpochSecond))
        assertEquals(tuesday, toGamma[1].serviceDay)
        // To Beta the short run counts.
        val toBeta = net.followingRides(t1, alpha, beta, at(tuesday, 8, 0), count = 2, horizonSeconds = day)
        assertEquals(listOf("08:30", "12:00"), toBeta.map { hm(it.departureEpochSecond) })
        // Excluded runs are skipped; the default horizon (3 h) stops before noon.
        val skip = setOf(net.tripsForVehicleJourney(101).single() to tuesday)
        assertEquals(listOf("12:00"), net.followingRides(t1, alpha, beta, at(tuesday, 8, 0), count = 2, excluded = skip, horizonSeconds = day).take(1).map { hm(it.departureEpochSecond) })
        assertTrue(net.followingRides(t1, alpha, gamma, at(tuesday, 8, 0), count = 2, excluded = skip).isEmpty())
        // Wrong way round: nothing.
        assertTrue(net.followingRides(t1, gamma, alpha, at(tuesday, 7, 0), count = 2, horizonSeconds = day).isEmpty())
    }

    @Test
    fun `accessible only boards marked quays and vehicles`() {
        val wheelchair = RideOptions(accessibleOnly = true)
        // The 08:30 tram (101) is marked not accessible: next accessible run to Gamma is the 00:50.
        val j = router.departAfter(quays(1), quays(3), at(tuesday, 8, 5), maxJourneys = 1, windowSeconds = 24L * 3600, options = wheelchair).single()
        assertEquals("00:50", hm(j.departureEpochSecond))
        assertEquals("08:30", hm(router.departAfter(quays(1), quays(3), at(tuesday, 8, 5), maxJourneys = 1).single().departureEpochSecond))
        // Delta's and Epsilon's quays have no accessibility data: never used.
        assertTrue(router.departAfter(quays(1), quays(4), at(tuesday, 7, 55), options = wheelchair).isEmpty())
        // Gamma's quay 32 is marked not accessible although Gamma is: no boarding there.
        assertTrue(router.departAfter(quays(3), quays(1), at(tuesday, 8, 0), options = wheelchair).isEmpty())
        // Arrive-by too.
        val back = router.arriveBy(quays(1), quays(3), at(tuesday, 8, 45), maxJourneys = 1, options = wheelchair).single()
        assertEquals("08:00", hm(back.departureEpochSecond))
    }

    @Test
    fun `a transfer walk longer than the cap is not taken`() {
        // The ~250 m Gamma -> Epsilon walk is over a 100 m cap: the same-quay B2 change at Beta instead.
        val j = router.departAfter(quays(1), quays(4), at(tuesday, 7, 55), maxJourneys = 1, options = RideOptions(maxTransferMeters = 100)).single()
        assertEquals("08:35", hm(j.arrivalEpochSecond))
        assertTrue(j.legs.none { it is RaptorLeg.Transfer })
    }

    @Test
    fun `following rides can be limited to accessible vehicles`() {
        val t1 = net.routeIndex("T1")!!
        val alpha = net.quayIndex("FR_NAOLIB:Quay:11")!!
        val gamma = net.quayIndex("FR_NAOLIB:Quay:31")!!
        val rides = net.followingRides(t1, alpha, gamma, at(tuesday, 8, 0), count = 1, horizonSeconds = 24L * 3600, accessibleOnly = true)
        assertEquals(listOf("00:50"), rides.map { hm(it.departureEpochSecond) })
    }
}
