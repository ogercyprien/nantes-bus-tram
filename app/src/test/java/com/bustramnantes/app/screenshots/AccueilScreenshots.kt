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
import com.bustramnantes.app.domain.usecase.nearby.NearbyStop
import com.bustramnantes.app.domain.usecase.search.StopSearchResult
import com.bustramnantes.app.domain.util.DepartureGroup
import com.bustramnantes.app.presentation.home.FavoriteCardUiState
import com.bustramnantes.app.presentation.home.HomeDisruptionsUiState
import com.bustramnantes.app.presentation.home.HomeNearbyUiState
import com.bustramnantes.app.presentation.home.HomeUiState
import kotlinx.datetime.Clock
import kotlin.time.Duration.Companion.minutes

/** Hand-made Accueil states for [ScreenshotTest], close to the design's `Accueil.dc.html`. */
internal object AccueilScreenshots {
    private val now = Clock.System.now()

    private val tram2 = Line("FR_NAOLIB:Line:2", "2", "", "E2001A", "FFFFFF", TransportMode.TRAM)
    private val c1 = Line("FR_NAOLIB:Line:C1", "C1", "", "C8102E", "FFFFFF", TransportMode.BUS)
    private val c2 = Line("FR_NAOLIB:Line:C2", "C2", "", "F39200", "FFFFFF", TransportMode.BUS)
    private val l26 = Line("FR_NAOLIB:Line:26", "26", "", "8DB63C", "FFFFFF", TransportMode.BUS)
    private val l10 = Line("FR_NAOLIB:Line:10", "10", "", "0072BC", "FFFFFF", TransportMode.BUS)
    private val l23 = Line("FR_NAOLIB:Line:23", "23", "", "A05EB5", "FFFFFF", TransportMode.BUS)

    private fun departures(line: Line, direction: Direction, vararg minutes: Int, realtime: Boolean = true) = minutes.map {
        Departure(line.id, line.shortName, "", "#${line.color}", "#${line.textColor}", line.mode, direction, now + it.minutes, now + it.minutes, isRealtime = realtime)
    }

    private fun group(line: Line, direction: Direction, deps: List<Departure>) =
        DepartureGroup(line.id, line.shortName, "", "#${line.color}", "#${line.textColor}", line.mode, direction, deps)

    private fun favorite(id: String, type: FavoriteType, stop: String, line: Line?, direction: Direction?) = Favorite(
        id, type, "FR_NAOLIB:StopPlace:$id", stop, line?.id, line?.shortName, line?.color, line?.textColor,
        direction?.code, direction?.name, 0, 0,
    )

    private val works = Disruption("w", "Travaux secteur Île de Nantes", "", null, emptyList(), listOf(DisruptionTarget(l26.id, null)), DisruptionCause.CONSTRUCTION)
    private val parcel = Disruption("p", "Colis suspect", "", null, emptyList(), listOf(DisruptionTarget(c2.id, null)), DisruptionCause.OTHER)

    private val toRegion = Direction("0", "Hôtel de Région")
    private val toGareSud = Direction("1", "Gare Sud")
    private val toChantenay = Direction("0", "Gare de Chantenay")
    private val toHaluchere = Direction("1", "Haluchère - Batignolles")

    val content = HomeUiState.Content(
        cards = listOf(
            FavoriteCardUiState(
                favorite = favorite("1", FavoriteType.STOP_LINE_DIRECTION, "Léon Jost", l26, toRegion),
                groups = listOf(group(l26, toRegion, departures(l26, toRegion, 1, 18, 38))),
                lastUpdated = now, lineMode = TransportMode.BUS, disruptions = listOf(works), disruptedLineIds = setOf(l26.id),
            ),
            FavoriteCardUiState(
                favorite = favorite("2", FavoriteType.STOP_LINE_DIRECTION, "Rond-Point de Rennes", c2, toGareSud),
                groups = listOf(group(c2, toGareSud, departures(c2, toGareSud, 8, 18, 28))),
                lastUpdated = now, lineMode = TransportMode.BUS, disruptions = listOf(parcel),
            ),
            FavoriteCardUiState(
                favorite = favorite("3", FavoriteType.STOP_LINE, "Chanzy", c1, null),
                groups = listOf(
                    group(c1, toChantenay, departures(c1, toChantenay, 5, 16, 27)),
                    group(c1, toHaluchere, departures(c1, toHaluchere, 74, 95, realtime = false)),
                ),
                lastUpdated = now, lineMode = TransportMode.BUS,
            ),
            FavoriteCardUiState(
                favorite = favorite("4", FavoriteType.STOP, "Commerce", null, null),
                groups = listOf(
                    group(tram2, Direction("0", "Orvault Grand Val"), departures(tram2, Direction("0", "Orvault Grand Val"), 2, 9)),
                    group(c1, toChantenay, departures(c1, toChantenay, 4, 14)),
                    group(l23, Direction("1", "Île de Nantes"), departures(l23, Direction("1", "Île de Nantes"), 6)),
                    group(l10, Direction("0", "Guist'hau"), departures(l10, Direction("0", "Guist'hau"), 11)),
                    group(c2, toGareSud, departures(c2, toGareSud, 13)),
                ),
                lastUpdated = now,
            ),
        ),
    )

    val disruptions = HomeDisruptionsUiState(count = 2, lines = listOf(c2, l26))

    val nearby = HomeNearbyUiState.Stops(
        listOf(
            NearbyStop(StopSearchResult(Stop("a", "St-Jean-Baptiste de la Salle", 0.0, 0.0, emptyList(), false), listOf(l10, l23), false), 240),
            NearbyStop(StopSearchResult(Stop("b", "Michelet", 0.0, 0.0, emptyList(), false), listOf(tram2, l10, l23, c1, c2, l26), false), 1234),
        ),
    )
}
