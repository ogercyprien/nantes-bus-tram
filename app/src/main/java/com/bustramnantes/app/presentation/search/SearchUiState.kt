package com.bustramnantes.app.presentation.search

import com.bustramnantes.app.domain.model.AddressResult
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.usecase.nearby.NearbyStop
import com.bustramnantes.app.domain.usecase.search.StopSearchResult
import com.bustramnantes.app.presentation.common.navigation.SearchPrefillTarget

/**
 * Single source of truth backing [SearchScreen]: one field for stops and addresses.
 *
 * Empty field: [favorites], [recents], [nearby]. Typed query: [stopResults], [lineResults] and
 * [addressResults] filtered by [scope].
 */
data class SearchUiState(
    val query: String = "",
    val scope: SearchScope = SearchScope.ALL,
    /** Favourite stops (blank query only), in the order of the favourites. */
    val favorites: List<StopSearchResult> = emptyList(),
    /** Recent searches that are not a favourite stop, at most [MAX_RECENTS]. */
    val recents: List<RecentEntry> = emptyList(),
    /** The nearest stops when the position is known. */
    val nearby: List<NearbyStop> = emptyList(),
    val stopResults: List<StopSearchResult> = emptyList(),
    val addressResults: List<AddressResult> = emptyList(),
    /** Lines matching the query ([searchLines]). */
    val lineResults: List<Line> = emptyList(),
    /** A Géoplateforme request is running (spinner in the "Adresses" header). */
    val isAddressSearching: Boolean = false,
    /** The last address request failed (offline): the section says so, stop results stay. */
    val addressError: Boolean = false,
    /** Pick mode: the itinerary field the chosen place goes back to; `null` = open the result. */
    val pick: SearchPrefillTarget? = null,
    /** Location is allowed: pick mode offers "Ma position". */
    val canUseLocation: Boolean = false,
) {
    /** The field is empty: favourites, recents and nearby stops are shown. */
    val isBlank: Boolean get() = query.isBlank()

    /** Stop rows shown for the current [scope]. */
    val visibleStops: List<StopSearchResult>
        get() = if (isBlank || scope == SearchScope.ADDRESSES || scope == SearchScope.LINES) emptyList() else stopResults

    /** Line rows shown for the current [scope] ([LINES_UNDER_ALL] under "Tout"; none in pick mode). */
    val visibleLines: List<Line>
        get() = when {
            isBlank || pick != null || scope == SearchScope.STOPS || scope == SearchScope.ADDRESSES -> emptyList()
            scope == SearchScope.ALL -> lineResults.take(LINES_UNDER_ALL)
            else -> lineResults
        }

    /** Address rows shown for the current [scope] ([ADDRESSES_UNDER_ALL] under "Tout"). */
    val visibleAddresses: List<AddressResult>
        get() = when {
            isBlank || scope == SearchScope.STOPS || scope == SearchScope.LINES -> emptyList()
            scope == SearchScope.ALL -> addressResults.take(ADDRESSES_UNDER_ALL)
            else -> addressResults
        }

    /** The "Adresses" section shows (results, a spinner or an error) for this query and scope. */
    val showsAddressSection: Boolean
        get() = !isBlank && scope != SearchScope.STOPS && scope != SearchScope.LINES && query.trim().length >= ADDRESS_MIN_CHARS &&
            (visibleAddresses.isNotEmpty() || isAddressSearching || addressError)

    /** A typed query found nothing at all (and nothing is still loading). */
    val hasNoResult: Boolean
        get() = !isBlank && visibleStops.isEmpty() && visibleAddresses.isEmpty() && visibleLines.isEmpty() &&
            (scope == SearchScope.LINES || (!isAddressSearching && !addressError))
}
