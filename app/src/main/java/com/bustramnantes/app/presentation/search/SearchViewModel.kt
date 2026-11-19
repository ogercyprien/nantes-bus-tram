package com.bustramnantes.app.presentation.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bustramnantes.app.domain.model.AddressResult
import com.bustramnantes.app.domain.model.RecentSearch
import com.bustramnantes.app.domain.model.RecentSearchType
import com.bustramnantes.app.domain.model.getOrNull
import com.bustramnantes.app.domain.repository.GeocodingRepository
import com.bustramnantes.app.domain.repository.RecentSearchRepository
import com.bustramnantes.app.domain.usecase.search.SearchStopsUseCase
import com.bustramnantes.app.domain.usecase.search.StopSearchResult
import com.bustramnantes.app.presentation.common.navigation.Screen
import com.bustramnantes.app.presentation.search.location.UserLocationProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val ADDRESS_DEBOUNCE_MS = 300L
private const val STOP_SEARCH_DEBOUNCE_MS = 150L

/**
 * Backs [SearchScreen], the full-screen search opened from Accueil and Plan: stop search and
 * address search. The itinerary form has its own ViewModel
 * ([com.bustramnantes.app.presentation.itineraryform.ItineraryFormViewModel]).
 */
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val recentSearchRepository: RecentSearchRepository,
    private val geocodingRepository: GeocodingRepository,
    private val searchStopsUseCase: SearchStopsUseCase,
    private val userLocationProvider: UserLocationProvider,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var userLat: Double? = null
    private var userLon: Double? = null

    private var stopSearchJob: Job? = null
    private var locationJob: Job? = null
    private var addressSearchJob: Job? = null

    init {
        viewModelScope.launch {
            recentSearchRepository.observeRecentSearches().collect { list ->
                _uiState.update { it.copy(recentSearches = list.take(10)) }
            }
        }
        // Best-effort: only refreshes sorting if permission already happens to be granted at
        // start-up. The Composable additionally requests the permission and calls
        // [onLocationPermissionResult], which re-triggers this with a fresh fix once granted.
        refreshLocationThenResearch()
        runStopSearch("")
        applyPrefillArgs(savedStateHandle)
    }

    // ---------------------------------------------------------------------------------------
    // Location
    // ---------------------------------------------------------------------------------------

    fun onLocationPermissionResult(granted: Boolean) {
        if (granted) refreshLocationThenResearch()
    }

    private fun refreshLocationThenResearch() {
        val location = userLocationProvider.getLastKnownLocation() ?: return
        userLat = location.first
        userLon = location.second
        runStopSearch(_uiState.value.stopQuery)
    }

    /**
     * Re-resolves the user's **current** location each time the Search tab is (re)opened and re-runs
     * the active stop search with it, so the default (blank-query) list reflects where the user is
     * now - not the stale last-known fix cached when the ViewModel was first created (which otherwise
     * never updated). Falls back to the last-known fix internally; a no-op if location is unavailable.
     */
    fun onScreenResumed() {
        locationJob?.cancel()
        locationJob = viewModelScope.launch {
            val location = userLocationProvider.getCurrentLocation() ?: return@launch
            userLat = location.first
            userLon = location.second
            runStopSearch(_uiState.value.stopQuery)
        }
    }

    // ---------------------------------------------------------------------------------------
    // Arrêt mode
    // ---------------------------------------------------------------------------------------

    fun onStopQueryChange(query: String) {
        _uiState.update { it.copy(stopQuery = query) }
        runStopSearch(query)
    }

    private fun runStopSearch(query: String) {
        stopSearchJob?.cancel()
        stopSearchJob = viewModelScope.launch {
            // Debounce keystrokes: the cancel above discards the prior in-flight search, and this
            // delay coalesces a burst of typing into a single search (blank query is effectively
            // immediate). Skipped for blank so the initial population isn't delayed noticeably.
            if (query.isNotEmpty()) delay(STOP_SEARCH_DEBOUNCE_MS)
            val results = searchStopsUseCase(query, userLat, userLon)
            _uiState.update { it.copy(favoriteStopResults = results.favorites, stopResults = results.matches) }
        }
    }

    /** Returns the Stop Detail route to navigate to; also records the recent search. */
    fun onStopResultSelected(result: StopSearchResult): String {
        viewModelScope.launch {
            recentSearchRepository.addRecentSearch(
                RecentSearch(
                    id = 0,
                    query = result.stop.name,
                    type = RecentSearchType.STOP,
                    stopId = result.stop.id,
                    lat = null,
                    lon = null,
                    searchedAt = System.currentTimeMillis(),
                ),
            )
        }
        return Screen.StopDetail.createRoute(stopId = result.stop.id)
    }

    fun onDeleteRecentSearch(id: Long) {
        viewModelScope.launch { recentSearchRepository.deleteRecentSearch(id) }
    }

    /** Returns the route to navigate to for a recent search, or `null` if it cannot be resolved. */
    fun onRecentSearchSelected(recent: RecentSearch): String? = when (recent.type) {
        RecentSearchType.STOP -> recent.stopId?.let { Screen.StopDetail.createRoute(stopId = it) }
        RecentSearchType.ADDRESS -> {
            val lat = recent.lat
            val lon = recent.lon
            if (lat != null && lon != null) addressStopDetailRoute(label = recent.query, lat = lat, lon = lon) else null
        }
    }

    // ---------------------------------------------------------------------------------------
    // Adresse mode
    // ---------------------------------------------------------------------------------------

    /** "Rechercher une adresse" - switches sub-mode, pre-filling the query from Arrêt mode. */
    fun onOpenAddressSearch() {
        val prefill = _uiState.value.stopQuery
        _uiState.update { it.copy(stopAddressSubMode = StopAddressSubMode.ADDRESS, addressQuery = prefill) }
        runAddressSearch(prefill)
    }

    fun onCloseAddressSearch() {
        addressSearchJob?.cancel()
        _uiState.update {
            it.copy(
                stopAddressSubMode = StopAddressSubMode.STOP,
                addressResults = emptyList(),
                isAddressSearching = false,
            )
        }
    }

    fun onAddressQueryChange(query: String) {
        _uiState.update { it.copy(addressQuery = query) }
        runAddressSearch(query)
    }

    private fun runAddressSearch(query: String) {
        addressSearchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(addressResults = emptyList(), isAddressSearching = false) }
            return
        }
        addressSearchJob = viewModelScope.launch {
            _uiState.update { it.copy(isAddressSearching = true) }
            delay(ADDRESS_DEBOUNCE_MS)
            val results = geocodingRepository.searchAddresses(query, userLat, userLon).getOrNull().orEmpty()
            _uiState.update { it.copy(isAddressSearching = false, addressResults = results) }
        }
    }

    /** Returns the (extended, see [addressStopDetailRoute]) Stop Detail route; records recent search. */
    fun onAddressResultSelected(address: AddressResult): String {
        viewModelScope.launch {
            recentSearchRepository.addRecentSearch(
                RecentSearch(
                    id = 0,
                    query = address.label,
                    type = RecentSearchType.ADDRESS,
                    stopId = null,
                    lat = address.lat,
                    lon = address.lon,
                    searchedAt = System.currentTimeMillis(),
                ),
            )
        }
        return addressStopDetailRoute(label = address.label, lat = address.lat, lon = address.lon)
    }

    // ---------------------------------------------------------------------------------------
    // Incoming prefill arg (`search?query=…`)
    // ---------------------------------------------------------------------------------------

    private fun applyPrefillArgs(savedStateHandle: SavedStateHandle) {
        val query = savedStateHandle.get<String>("query")?.takeIf { it.isNotBlank() } ?: return
        onStopQueryChange(query)
    }
}
