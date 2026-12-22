package com.bustramnantes.app.domain.util

import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.transit.fares.NaolibFares
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.seconds

/** The ticket kinds a journey can need ([NaolibFares], valid as of 2026-07-01). */
enum class FareTicket(val cents: Int) {
    /** Ticket 1h: tram, Busway, bus, Navibus, and the TER / tram-train between two métropole stations. */
    ONE_HOUR(NaolibFares.ONE_HOUR_CENTS),

    /** Ticket Navette Aéroport: the shuttle, and the whole network for the same hour. */
    AIRPORT(NaolibFares.AIRPORT_CENTS),
}

/** Why a ride costs nothing. */
enum class FreeReason {
    /** Saturday or Sunday: the network is free (TER / tram-train in the métropole included). */
    WEEKEND,

    /** The bacs de Loire are always free. */
    BAC,
}

/** One ticket to buy: validated at the boarding of [validatedOn], covering [rides] (in order). */
data class TicketUse(
    val ticket: FareTicket,
    val validatedOn: JourneySection.Transit,
    val rides: List<JourneySection.Transit>,
)

/** A ride that needs no ticket, and why. */
data class FreeRide(val ride: JourneySection.Transit, val reason: FreeReason)

/**
 * What a journey costs an occasional rider (tickets, no subscription): the [tickets] to buy, in the
 * order they are validated, and the [freeRides]. [totalCents] = 0 is a free journey.
 */
data class JourneyFare(
    val tickets: List<TicketUse>,
    val freeRides: List<FreeRide>,
) {
    val totalCents: Int get() = tickets.sumOf { it.ticket.cents }
    val isFree: Boolean get() = tickets.isEmpty()
    val freeReasons: Set<FreeReason> get() = freeRides.mapTo(LinkedHashSet()) { it.reason }
}

/** The weekend's free travel runs on Paris time (Saturday 00:00 - Sunday 23:59), whatever the phone's zone. */
val FARE_ZONE: TimeZone = TimeZone.of("Europe/Paris")

/**
 * The fare of [journey] for someone buying tickets, or null for a journey without any ride (a walk:
 * no price is shown). Rides are taken in boarding order:
 * - a bac is free; any other ride except the airport shuttle boarding on a Saturday or Sunday (Paris
 *   time) is free. Weekday public holidays are *not* free (naolib.fr excludes them), and a ride
 *   boarding on Monday at 00:10 after a Sunday-night one needs a ticket;
 * - a paid ride boarding less than [NaolibFares.VALIDITY_SECONDS] after the current ticket's first
 *   validation rides on it (transfers are free within the hour, a train then a bus included: the 1h
 *   ticket is the same on the TER in the métropole, validated at the station). Otherwise a new
 *   ticket starts there;
 * - the airport shuttle needs its 10 € ticket, which is valid on the whole network for its hour: a
 *   shuttle ride inside a 1h ticket's hour turns that ticket into the shuttle ticket (validated at
 *   the first boarding instead), rather than adding 10 € to 1,80 €.
 *
 * The hour is checked at boarding, as a validator does and as the GTFS's `transfer_duration` means
 * (naolib.fr states no stricter rule for the 1h ticket). Times are the legs' own: a real-time
 * prediction when there is one.
 */
fun journeyFare(journey: Journey): JourneyFare? {
    val rides = journey.sections.filterIsInstance<JourneySection.Transit>().sortedBy { it.departureTime }
    if (rides.isEmpty()) return null
    val tickets = mutableListOf<TicketUse>()
    val free = mutableListOf<FreeRide>()
    for (ride in rides) {
        val airport = ride.lineId == NaolibFares.AIRPORT_LINE_ID
        when {
            ride.transportMode == TransportMode.BAC -> free += FreeRide(ride, FreeReason.BAC)
            !airport && isFreeDay(ride.departureTime) -> free += FreeRide(ride, FreeReason.WEEKEND)
            else -> {
                val current = tickets.lastOrNull()
                if (current != null && ride.departureTime < current.validatedOn.departureTime + NaolibFares.VALIDITY_SECONDS.seconds) {
                    tickets[tickets.lastIndex] = current.copy(
                        ticket = if (airport) FareTicket.AIRPORT else current.ticket,
                        rides = current.rides + ride,
                    )
                } else {
                    tickets += TicketUse(if (airport) FareTicket.AIRPORT else FareTicket.ONE_HOUR, ride, listOf(ride))
                }
            }
        }
    }
    return JourneyFare(tickets, free)
}

/** Saturday or Sunday in Nantes. */
private fun isFreeDay(time: Instant): Boolean =
    time.toLocalDateTime(FARE_ZONE).dayOfWeek.let { it == DayOfWeek.SATURDAY || it == DayOfWeek.SUNDAY }

/** "1,80 €", "3,60 €", "10 €", "Gratuit". */
fun formatFare(fare: JourneyFare): String =
    if (fare.isFree) "Gratuit" else formatEuros(fare.totalCents)

/** "1,80 €" / "10 €" (no decimals for a whole amount), a non-breaking space before the sign. */
fun formatEuros(cents: Int): String {
    val euros = cents / 100
    val rest = cents % 100
    return if (rest == 0) "$euros\u00A0€" else "$euros,${rest.toString().padStart(2, '0')}\u00A0€"
}

/**
 * The fare row's second line, or null for the usual case (one 1h ticket, nothing free):
 * "2 tickets 1h : le trajet dépasse une heure", "Ticket Navette Aéroport", "Gratuit le week-end",
 * "Bac gratuit · 1 ticket 1h"…
 */
fun fareNote(fare: JourneyFare): String? {
    val oneHour = fare.tickets.count { it.ticket == FareTicket.ONE_HOUR }
    val airport = fare.tickets.count { it.ticket == FareTicket.AIRPORT }
    val reasons = fare.freeReasons
    val parts = buildList {
        if (FreeReason.WEEKEND in reasons) add("Gratuit le week-end")
        if (FreeReason.BAC in reasons) add("Bac gratuit")
        if (airport > 0) add(if (airport == 1) "Ticket Navette Aéroport" else "$airport tickets Navette Aéroport")
        when {
            oneHour > 1 -> add("$oneHour tickets 1h")
            oneHour == 1 && (airport > 0 || reasons.isNotEmpty()) -> add("1 ticket 1h")
        }
    }
    if (parts.isEmpty()) return null
    // A second ticket is only ever bought once the first one's hour is over.
    return parts.joinToString(" · ") + if (fare.tickets.size > 1) " : le trajet dépasse une heure" else ""
}
