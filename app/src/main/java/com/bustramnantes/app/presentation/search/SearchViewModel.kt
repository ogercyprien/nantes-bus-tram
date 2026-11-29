package com.bustramnantes.app.presentation.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bustramnantes.app.domain.model.AddressResult
import com.bustramnantes.app.domain.model.DataResult
import com.bustramnantes.app.domain.model.RecentSearch
import com.bustramnantes.app.domain.model.RecentSearchType
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.repository.FavoriteRepository
import com.bustramnantes.app.domain.repository.LineRepository
import com.bustramnantes.app.domain.repository.GeocodingRepository
import com.bustramnantes.app.domain.repository.RecentSearchRepository
import com.bustramnantes.app.domain.usecase.nearby.GetNearbyStopsUseCase
import com.bustramnantes.app.domain.usecase.search.SearchStopsUseCase
import com.bustramnantes.app.domain.usecase.search.StopSearchResult
import com.bustramnantes.app.presentation.common.navigation.PickedEndpoint
import com.bustramnantes.app.presentation.common.navigation.Screen
import com.bustramnantes.app.presentation.common.navigation.SearchPrefillTarget
import com.bustramnantes.app.presentation.search.location.LocationProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val ADDRESS_DEBOUNCE_MS = 300L
private const val STOP_SEARCH_DEBOUNCE_MS = 150L

/** Label of the "Ma position" endpoint of pick mode. */
const val MY_POSITION_LABEL = "Ma position"

