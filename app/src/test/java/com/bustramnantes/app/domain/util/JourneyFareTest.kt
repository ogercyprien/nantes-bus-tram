package com.bustramnantes.app.domain.util

import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.app.domain.model.TimeSourceType
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.presentation.itinerary.fareSheetModel
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

/**
 * [journeyFare] (one 1h ticket per hour of boardings, the airport shuttle's 10 € ticket, free
 * weekends and bacs), its wording ([formatFare], [fareNote]) and the fare sheet's rows
 * ([fareSheetModel]). 2026-12-22 is a Tuesday; 2026-12-25 (Christmas) a Friday, so a weekday holiday.
 */
class JourneyFareTest {

    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) = LocalDateTime(y, mo, d, h, mi).toInstant(FARE_ZONE)

    private fun ride(
        line: String,
        boarding: kotlinx.datetime.Instant,
        minutes: Int = 10,
        mode: TransportMode = TransportMode.BUS,
    ) = JourneySection.Transit(
        lineId = "FR_NAOLIB:Line:$line",
        lineNumber = line,
        lineColor = "000000",
        lineTextColor = "ffffff",
        transportMode = mode,
        directionName = "Terminus",
        concernedStops = emptyList(),
        tripGeometryWkt = "",
        timeSourceType = TimeSourceType.THEORICAL,
        departureTime = boarding,
        arrivalTime = boarding + minutes.minutes,
    )

    private val walk = JourneySection.Walking(emptyList(), 0.0, durationSeconds = 300, distanceMeters = 300)

    private fun journey(vararg sections: JourneySection): Journey {
        val rides = sections.filterIsInstance<JourneySection.Transit>()
        val start = rides.firstOrNull()?.departureTime ?: at(2026, 12, 22, 10, 0)
        val end = rides.lastOrNull()?.arrivalTime ?: start
        return Journey(sections.toList(), (end - start).inWholeSeconds.toInt(), start, end, (rides.size - 1).coerceAtLeast(0))
    }

    private fun price(vararg sections: JourneySection) = journeyFare(journey(*sections))!!.let(::formatFare)

    private val tuesday = at(2026, 12, 22, 17, 0)
    private val saturday = at(2026, 12, 26, 15, 0)

    @Test
    fun `one ride on a weekday is one 1h ticket`() {
        val fare = journeyFare(journey(walk, ride("C2", tuesday), walk))!!
        assertEquals("1,80\u00A0€", formatFare(fare))
        assertNull("the usual case needs no explanation", fareNote(fare))
    }

    @Test
    fun `transfers within the hour ride on the same ticket`() {
        assertEquals("1,80\u00A0€", price(ride("1", tuesday, mode = TransportMode.TRAM), walk, ride("23", tuesday + 40.minutes)))
        // A tram-train then a bus: the TER in the métropole takes the same ticket.
        assertEquals("1,80\u00A0€", price(ride("TER C7", tuesday, 20, TransportMode.TRAIN), ride("C6", tuesday + 25.minutes)))
        // Boarding at 59 min still counts: the hour is checked at boarding, even if the ride ends later.
        assertEquals("1,80\u00A0€", price(ride("1", tuesday, 50, TransportMode.TRAM), ride("C6", tuesday + 59.minutes, 30)))
    }

    @Test
    fun `a boarding after the hour needs a second ticket`() {
        val fare = journeyFare(journey(ride("1", tuesday, 55, TransportMode.TRAM), ride("C6", tuesday + 61.minutes)))!!
        assertEquals("3,60\u00A0€", formatFare(fare))
        assertEquals("2 tickets 1h : le trajet dépasse une heure", fareNote(fare))
        // Exactly 60 min after the first validation is past the hour.
        assertEquals("3,60\u00A0€", price(ride("1", tuesday, 55, TransportMode.TRAM), ride("C6", tuesday + 60.minutes)))
    }

    @Test
    fun `the airport shuttle has its own ticket, valid on the network for its hour`() {
        val alone = journeyFare(journey(ride("NA", tuesday, 25)))!!
        assertEquals("10\u00A0€", formatFare(alone))
        assertEquals("Ticket Navette Aéroport", fareNote(alone))
        // A bus then the shuttle within the hour: the shuttle ticket covers both.
        assertEquals("10\u00A0€", price(ride("C6", tuesday, 15), ride("NA", tuesday + 20.minutes, 25)))
        // The shuttle then a bus after the hour: a 1h ticket more.
        val later = journeyFare(journey(ride("NA", tuesday, 25), ride("C2", tuesday + 70.minutes)))!!
        assertEquals("11,80\u00A0€", formatFare(later))
        assertEquals("Ticket Navette Aéroport · 1 ticket 1h : le trajet dépasse une heure", fareNote(later))
    }

    @Test
    fun `the network is free at the weekend, except the airport shuttle`() {
        val fare = journeyFare(journey(ride("1", saturday, mode = TransportMode.TRAM), ride("TER C4", saturday + 20.minutes, mode = TransportMode.TRAIN)))!!
        assertTrue(fare.isFree)
        assertEquals("Gratuit", formatFare(fare))
        assertEquals("Gratuit le week-end", fareNote(fare))
        // Saturday, tram then shuttle: 10 € for the shuttle only.
        val airport = journeyFare(journey(ride("1", saturday, mode = TransportMode.TRAM), ride("NA", saturday + 20.minutes, 25)))!!
        assertEquals("10\u00A0€", formatFare(airport))
        assertEquals("Gratuit le week-end · Ticket Navette Aéroport", fareNote(airport))
        assertEquals(listOf("NA"), airport.tickets.single().rides.map { it.lineNumber })
    }

    @Test
    fun `the weekend runs from Saturday 00 00 to Sunday 23 59, by boarding time`() {
        // Sunday 23:50, then Monday 00:10: the Monday ride is paid.
        assertEquals("1,80\u00A0€", price(ride("NO", at(2026, 12, 27, 23, 50), 15), ride("C2", at(2026, 12, 28, 0, 10))))
        // Friday 23:50 (paid), then Saturday 00:20 (free anyway): one ticket.
        assertEquals("1,80\u00A0€", price(ride("C2", at(2026, 12, 18, 23, 50), 20), ride("NS", at(2026, 12, 19, 0, 20))))
    }

    @Test
    fun `a weekday public holiday is not free`() {
        assertEquals("1,80\u00A0€", price(ride("C2", at(2026, 12, 25, 11, 0))))
    }

    @Test
    fun `bacs are always free`() {
        val bac = journeyFare(journey(ride("B1", tuesday, mode = TransportMode.BAC)))!!
        assertEquals("Gratuit", formatFare(bac))
        assertEquals("Bac gratuit", fareNote(bac))
        val withBus = journeyFare(journey(ride("B2", tuesday, mode = TransportMode.BAC), ride("78", tuesday + 15.minutes)))!!
        assertEquals("1,80\u00A0€", formatFare(withBus))
        assertEquals("Bac gratuit · 1 ticket 1h", fareNote(withBus))
    }

    @Test
    fun `a walk has no price`() {
        assertNull(journeyFare(journey(walk)))
    }

    @Test
    fun `the weekend is counted on Paris time across daylight-saving changes, whatever the phone's zone`() {
        val default = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/New_York"))
            // Saturday 00:30 in Nantes is Friday 18:30 in New York: free.
            assertEquals("Gratuit", price(ride("C2", at(2026, 12, 26, 0, 30))))
            // Friday 23:30 in Nantes is Friday in New York too: paid.
            assertEquals("1,80\u00A0€", price(ride("C2", at(2026, 12, 25, 23, 30))))
            // Clocks go back on Sunday 2026-10-25: Sunday 23:30 is free, Monday 00:10 (still Sunday in UTC) paid.
            assertEquals("Gratuit", price(ride("C2", at(2026, 10, 25, 23, 30))))
            assertEquals("1,80\u00A0€", price(ride("C2", at(2026, 10, 26, 0, 10))))
            // Clocks go forward on Sunday 2027-03-28: Saturday 23:30 then Sunday 03:10 free, Monday 00:05 paid.
            assertEquals("Gratuit", price(ride("NO", at(2027, 3, 27, 23, 30)), ride("C2", at(2027, 3, 28, 3, 10))))
            assertEquals("1,80\u00A0€", price(ride("C2", at(2027, 3, 29, 0, 5))))
        } finally {
            java.util.TimeZone.setDefault(default)
        }
    }

    @Test
    fun `euros are written the French way`() {
        assertEquals("1,80\u00A0€", formatEuros(180))
        assertEquals("10\u00A0€", formatEuros(1000))
        assertEquals("11,80\u00A0€", formatEuros(1180))
        assertEquals("0,05\u00A0€", formatEuros(5))
    }

    @Test
    fun `the fare sheet says which ride each ticket is validated on`() {
        val zone = TimeZone.of("Europe/Paris")
        val model = fareSheetModel(
            journeyFare(journey(ride("1", tuesday, 55, TransportMode.TRAM), ride("23", tuesday + 30.minutes), ride("C6", tuesday + 70.minutes)))!!,
            zone,
        )
        assertEquals("3,60\u00A0€", model.total)
        assertEquals("2 tickets 1h", model.summary)
        assertEquals(
            listOf(
                FareRowText("Ticket 1h", "1,80\u00A0€", "À valider en montant dans le Tram 1 à 17:00, valable aussi dans le Bus 23"),
                FareRowText("Ticket 1h", "1,80\u00A0€", "À valider en montant dans le Bus C6 à 18:10"),
            ),
            model.tickets.map { FareRowText(it.title, it.price, it.detail) },
        )
        assertTrue(model.free.isEmpty())
        assertTrue(model.footer.contains("1er juillet 2026"))
    }

    @Test
    fun `the fare sheet lists the free rides and why`() {
        val zone = TimeZone.of("Europe/Paris")
        val model = fareSheetModel(
            journeyFare(journey(ride("B1", saturday, mode = TransportMode.BAC), ride("TER C4", saturday + 20.minutes, mode = TransportMode.TRAIN), ride("NA", saturday + 40.minutes, 25)))!!,
            zone,
        )
        assertEquals("10\u00A0€", model.total)
        assertEquals("Ticket Navette Aéroport", model.summary)
        assertEquals("À valider en montant dans le Bus NA à 15:40", model.tickets.single().detail)
        assertEquals(listOf("Bacs de Loire", "Gratuit le week-end"), model.free.map { it.title })
        assertEquals("Bac B1 : les bacs sont toujours gratuits", model.free[0].detail)
        assertTrue(model.free[1].detail.startsWith("TER C4 : le réseau est gratuit le samedi et le dimanche"))
    }

    private data class FareRowText(val title: String, val price: String, val detail: String)
}
