package com.bustramnantes.app.presentation.disruptions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.domain.model.Favorite
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.app.domain.repository.DisruptionRepository
import com.bustramnantes.app.domain.repository.FavoriteRepository
import com.bustramnantes.app.domain.repository.LineRepository
import com.bustramnantes.app.domain.repository.StopRepository
import com.bustramnantes.app.domain.util.DisruptionKind
import com.bustramnantes.app.domain.util.LineDisplayOrder
import com.bustramnantes.app.domain.util.forFavorites
import com.bustramnantes.app.domain.util.kind
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

/** Which notices the screen lists: those of the user's favourites, or the whole network's. */
enum class DisruptionScope { MINE, ALL }

/**
 * The "Perturbations" screen: [scope] ("Mes lignes · 2" / "Tout le réseau · 28", [mineCount] /
 * [allCount]); [byLine] reveals the line chips ([lineFilters], trams first) narrowing to
 * [selectedLineId]. The notices in force split by kind: [incidents] (one card each, soonest end
 * first) and [works] (compact rows); then [upcoming].
 */
data class DisruptionsUiState(
    val scope: DisruptionScope = DisruptionScope.ALL,
    val mineCount: Int = 0,
    val allCount: Int = 0,
    val hasFavorites: Boolean = false,
    val byLine: Boolean = false,
    val incidents: List<Disruption> = emptyList(),
    val works: List<Disruption> = emptyList(),
    val upcoming: List<Disruption> = emptyList(),
    val lineFilters: List<Line> = emptyList(),
    val selectedLineId: String? = null,
    val linesById: Map<String, Line> = emptyMap(),
    val openDisruption: Disruption? = null,
) {
    val isEmpty: Boolean get() = incidents.isEmpty() && works.isEmpty() && upcoming.isEmpty()
}

sealed interface DisruptionsEvent {
    data class ScopeSelected(val scope: DisruptionScope) : DisruptionsEvent
    data object ByLineToggled : DisruptionsEvent
    data class LineFilterSelected(val lineId: String?) : DisruptionsEvent
    data class DisruptionClicked(val disruption: Disruption) : DisruptionsEvent
    data object DismissDisruption : DisruptionsEvent
}

/** The user's choices on the screen. */
private data class Choices(
    val scope: DisruptionScope?,
    val byLine: Boolean = false,
    val lineId: String? = null,
    val open: Disruption? = null,
)

/** A favourite with the stop it is on (member ids, served lines), for notice relevance. */
data class FavoriteStop(val favorite: Favorite, val stop: Stop?)

@HiltViewModel
class DisruptionsViewModel @Inject constructor(
    private val disruptionRepository: DisruptionRepository,
    lineRepository: LineRepository,
    favoriteRepository: FavoriteRepository,
    stopRepository: StopRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    /** `scope` route arg ("mine" / "all"); none = "Mes lignes" when there are favourites. */
    private val choices = MutableStateFlow(
        Choices(
            scope = when (savedStateHandle.get<String>("scope")) {
                "mine" -> DisruptionScope.MINE
                "all" -> DisruptionScope.ALL
                else -> null
            },
        ),
    )

    private val favoriteStops = favoriteRepository.observeFavorites().map { favorites ->
        favorites.map { FavoriteStop(it, stopRepository.getStopById(it.stopId)) }
    }

    val uiState: StateFlow<DisruptionsUiState> = combine(
        disruptionRepository.disruptions,
        lineRepository.observeLines(),
        favoriteStops,
        choices,
    ) { all, lines, favorites, c -> build(all, lines, favorites, c.scope, c.byLine, c.lineId, c.open, Clock.System.now()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DisruptionsUiState())

    init {
        viewModelScope.launch { disruptionRepository.refreshIfStale() }
    }

    fun onEvent(event: DisruptionsEvent) {
        val c = choices.value
        choices.value = when (event) {
            is DisruptionsEvent.ScopeSelected -> c.copy(scope = event.scope, lineId = null)
            DisruptionsEvent.ByLineToggled -> c.copy(byLine = !c.byLine, lineId = null)
            is DisruptionsEvent.LineFilterSelected -> c.copy(lineId = event.lineId)
            is DisruptionsEvent.DisruptionClicked -> c.copy(open = event.disruption)
            DisruptionsEvent.DismissDisruption -> c.copy(open = null)
        }
    }

    companion object {
        /** The screen's state, pure. [scope] null = "Mes lignes" with favourites, else "Tout le réseau". */
        internal fun build(
            all: List<Disruption>,
            lines: List<Line>,
            favorites: List<FavoriteStop>,
            scope: DisruptionScope?,
            byLine: Boolean,
            lineId: String?,
            open: Disruption?,
            now: Instant,
        ): DisruptionsUiState {
            val live = all.filterNot { it.isOverAt(now) }
            val mine = live.forFavorites(
                favorites.map { it.favorite },
                memberIdsOf = { f -> favorites.first { it.favorite == f }.stop?.memberIds ?: listOf(f.stopId) },
                servedLineIdsOf = { f -> favorites.first { it.favorite == f }.stop?.linkedLines?.map { Line.idFor(it) }.orEmpty() },
                now = now,
            )
            val effectiveScope = scope ?: if (favorites.isNotEmpty()) DisruptionScope.MINE else DisruptionScope.ALL
            val inScope = if (effectiveScope == DisruptionScope.MINE) mine else live
            val concerned = inScope.flatMapTo(HashSet()) { it.lineIds }
            val selected = lineId?.takeIf { byLine && it in concerned }
            val shown = if (selected == null) inScope else inScope.filter { it.concernsLine(selected) }
            val (inForce, upcoming) = shown.partition { it.isActiveAt(now) }
            val (works, incidents) = inForce.partition { it.kind(now) == DisruptionKind.WORKS }
            fun endOf(d: Disruption) = d.periods.firstOrNull { it.contains(now) }?.end ?: d.periods.mapNotNull { it.end }.minOrNull() ?: Instant.DISTANT_FUTURE
            return DisruptionsUiState(
                scope = effectiveScope,
                mineCount = mine.size,
                allCount = live.size,
                hasFavorites = favorites.isNotEmpty(),
                byLine = byLine,
                incidents = incidents.sortedBy(::endOf),
                works = works.sortedBy(::endOf),
                upcoming = upcoming.sortedBy { it.nextStartAfter(now) ?: Instant.DISTANT_FUTURE },
                lineFilters = lines.filter { it.id in concerned }.sortedWith(LineDisplayOrder),
                selectedLineId = selected,
                linesById = lines.associateBy { it.id },
                openDisruption = open,
            )
        }
    }
}
