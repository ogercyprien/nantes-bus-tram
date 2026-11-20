package com.bustramnantes.app.presentation.home

import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.domain.model.Favorite
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.domain.usecase.nearby.NearbyStop
import com.bustramnantes.app.domain.util.DepartureGroup
import kotlinx.datetime.Instant

/**
 * Accueil's favourites, exposed by [HomeViewModel] as a single `StateFlow`. The disruption banner
 * ([HomeDisruptionsUiState]) and the nearby section ([HomeNearbyUiState]) have their own flows:
 * they show in every state.
 */
sealed interface HomeUiState {

    /** Initial state, before the first favorites emission has been observed. */
    data object Loading : HomeUiState

    /** No favorites saved yet - drives the empty state ("Ajoutez vos arrêts en favori…"). */
    data object Empty : HomeUiState

    data class Content(
        /** One entry per favorite, in display order (`Favorite.position`). */
        val cards: List<FavoriteCardUiState>,
        /** `true` while a manual (pull-to-refresh) refresh is in flight. */
        val isRefreshing: Boolean = false,
        /**
         * `true` while "Modifier" mode is active: the cards become compact rows with up/down,
         * edit and delete buttons, and the search field, banner and nearby section are hidden.
         */
        val isEditMode: Boolean = false,
        /** Id of the favorite whose long-press context menu is currently open, if any. */
        val menuOpenFavoriteId: String? = null,
    ) : HomeUiState
}

/**
 * The banner "2 perturbations sur vos lignes": the notices of the user's favourites, never the
 * whole network's ([count] = distinct notices over every card). `count == 0`: no banner.
 *
 * @property lines the lines those notices name, for the badges of the banner, trams first.
 */
data class HomeDisruptionsUiState(
    val count: Int = 0,
    val lines: List<Line> = emptyList(),
)

/** Accueil's "À proximité" section. */
sealed interface HomeNearbyUiState {
    /** Position unknown (or not looked up yet): the section is not shown. */
    data object Hidden : HomeNearbyUiState

    /** No location permission: one row inviting to allow it, with an "Autoriser" button. */
    data object NeedsPermission : HomeNearbyUiState

    /** The nearest stops, nearest first. */
    data class Stops(val stops: List<NearbyStop>) : HomeNearbyUiState
}

/** Per-card departures state (card layout). */
data class FavoriteCardUiState(
    val favorite: Favorite,
    /** The favorite's departures by line + direction, see `FavoriteDepartures.groups`. */
    val groups: List<DepartureGroup> = emptyList(),
    /** `true` when the last live fetch for this favorite's stop failed (e.g. offline). */
    val isError: Boolean = false,
    val lastUpdated: Instant? = null,
    /** Bus vs. tram, for the header [com.bustramnantes.app.presentation.common.components.LineBadge] shape. */
    val lineMode: TransportMode? = null,
    /** Notices relevant to this favorite (see `forFavorite`), most relevant first. */
    val disruptions: List<Disruption> = emptyList(),
    /** Lines with one of [disruptions] in force now - an amber dot on their badges. */
    val disruptedLineIds: Set<String> = emptySet(),
) {
    /** At least one departure of the card is followed in real time. */
    val hasRealtime: Boolean get() = groups.any { group -> group.departures.any { it.isRealtime } }
}
