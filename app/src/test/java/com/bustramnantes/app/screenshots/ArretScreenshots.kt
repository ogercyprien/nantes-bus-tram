package com.bustramnantes.app.screenshots

import com.bustramnantes.app.domain.model.Departure
import com.bustramnantes.app.domain.model.Direction
import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.domain.model.DisruptionCause
import com.bustramnantes.app.domain.model.DisruptionTarget
import com.bustramnantes.app.domain.model.Favorite
import com.bustramnantes.app.domain.model.FavoriteType
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.domain.util.DepartureGroup
import com.bustramnantes.app.domain.util.StopDisruptions
import com.bustramnantes.app.presentation.stop.RealtimeStatus
import com.bustramnantes.app.presentation.stop.StopDetailUiState
import kotlinx.datetime.Clock
import kotlin.time.Duration.Companion.minutes

/** A hand-made stop sheet for [ScreenshotTest], close to `Arret.dc.html`. */
internal object ArretScreenshots {
    private val now = Clock.System.now()
    private val c1 = Line("FR_NAOLIB:Line:C1", "C1", "Gare de Chantenay - Haluchère", "C8102E", "FFFFFF", TransportMode.BUS)
    private val t2 = Line("FR_NAOLIB:Line:2", "2", "Orvault Grand Val - Trocardière", "E2001A", "FFFFFF", TransportMode.TRAM)
    private val l23 = Line("FR_NAOLIB:Line:23", "23", "", "A05EB5", "FFFFFF", TransportMode.BUS)

    private fun group(line: Line, code: String, name: String, vararg min: Int, rt: Boolean = true) = DepartureGroup(
        line.id, line.shortName, line.longName, "#${line.color}", "#${line.textColor}", line.mode, Direction(code, name),
        min.map { Departure(line.id, line.shortName, line.longName, "#${line.color}", "#${line.textColor}", line.mode, Direction(code, name), now + it.minutes, now + it.minutes, isRealtime = rt) },
    )

    val state = StopDetailUiState(
        stopId = "FR_NAOLIB:StopPlace:1",
        isLoadingStop = false,
        stop = Stop("FR_NAOLIB:StopPlace:1", "Chanzy", 47.22, -1.54, listOf("2", "C1", "23"), true),
        stopLines = listOf(c1, l23, t2),
        isLoadingDepartures = false,
        departureGroups = listOf(
            group(t2, "0", "Orvault Grand Val", 2, 9, 16),
            group(t2, "1", "Trocardière", 4, 11),
            group(c1, "0", "Gare de Chantenay", 5, 16, 27),
            group(c1, "1", "Haluchère - Batignolles", 7, 18, 29),
            group(l23, "0", "Île de Nantes", 74, 95, rt = false),
        ),
        realtimeStatus = RealtimeStatus.Live(now.toEpochMilliseconds()),
        disruptions = StopDisruptions(
            atStop = listOf(Disruption("d1", "Arrêt déplacé rue Saint-Clément", "", null, emptyList(), listOf(DisruptionTarget(null, "x")), DisruptionCause.CONSTRUCTION)),
            onLines = listOf(Disruption("d2", "Colis suspect", "", null, emptyList(), listOf(DisruptionTarget(c1.id, null)), DisruptionCause.OTHER)),
        ),
        disruptedLineIds = setOf(c1.id),
        linesById = listOf(c1, t2, l23).associateBy { it.id },
        favoritesForStop = listOf(Favorite("f", FavoriteType.STOP_LINE, "FR_NAOLIB:StopPlace:1", "Chanzy", c1.id, "C1", c1.color, c1.textColor, null, null, 0, 0)),
    )
}
