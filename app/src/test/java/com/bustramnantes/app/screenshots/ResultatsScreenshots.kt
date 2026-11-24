package com.bustramnantes.app.screenshots

import com.bustramnantes.app.domain.model.ConcernedStop
import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.app.domain.model.TimeSourceType
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.presentation.itinerary.DepartureTimeLabel
import com.bustramnantes.app.presentation.itinerary.RideDepartures
import kotlinx.datetime.Instant

/** Hand-made results for [ScreenshotTest], close to `Itineraires.dc.html`. */
internal object ResultatsScreenshots {
    private fun t(hm: String) = Instant.parse("2026-11-19T$hm:00+01:00")

    private fun ride(line: String, color: String, mode: TransportMode, from: String, to: String, dep: String, arr: String) =
        JourneySection.Transit(
            lineId = "FR_NAOLIB:Line:$line", lineNumber = line, lineColor = color, lineTextColor = "FFFFFF", transportMode = mode,
            directionName = "", concernedStops = listOf(ConcernedStop(from, from, 0.0, 0.0, null), ConcernedStop(to, to, 0.0, 0.0, null)),
            tripGeometryWkt = "", timeSourceType = TimeSourceType.REALTIME, departureTime = t(dep), arrivalTime = t(arr),
        )

    private fun walk(min: Int) = JourneySection.Walking(emptyList(), 0.0, min * 60, min * 70)

    val direct = Journey(listOf(walk(3), ride("1", "009A44", TransportMode.TRAM, "Commerce", "Gare Nord", "17:44", "17:51")), 600, t("17:41"), t("17:51"), 0)
    val transfer = Journey(
        listOf(walk(2), ride("C1", "C8102E", TransportMode.BUS, "Chanzy", "Commerce", "17:40", "17:46"), walk(1), ride("2", "E2001A", TransportMode.TRAM, "Commerce", "Gare Nord", "17:49", "17:53")),
        900, t("17:38"), t("17:53"), 1,
    )
    val directRuns = RideDepartures(
        "Commerce",
        DepartureTimeLabel("17:44", true, false, 0),
        listOf(DepartureTimeLabel("17:51", true, false, 1), DepartureTimeLabel("17:58", false, false, null), DepartureTimeLabel("18:05", false, true, null)),
    )
}
