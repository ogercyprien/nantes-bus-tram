package com.bustramnantes.app.domain.usecase.search

import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.app.domain.repository.FavoriteRepository
import com.bustramnantes.app.domain.repository.LineRepository
import com.bustramnantes.app.domain.repository.StopRepository
import com.bustramnantes.app.domain.util.LineDisplayOrder
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * A single stop search result row, joined with the [Line]s it serves (for the badges) and whether
 * it is one of the user's favourites (the star disc instead of the stop disc).
 */
data class StopSearchResult(
    val stop: Stop,
    val lines: List<Line>,
    val isFavorite: Boolean,
)

/**
 * Output of [SearchStopsUseCase].
 *
 * @property favorites the favourite stops, in the order of the favourites - only for a blank query
 *   (the search screen's "Favoris" section); empty for a typed one.
 * @property matches the stops matching a typed query in the repository's order (by distance when
 *   the position is known, else by name), favourites included and flagged; empty for a blank one.
 */
data class StopSearchResults(
    val favorites: List<StopSearchResult>,
    val matches: List<StopSearchResult>,
)

/**
 * The search screen's stop results: joins [StopRepository.searchStops] matches with [LineRepository]
 * line data for the badges and flags the user's favourites ([FavoriteRepository]).
 *
 * A blank query lists the favourite stops only (no catalogue dump). A typed query lists its matches,
 * and a favourite appears only when its name matches, in its normal place, flagged
 * [StopSearchResult.isFavorite] - favourites are no longer pinned whatever the query.
 *
 * Everything is local (the bundled or downloaded network, Room), so this is safe to re-run on every
 * keystroke; callers cancel/replace the previous invocation's coroutine (see `SearchViewModel`).
 */
class SearchStopsUseCase @Inject constructor(
    private val stopRepository: StopRepository,
    private val lineRepository: LineRepository,
    private val favoriteRepository: FavoriteRepository,
) {

    suspend operator fun invoke(
        query: String,
        userLat: Double? = null,
        userLon: Double? = null,
    ): StopSearchResults {
        // A stop's linkedLines are line SHORT NAMES ("10", "C2"), so index the catalog by shortName
        // (Line.id is the full GTFS id `FR_NAOLIB:Line:<short>`).
        val linesByShortName = linesByShortName()
        // A favorite may hold any member id of a merged stop: resolve to the displayed stop first.
        val favoriteStops = favoriteRepository.observeFavorites().first()
            .map { it.stopId }
            .distinct()
            .mapNotNull { stopRepository.getStopById(it) }
            .distinctBy { it.id }

        if (query.isBlank()) {
            return StopSearchResults(
                favorites = favoriteStops.map { stop -> stop.toStopSearchResult(linesByShortName, isFavorite = true) },
                matches = emptyList(),
            )
        }
        val favoriteIds = favoriteStops.mapTo(HashSet()) { it.id }
        val matches = stopRepository.searchStops(query, userLat, userLon)
            .map { stop -> stop.toStopSearchResult(linesByShortName, isFavorite = stop.id in favoriteIds) }
        return StopSearchResults(favorites = emptyList(), matches = matches)
    }

    /**
     * The row of one stop (a recent search), or `null` when the id no longer resolves; any member id
     * of a merged stop resolves to the displayed stop.
     */
    suspend fun resultFor(stopId: String, favoriteStopIds: Set<String>): StopSearchResult? {
        val stop = stopRepository.getStopById(stopId) ?: return null
        return stop.toStopSearchResult(linesByShortName(), isFavorite = stop.id in favoriteStopIds)
    }

    private suspend fun linesByShortName(): Map<String, Line> =
        lineRepository.observeLines().first().associateBy { it.shortName }
}

/**
 * Builds a [StopSearchResult] from a [Stop], resolving its [Stop.linkedLines] short names against
 * [linesByShortName] for badge rendering (unresolved lines are simply dropped). Shared by every
 * surface that renders search-result-style rows ([SearchStopsUseCase] and
 * [com.bustramnantes.app.domain.usecase.nearby.GetNearbyStopsUseCase]) so the join isn't duplicated.
 *
 * The lines come in [LineDisplayOrder] (trams first), so every stop row's badges agree.
 *
 * The catalog MUST be keyed by line **short name** (e.g. "C2", "10"), not [Line.id]: `linkedLines`
 * holds short names, so an id-keyed map would never match and rows would render with no badges.
 */
internal fun Stop.toStopSearchResult(
    linesByShortName: Map<String, Line>,
    isFavorite: Boolean,
): StopSearchResult = StopSearchResult(
    stop = this,
    lines = linkedLines.mapNotNull { linesByShortName[it] }.sortedWith(LineDisplayOrder),
    isFavorite = isFavorite,
)
