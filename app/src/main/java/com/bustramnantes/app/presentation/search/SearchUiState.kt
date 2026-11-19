package com.bustramnantes.app.presentation.search

import com.bustramnantes.app.domain.model.AddressResult
import com.bustramnantes.app.domain.model.RecentSearch
import com.bustramnantes.app.domain.usecase.search.StopSearchResult

/**
 * Sub-mode of the search screen. Adresse mode is reached from Arrêt mode via the "Rechercher une
 * adresse" button and returns to it.
 */
enum class StopAddressSubMode { STOP, ADDRESS }

/** Single source of truth backing [SearchScreen]. */
data class SearchUiState(
    val stopAddressSubMode: StopAddressSubMode = StopAddressSubMode.STOP,
    val stopQuery: String = "",
    val addressQuery: String = "",
    val isAddressSearching: Boolean = false,
    val recentSearches: List<RecentSearch> = emptyList(),
    val favoriteStopResults: List<StopSearchResult> = emptyList(),
    val stopResults: List<StopSearchResult> = emptyList(),
    val addressResults: List<AddressResult> = emptyList(),
)
