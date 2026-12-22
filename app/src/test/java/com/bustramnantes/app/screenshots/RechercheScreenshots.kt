package com.bustramnantes.app.screenshots

import com.bustramnantes.app.domain.model.AddressResult
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.RecentSearch
import com.bustramnantes.app.domain.model.RecentSearchType
import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.domain.usecase.nearby.NearbyStop
import com.bustramnantes.app.domain.usecase.search.StopSearchResult
import com.bustramnantes.app.presentation.common.navigation.SearchPrefillTarget
import com.bustramnantes.app.presentation.search.RecentEntry
import com.bustramnantes.app.presentation.search.SearchUiState

/** Hand-made search states for [ScreenshotTest], close to `Recherche.dc.html` and `Recherche-Vide.dc.html`. */
internal object RechercheScreenshots {
    private val t1 = SampleNetwork.line("1")
    private val t2 = SampleNetwork.line("2")
    private val t3 = SampleNetwork.line("3")
    private val c2 = SampleNetwork.line("C2")
    private val c3 = SampleNetwork.line("C3")
    private val l10 = SampleNetwork.line("10")
    private val l12 = SampleNetwork.line("12")
    private val l23 = SampleNetwork.line("23")
    private val l26 = SampleNetwork.line("26")

    private fun stop(id: String, name: String, lines: List<Line>, favorite: Boolean = false) =
        StopSearchResult(Stop(id, name, 47.2, -1.55, lines.map { it.shortName }, false), lines, favorite)

    val typed = SearchUiState(
        query = "Commer",
        lineResults = listOf(SampleNetwork.line("C3", "Commerce - Armor")),
        stopResults = listOf(
            stop("c", "Commerce", listOf(t1, t2, t3, c2, c3), favorite = true),
            stop("pc", "Place du Commerce", listOf(l23)),
        ),
        addressResults = listOf(
            AddressResult("Place du Commerce 44000 Nantes", "Nantes", 47.21, -1.56),
            AddressResult("Passage du Commerce 44000 Nantes", "Nantes", 47.21, -1.56),
            AddressResult("12 Rue du Commerce Prolongée, Zone Artisanale des Hauts de Couëron 44220 Couëron", "Couëron", 47.21, -1.56),
        ),
    )

    val empty = SearchUiState(
        favorites = listOf(stop("lj", "Léon Jost", listOf(l26), true), stop("rp", "Rond-Point de Rennes", listOf(c2, l10, l12, l23), true)),
        recents = listOf(
            RecentEntry(RecentSearch(1, "La Chapelle Centre", RecentSearchType.STOP, "lcc", null, null, 0), stop("lcc", "La Chapelle Centre", listOf(l10))),
            RecentEntry(RecentSearch(2, "12 Avenue Camus 44000 Nantes", RecentSearchType.ADDRESS, null, 47.2, -1.57, 0), null),
        ),
        nearby = listOf(
            NearbyStop(stop("sj", "St-Jean-Baptiste de la Salle", listOf(l10, l23)), 240),
            NearbyStop(stop("mi", "Michelet", listOf(t2, l10, l23)), 1234),
        ),
    )

    val pick = empty.copy(pick = SearchPrefillTarget.ARRIVE, canUseLocation = true)
}