/**
 * Backs [SearchScreen], the full-screen search opened from Accueil and Plan: one field for stops
 * and addresses. The itinerary form has its own ViewModel
 * ([com.bustramnantes.app.presentation.itineraryform.ItineraryFormViewModel]).
 *
 * Empty field: favourites, recents that are not a favourite ([recentsNotFavorite]) and the nearest
 * stops. Typed: the local stop matches at once (150 ms debounce) and Géoplateforme addresses from
 * [ADDRESS_MIN_CHARS] characters (300 ms debounce), each in its own section.
 */
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val recentSearchRepository: RecentSearchRepository,
    private val favoriteRepository: FavoriteRepository,
    private val geocodingRepository: GeocodingRepository,
    private val searchStopsUseCase: SearchStopsUseCase,
    private val getNearbyStopsUseCase: GetNearbyStopsUseCase,
    private val locationProvider: LocationProvider,
    lineRepository: LineRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SearchUiState(
            pick = savedStateHandle.get<String>("pick")?.let { runCatching { SearchPrefillTarget.valueOf(it) }.getOrNull() },
            canUseLocation = locationProvider.hasLocationPermission(),
        ),
    )
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var userLat: Double? = null
    private var userLon: Double? = null

    private var stopSearchJob: Job? = null
    private var locationJob: Job? = null
    private var addressSearchJob: Job? = null

    /** The line catalogue, for [searchLines]. */
    private var lines: List<Line> = emptyList()

    init {
        viewModelScope.launch {
            lineRepository.observeLines().collect { all ->
                lines = all
                _uiState.update { it.copy(lineResults = searchLines(all, it.query)) }
            }
        }
        // Favourites and recents follow the database: a favourite added from a result's stop sheet
        // moves that stop from "Récents" to "Favoris" on return.
        viewModelScope.launch {
            combine(recentSearchRepository.observeRecentSearches(), favoriteRepository.observeFavorites()) { recents, _ -> recents }
                .collect { recents -> refreshEmptyFieldSections(recents) }
        }
        locationProvider.getLastKnownLocation()?.let { (lat, lon) ->
            userLat = lat
            userLon = lon
            loadNearby(lat, lon)
        }
        savedStateHandle.get<String>("query")?.takeIf { it.isNotBlank() }?.let(::onQueryChange)
    }

    // ---------------------------------------------------------------------------------------
    // Location
    // ---------------------------------------------------------------------------------------

    /** The location permission is (now) granted: look the position up again. */
    fun onLocationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(canUseLocation = granted) }
        if (granted) onScreenResumed()
    }

    /**
     * Re-resolves the **current** location each time the screen is (re)opened: the nearby section
     * and the stop order follow the user rather than the fix known when this ViewModel was created.
     * A no-op without permission or fix.
     */
    fun onScreenResumed() {
        locationJob?.cancel()
        locationJob = viewModelScope.launch {
            val location = try {
                locationProvider.getCurrentLocation()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } ?: return@launch
            userLat = location.first
            userLon = location.second
            loadNearby(location.first, location.second)
            if (!_uiState.value.isBlank) runStopSearch(_uiState.value.query)
        }
    }

    private fun loadNearby(lat: Double, lon: Double) {
        viewModelScope.launch {
            val stops = runCatching { getNearbyStopsUseCase(lat, lon) }.getOrDefault(emptyList())
            _uiState.update { it.copy(nearby = stops) }
        }
    }

    // ---------------------------------------------------------------------------------------
    // The field
    // ---------------------------------------------------------------------------------------

    /** Typing (or clearing): stops at once, addresses from [ADDRESS_MIN_CHARS] characters. */
    fun onQueryChange(query: String) {
        _uiState.update { state ->
            // Clearing the field resets the scope to "Tout".
            state.copy(query = query, scope = if (query.isBlank()) SearchScope.ALL else state.scope)
        }
        runStopSearch(query)
        runAddressSearch(query)
        _uiState.update { it.copy(lineResults = searchLines(lines, query)) }
    }

    /** A scope chip ("Tout" / "Arrêts" / "Adresses"). */
    fun onScopeChange(scope: SearchScope) {
        _uiState.update { it.copy(scope = scope) }
    }

    private fun runStopSearch(query: String) {
        stopSearchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(stopResults = emptyList()) }
            return
        }
        stopSearchJob = viewModelScope.launch {
            // The cancel above discards the previous search; the delay coalesces a burst of typing.
            delay(STOP_SEARCH_DEBOUNCE_MS)
            val results = searchStopsUseCase(query, userLat, userLon)
            _uiState.update { it.copy(stopResults = results.matches) }
        }
    }

    private fun runAddressSearch(query: String) {
        addressSearchJob?.cancel()
        if (query.trim().length < ADDRESS_MIN_CHARS) {
            _uiState.update { it.copy(addressResults = emptyList(), isAddressSearching = false, addressError = false) }
            return
        }
        addressSearchJob = viewModelScope.launch {
            _uiState.update { it.copy(isAddressSearching = true) }
            delay(ADDRESS_DEBOUNCE_MS)
            when (val result = geocodingRepository.searchAddresses(query, userLat, userLon)) {
                is DataResult.Success -> _uiState.update {
                    it.copy(isAddressSearching = false, addressError = false, addressResults = result.data)
                }
                is DataResult.Error -> _uiState.update {
                    it.copy(isAddressSearching = false, addressError = true, addressResults = emptyList())
                }
            }
        }
    }

    /** Rebuilds "Favoris" and "Récents" of the empty field from the favourites and [recents]. */
    private suspend fun refreshEmptyFieldSections(recents: List<RecentSearch>) {
        val favorites = searchStopsUseCase("").favorites
        val favoriteIds = favorites.mapTo(HashSet()) { it.stop.id }
        val entries = recents.map { recent ->
            RecentEntry(recent, recent.stopId?.takeIf { recent.type == RecentSearchType.STOP }?.let { searchStopsUseCase.resultFor(it, favoriteIds) })
        }
        _uiState.update { it.copy(favorites = favorites, recents = recentsNotFavorite(entries, favoriteIds)) }
    }

    // ---------------------------------------------------------------------------------------
    // Choosing a result
    // ---------------------------------------------------------------------------------------

    /** A stop result was chosen: records it as a recent search. The caller opens it. */
    fun onStopResultSelected(result: StopSearchResult) {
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
    }

    /** Asks again before deleting: see the confirmation dialog of the "Récents" rows. */
    fun onDeleteRecentSearch(id: Long) {
        viewModelScope.launch { recentSearchRepository.deleteRecentSearch(id) }
    }

    /** Returns the route to navigate to for a recent address, or `null` if it cannot be resolved. */
    fun onRecentAddressSelected(recent: RecentSearch): String? {
        val lat = recent.lat ?: return null
        val lon = recent.lon ?: return null
        return addressStopDetailRoute(label = recent.query, lat = lat, lon = lon)
    }

    /** Returns the (extended, see [addressStopDetailRoute]) Stop Detail route; records the recent search. */
    fun onAddressResultSelected(address: AddressResult): String {
        recordAddress(address)
        return addressStopDetailRoute(label = address.label, lat = address.lat, lon = address.lon)
    }

    private fun recordAddress(address: AddressResult) {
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
    }

    /** The trailing "Itinéraire vers ce lieu" button of a stop row: the form with it as Arrivée. */
    fun itineraryToStopRoute(result: StopSearchResult): String = Screen.Itinerary.createRoute(
        prefillStopId = result.stop.id,
        prefillLabel = result.stop.name,
        prefillLat = result.stop.lat,
        prefillLon = result.stop.lon,
        prefillTarget = SearchPrefillTarget.ARRIVE,
    )

    /** The trailing "Itinéraire vers ce lieu" button of an address row. */
    fun itineraryToAddressRoute(label: String, lat: Double, lon: Double): String = Screen.Itinerary.createRoute(
        prefillLabel = label,
        prefillLat = lat,
        prefillLon = lon,
        prefillTarget = SearchPrefillTarget.ARRIVE,
    )

    // ---------------------------------------------------------------------------------------
    // Pick mode (opened from the itinerary form)
    // ---------------------------------------------------------------------------------------

    /** Pick mode: the endpoint for a chosen stop (also recorded as a recent search). */
    fun pickStop(result: StopSearchResult): PickedEndpoint? {
        val target = _uiState.value.pick ?: return null
        onStopResultSelected(result)
        return PickedEndpoint(target.name, result.stop.name, result.stop.lat, result.stop.lon, result.stop.id)
    }

    /** Pick mode: the endpoint for a chosen address (also recorded as a recent search). */
    fun pickAddress(address: AddressResult): PickedEndpoint? {
        val target = _uiState.value.pick ?: return null
        recordAddress(address)
        return PickedEndpoint(target.name, address.label, address.lat, address.lon, null)
    }

    /** Pick mode: a recent address, as an endpoint. */
    fun pickRecentAddress(recent: RecentSearch): PickedEndpoint? {
        val target = _uiState.value.pick ?: return null
        val lat = recent.lat ?: return null
        val lon = recent.lon ?: return null
        return PickedEndpoint(target.name, recent.query, lat, lon, null)
    }

    /** Pick mode's "Ma position": the current fix as an endpoint, `null` without one. */
    suspend fun pickMyPosition(): PickedEndpoint? {
        val target = _uiState.value.pick ?: return null
        val location = runCatching { locationProvider.getCurrentLocation() }.getOrNull()
            ?: locationProvider.getLastKnownLocation()
            ?: return null
        return PickedEndpoint(target.name, MY_POSITION_LABEL, location.first, location.second, null)
    }
}
