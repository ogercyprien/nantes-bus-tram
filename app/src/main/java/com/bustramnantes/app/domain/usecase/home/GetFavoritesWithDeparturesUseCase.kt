package com.bustramnantes.app.domain.usecase.home

import com.bustramnantes.app.domain.model.Departure
import com.bustramnantes.app.domain.model.Favorite
import com.bustramnantes.app.domain.model.FavoriteType
import com.bustramnantes.app.domain.model.ServedLine
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.domain.repository.LineRepository
import com.bustramnantes.app.domain.repository.RealtimeBoardRepository
import com.bustramnantes.app.domain.repository.RealtimePriority
import com.bustramnantes.app.domain.repository.TimetableRepository
import com.bustramnantes.app.domain.util.DepartureGroup
import com.bustramnantes.app.domain.util.buildDepartureGroups
import com.bustramnantes.app.domain.util.toDepartureGroups
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

/** Per-favorite live departures + resolved line mode for the Home dashboard. */
data class FavoriteDepartures(
    val favorite: Favorite,
    /**
     * [favorite]'s departures grouped by line + direction, each group sorted soonest first and
     * capped to [GetFavoritesWithDeparturesUseCase.MAX_DEPARTURES_PER_GROUP]:
     * - [FavoriteType.STOP_LINE_DIRECTION]: that one group (empty = no departure to come);
     * - [FavoriteType.STOP_LINE]: one group per direction of the line at the stop, an empty one
     *   for a served direction with nothing to come, in direction-name order;
     * - [FavoriteType.STOP]: one group per line + direction with a departure, soonest first.
     */
    val groups: List<DepartureGroup>,
    /** `true` when the live fetch for [favorite]'s stop failed (e.g. offline). */
    val isError: Boolean,
    val fetchedAt: Instant,
    /**
     * [TransportMode] for [Favorite.lineId], resolved from the local line cache purely to pick the
     * correct [com.bustramnantes.app.presentation.common.components.LineBadge] shape (circular bus
     * pill vs. taller tram pill) - `null` for [FavoriteType.STOP] favorites (no single
     * line) or if the line cache has no entry for it.
     */
    val lineMode: TransportMode?,
) {
    /** Every departure of every group, soonest first (the widget's flat list). */
    val departures: List<Departure>
        get() = groups.flatMap { it.departures }.sortedBy { it.nextDepartedTime }
}

/**
 * Assembles everything a Home favorite card needs to render:
 *
 * - Departure boards from [RealtimeBoardRepository] - one shared real-time request for all favorite
 *   stops - filtered down to each favorite's own granularity and grouped by line + direction (see
 *   [FavoriteDepartures.groups]); a line favorite's served directions come from the network
 *   ([TimetableRepository.getServedLines], local) so a direction with nothing to come still shows.
 * - The favorite's line [TransportMode] (bus vs. tram), resolved via [LineRepository] since
 *   [Favorite] itself only stores color/short-name/text-color, not the mode needed to pick the
 *   right badge shape.
 *
 * [HomeViewModel] drives its own loop (every 30 s, or as soon as [updates] fires) and calls this as a
 * plain suspend batch, which also makes pull-to-refresh a trivial "call it once more".
 */
class GetFavoritesWithDeparturesUseCase @Inject constructor(
    private val realtime: RealtimeBoardRepository,
    private val lineRepository: LineRepository,
    private val timetableRepository: TimetableRepository,
) {
    /** Fires after each real-time fetch - Home re-asks then instead of waiting for its 30 s tick. */
    val updates: Flow<Unit> get() = realtime.updates

    /**
     * @param awaitRealtimeMs when > 0, wait up to that long for a SIRI fetch covering the favorites'
     * stops (the widget refresh, which runs every ~5 min and would otherwise mostly show provisional
     * boards); 0 = return the best boards available right now (Home, which re-asks on [updates]).
     */
    suspend operator fun invoke(favorites: List<Favorite>, awaitRealtimeMs: Long = 0): List<FavoriteDepartures> = coroutineScope {
        val now = Clock.System.now()
        val stopIds = favorites.map { it.stopId }.distinct()
        // One shared request for every favorite stop (SIRI batches all their quays in one call).
        val boards = if (awaitRealtimeMs > 0) {
            realtime.awaitRealtime(stopIds, RealtimePriority.FAVORITES, awaitRealtimeMs)
        } else {
            realtime.boards(stopIds, RealtimePriority.FAVORITES)
        }

        val lineModeById = favorites
            .mapNotNull { it.lineId }
            .distinct()
            .associateWith { lineId -> async { lineRepository.getLineById(lineId)?.mode } }
            .mapValues { (_, deferred) -> deferred.await() }

        // Served lines are only needed for line favorites (a direction with no departure to come).
        val servedByStopId = favorites
            .filter { it.type != FavoriteType.STOP }
            .map { it.stopId }
            .distinct()
            .associateWith { stopId -> async { runCatching { timetableRepository.getServedLines(stopId) }.getOrDefault(emptyList()) } }
            .mapValues { (_, deferred) -> deferred.await() }

        favorites.map { favorite ->
            val board = boards[favorite.stopId]
            val departures = board?.departures?.filter { departure -> matchesFavorite(favorite, departure) }.orEmpty()
            FavoriteDepartures(
                favorite = favorite,
                groups = groupsFor(favorite, departures, servedByStopId[favorite.stopId].orEmpty()),
                isError = board == null,
                fetchedAt = now,
                lineMode = favorite.lineId?.let { lineModeById[it] },
            )
        }
    }

    private fun matchesFavorite(favorite: Favorite, departure: Departure): Boolean = when (favorite.type) {
        FavoriteType.STOP -> true
        FavoriteType.STOP_LINE -> departure.lineId == favorite.lineId
        FavoriteType.STOP_LINE_DIRECTION ->
            departure.lineId == favorite.lineId && departure.direction.code == favorite.direction
    }

    companion object {
        /**
         * Departures kept per line + direction: the large one and the two after it, plus one in
         * case a suspected phantom comes first (it is shown struck through and never counts).
         */
        const val MAX_DEPARTURES_PER_GROUP = 4

        /** The groups of one favorite, see [FavoriteDepartures.groups]. Pure. */
        fun groupsFor(favorite: Favorite, departures: List<Departure>, served: List<ServedLine>): List<DepartureGroup> =
            when (favorite.type) {
                FavoriteType.STOP -> departures
                    .toDepartureGroups(MAX_DEPARTURES_PER_GROUP)
                    .sortedBy { group -> group.departures.first().nextDepartedTime }
                FavoriteType.STOP_LINE, FavoriteType.STOP_LINE_DIRECTION -> {
                    val servedLine = served
                        .filter { it.lineId == favorite.lineId }
                        .map { line ->
                            if (favorite.type == FavoriteType.STOP_LINE) {
                                line
                            } else {
                                line.copy(directions = line.directions.filter { it.code == favorite.direction })
                            }
                        }
                    buildDepartureGroups(servedLine, departures, MAX_DEPARTURES_PER_GROUP)
                }
            }
    }
}
