package com.bustramnantes.app.screenshots

import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.app.domain.model.TimeSourceType
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.presentation.itinerary.DepartureTimeLabel
import com.bustramnantes.app.presentation.itinerary.RideDepartures
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Duration.Companion.minutes

/**
 * The fare screenshots' journeys (made up, real line colours): a weekday journey over an hour (two
 * 1h tickets) whose card has a long boarding stop and an arrive-by margin - the price must stay
 * visible -, and a Saturday one with a bac, a train and the airport shuttle (free rides + 10 €).
 */
internal object FareScreenshots {
    private val zone = TimeZone.of("Europe/Paris")
    private fun at(day: Int, hour: Int, minute: Int) = LocalDateTime(2026, 12, day, hour, minute).toInstant(zone)

    private fun ride(line: String, color: String, text: String, mode: TransportMode, boarding: Instant, minutes: Int, direction: String) =
        JourneySection.Transit(
            lineId = "FR_NAOLIB:Line:$line", lineNumber = line, lineColor = color, lineTextColor = text,
            transportMode = mode, directionName = direction, concernedStops = emptyList(), tripGeometryWkt = "",
            timeSourceType = TimeSourceType.THEORICAL, departureTime = boarding, arrivalTime = boarding + minutes.minutes,
        )

    private fun walk(minutes: Int) = JourneySection.Walking(emptyList(), 0.0, minutes * 60, minutes * 75)

    private fun journey(vararg sections: JourneySection): Journey {
        val rides = sections.filterIsInstance<JourneySection.Transit>()
        val start = rides.first().departureTime
        val end = rides.last().arrivalTime
        return Journey(sections.toList(), (end - start).inWholeSeconds.toInt(), start, end, rides.size - 1)
    }

    /** Thursday 10 December: tram 1, bus 23, then the C6 70 min after the first boarding. */
    val overAnHour: Journey by lazy {
        val t = at(10, 17, 41)
        journey(
            walk(4),
            ride("1", "007a45", "ffffff", TransportMode.TRAM, t, 25, "Jamet"),
            walk(2),
            ride("23", "0bbbef", "ffffff", TransportMode.BUS, t + 30.minutes, 30, "Haluchère - Batignolles"),
            walk(3),
            ride("C6", "a877b2", "ffffff", TransportMode.BUS, t + 70.minutes, 15, "Hermeland"),
            walk(5),
        )
    }

    /** The card's first-ride line, with the longest kind of stop name. */
    val overAnHourDepartures = RideDepartures(
        stopName = "Chantrerie - Grandes Ecoles",
        own = DepartureTimeLabel("17:41", isRealtime = false, isSuspectedPhantom = false),
        following = listOf(DepartureTimeLabel("17:51", isRealtime = false, isSuspectedPhantom = false)),
    )

    /** Saturday 12 December: bac B1, a TER, then the airport shuttle. */
    val weekendAirport: Journey by lazy {
        val t = at(12, 9, 0)
        journey(
            ride("B1", "2581c4", "ffffff", TransportMode.BAC, t, 10, "Indret"),
            walk(6),
            ride("TER C2", "1b4e9b", "ffffff", TransportMode.TRAIN, t + 25.minutes, 12, "Nantes"),
            walk(4),
            ride("NA", "a1daf8", "000000", TransportMode.BUS, t + 50.minutes, 25, "Aéroport"),
        )
    }
}
