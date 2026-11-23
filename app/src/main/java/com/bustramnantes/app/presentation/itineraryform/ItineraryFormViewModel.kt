package com.bustramnantes.app.presentation.itineraryform

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bustramnantes.app.domain.model.AddressResult
import com.bustramnantes.app.domain.model.RecentTrip
import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.app.domain.repository.FavoriteRepository
import com.bustramnantes.app.domain.repository.RealtimeBoardRepository
import com.bustramnantes.app.domain.repository.RealtimePriority
import com.bustramnantes.app.domain.repository.RecentTripRepository
import com.bustramnantes.app.domain.repository.ScheduleCoverageRepository
import com.bustramnantes.app.domain.repository.StopRepository
import com.bustramnantes.app.domain.usecase.PHANTOM_CHECK_HORIZON
import com.bustramnantes.app.domain.usecase.TIMETABLE_REFRESH_INTERVAL_MS
import com.bustramnantes.app.presentation.common.navigation.ItineraryTimeMode
import com.bustramnantes.app.presentation.common.navigation.PickedEndpoint
import com.bustramnantes.app.presentation.common.navigation.Screen
import com.bustramnantes.app.presentation.common.navigation.SearchPrefillTarget
import com.bustramnantes.app.presentation.common.utils.DepartureTimeMode
import com.bustramnantes.app.presentation.common.utils.haversineDistanceMeters
import com.bustramnantes.app.presentation.common.utils.toDepartureTimeMode
import com.bustramnantes.app.presentation.common.utils.toNavTimeMode
import com.bustramnantes.app.presentation.search.location.LocationProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/**
 * Backs the Itinéraire tab (the form): the two ends (each set through the search screen's pick
 * mode, a recent trip, a favourite chip, or the prefill of a stop sheet's "Départ d'ici" /
 * "Arrivée ici"), the travel time, the swap, and "Chercher".
 *
 * The Départ defaults to "Ma position" when location is allowed and nothing was prefilled; it is
 * resolved to coordinates only when "Chercher" is pressed. A search is recorded as a recent trip
 * ([recentTripOf]) unless one end is the user's position.
 */
@HiltViewModel
class ItineraryFormViewModel @Inject constructor(
    private val stopRepository: StopRepository,
    private val locationProvider: LocationProvider,
    private val scheduleCoverageRepository: ScheduleCoverageRepository,
    private val realtimeBoards: RealtimeBoardRepository,
    private val recentTripRepository: RecentTripRepository,
    private val favoriteRepository: FavoriteRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ItineraryFormUiState())
    val uiState: StateFlow<ItineraryFormUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<ItineraryFormEffect>(extraBufferCapacity = 4)
    val effects: SharedFlow<ItineraryFormEffect> = _effects.asSharedFlow()

    init {
        viewModelScope.launch {
            val feedEnd = scheduleCoverageRepository.lastScheduledDate()
            _uiState.update { it.copy(scheduleFeedEnd = feedEnd) }
        }
        viewModelScope.launch {
            recentTripRepository.observeRecentTrips().collect { trips ->
                _uiState.update { it.copy(recentTrips = trips.take(MAX_RECENT_TRIPS_SHOWN)) }
            }
        }
        viewModelScope.launch {
            favoriteRepository.observeFavorites().collect { favorites ->
                val stops = favorites.map { it.stopId }.distinct()
                    .mapNotNull { stopRepository.getStopById(it) }
                    .distinctBy { it.id }
                    .take(MAX_FAVORITE_DESTINATIONS)
                _uiState.update { it.copy(favoriteDestinations = stops.map(::FavoriteDestination)) }
            }
        }
        val prefilled = applyPrefillArgs(savedStateHandle)
        if (!prefilled && locationProvider.hasLocationPermission()) {
            _uiState.update { it.copy(from = ItineraryEndpoint.CurrentLocation) }
        }
        prefetchDepartureBoards()
    }

    /** A place chosen in the search screen's pick mode for one of the two ends. */
    fun onEndpointPicked(picked: PickedEndpoint) {
        val target = runCatching { SearchPrefillTarget.valueOf(picked.target) }.getOrNull() ?: return
        val asAddress = ItineraryEndpoint.FromAddress(AddressResult(label = picked.label, city = "", lat = picked.lat, lon = picked.lon))
        viewModelScope.launch {
            val resolved = picked.stopId?.let { stopRepository.getStopById(it) }?.let { ItineraryEndpoint.FromStop(it) } ?: asAddress
            setEndpoint(target, resolved)
        }
    }

    /** The travel time changed (inline selector): applies at once. */
    fun onTravelTimeChange(mode: DepartureTimeMode, dateTime: LocalDateTime?) {
        _uiState.update {
            it.copy(departureTimeMode = mode, departureDateTime = if (mode == DepartureTimeMode.NOW) null else dateTime)
        }
    }

    /**
     * The itinerary results screen shifted the searched time in place ("Arriver plus tôt / plus
     * tard"); mirror it into the form so going back shows - and re-searches with - the shifted time.
     * An unparseable timestamp is ignored rather than wiping the user's choice.
     */
    fun onItineraryTimeShiftedInResults(timeMode: ItineraryTimeMode, departureAt: String) {
        val mode = timeMode.toDepartureTimeMode()
        val dateTime = runCatching { LocalDateTime.parse(departureAt) }.getOrNull()
        if (mode != DepartureTimeMode.NOW && dateTime == null) return
        onTravelTimeChange(mode, dateTime)
    }

    /** Swaps Départ and Arrivée ("Ma position" moves like any end). */
    fun onSwapItineraryFields() {
        _uiState.update { it.copy(from = it.to, to = it.from) }
    }

    /** "Chercher": resolves "Ma position" if needed, records the trip, opens the results. */
    fun onSearch() {
        val state = _uiState.value
        val from = state.from ?: return
        val to = state.to ?: return
        viewModelScope.launch {
            val needsLocation = from == ItineraryEndpoint.CurrentLocation || to == ItineraryEndpoint.CurrentLocation
            val myPosition = if (needsLocation) {
                _uiState.update { it.copy(isLocating = true) }
                val position = runCatching { locationProvider.getCurrentLocation() }.getOrNull()
                    ?: locationProvider.getLastKnownLocation()
                _uiState.update { it.copy(isLocating = false) }
                position ?: run {
                    _effects.emit(ItineraryFormEffect.ShowMessage(POSITION_NOT_FOUND_MESSAGE))
                    return@launch
                }
            } else {
                null
            }
            val fromPos = from.position ?: myPosition ?: return@launch
            val toPos = to.position ?: myPosition ?: return@launch
            recentTripOf(from, fromPos, to, toPos, System.currentTimeMillis())?.let { recentTripRepository.addRecentTrip(it) }
            _effects.emit(ItineraryFormEffect.OpenResults(resultsRoute(from, fromPos, to, toPos, state)))
        }
    }

    /** A recent trip: both ends set, the time back to "Maintenant", and the search at once. */
    fun onRecentTripSelected(trip: RecentTrip) {
        viewModelScope.launch {
            val from = endpointOf(trip.fromLabel, trip.fromLat, trip.fromLon, trip.fromStopId)
            val to = endpointOf(trip.toLabel, trip.toLat, trip.toLon, trip.toStopId)
            _uiState.update { it.copy(from = from, to = to, departureTimeMode = DepartureTimeMode.NOW, departureDateTime = null) }
            onSearch()
        }
    }

    /** Long-press on a recent trip, confirmed. */
    fun onDeleteRecentTrip(id: Long) {
        viewModelScope.launch { recentTripRepository.deleteRecentTrip(id) }
    }

    /** "Vers un favori": the Arrivée becomes that stop, and the search runs when the Départ is set. */
    fun onFavoriteDestination(stop: Stop) {
        _uiState.update { it.copy(to = ItineraryEndpoint.FromStop(stop)) }
        if (_uiState.value.from != null) onSearch()
    }

    private fun setEndpoint(target: SearchPrefillTarget, endpoint: ItineraryEndpoint) {
        _uiState.update {
            when (target) {
                SearchPrefillTarget.DEPART -> it.copy(from = endpoint)
                SearchPrefillTarget.ARRIVE -> it.copy(to = endpoint)
            }
        }
    }

    private suspend fun endpointOf(label: String, lat: Double, lon: Double, stopId: String?): ItineraryEndpoint =
        stopId?.let { stopRepository.getStopById(it) }?.let { ItineraryEndpoint.FromStop(it) }
            ?: ItineraryEndpoint.FromAddress(AddressResult(label = label, city = "", lat = lat, lon = lon))

    private fun resultsRoute(
        from: ItineraryEndpoint,
        fromPos: Pair<Double, Double>,
        to: ItineraryEndpoint,
        toPos: Pair<Double, Double>,
        state: ItineraryFormUiState,
    ): String = Screen.ItineraryResults.createRoute(
        fromLabel = from.label,
        fromLat = fromPos.first,
        fromLon = fromPos.second,
        fromStopId = from.stopId,
        toLabel = to.label,
        toLat = toPos.first,
        toLon = toPos.second,
        toStopId = to.stopId,
        timeMode = state.departureTimeMode.toNavTimeMode(),
        // Only carried for a scheduled mode; ISO-8601, per the nav contract.
        departureAt = state.departureDateTime.takeIf { state.departureTimeMode != DepartureTimeMode.NOW }?.toString(),
    )

    /**
     * Warms the real-time boards the itinerary search will need: as soon as the Départ is set (and the
     * trip leaves now or within [PHANTOM_CHECK_HORIZON]), registers its stop - or, for an address or
     * the user's position, the stops within [PREFETCH_RADIUS_M] - with the shared SIRI scheduler, so
     * the results screen's phantom check usually finds fresh boards instead of waiting for the next
     * 30 s slot. Re-asked every 30 s (interest lapses after ~75 s) for at most [PREFETCH_DURATION_MS],
     * so a form left open doesn't keep spending the quota. Restarted whenever the Départ or the time
     * changes.
     */
    private fun prefetchDepartureBoards() {
        viewModelScope.launch {
            _uiState
                .map { Triple(it.from, it.departureTimeMode, it.departureDateTime) }
                .distinctUntilChanged()
                .collectLatest { (from, mode, at) ->
                    if (from == null || !leavesSoon(mode, at)) return@collectLatest
                    val stopIds = when (from) {
                        is ItineraryEndpoint.FromStop -> listOf(from.stop.id)
                        else -> {
                            val (lat, lon) = from.position ?: locationProvider.getLastKnownLocation() ?: return@collectLatest
                            stopRepository.getNearbyStops(lat, lon, PREFETCH_MAX_STOPS)
                                .filter { haversineDistanceMeters(lat, lon, it.lat, it.lon) <= PREFETCH_RADIUS_M }
                                .map { it.id }
                        }
                    }
                    if (stopIds.isEmpty()) return@collectLatest
                    val until = System.currentTimeMillis() + PREFETCH_DURATION_MS
                    while (System.currentTimeMillis() < until) {
                        runCatching { realtimeBoards.boards(stopIds, RealtimePriority.ITINERARY) }
                        delay(TIMETABLE_REFRESH_INTERVAL_MS)
                    }
                }
        }
    }

    private fun leavesSoon(mode: DepartureTimeMode, at: LocalDateTime?): Boolean = when (mode) {
        DepartureTimeMode.NOW -> true
        DepartureTimeMode.DEPART_AT -> at != null &&
            (at.toInstant(PARIS) - Clock.System.now()) in (-5).minutes..PHANTOM_CHECK_HORIZON
        DepartureTimeMode.ARRIVE_BY -> false
    }

    /**
     * Incoming prefill args ([Screen.Itinerary] route, from a stop sheet's "Départ d'ici" /
     * "Arrivée ici" or a search row's itinerary button): the named field is set to that stop (or,
     * when the id no longer resolves, to its position as a free address). Returns whether a field
     * was prefilled; the other end then defaults to "Ma position" when it is the Départ.
     */
    private fun applyPrefillArgs(savedStateHandle: SavedStateHandle): Boolean {
        val label = savedStateHandle.get<String>("prefillLabel") ?: return false
        val lat = savedStateHandle.get<String>("prefillLat")?.toDoubleOrNull() ?: return false
        val lon = savedStateHandle.get<String>("prefillLon")?.toDoubleOrNull() ?: return false
        val stopId = savedStateHandle.get<String>("prefillStopId")
        val target = savedStateHandle.get<String>("prefillTarget")
            ?.let { runCatching { SearchPrefillTarget.valueOf(it) }.getOrNull() }
            ?: SearchPrefillTarget.DEPART
        if (target == SearchPrefillTarget.ARRIVE && locationProvider.hasLocationPermission()) {
            _uiState.update { it.copy(from = ItineraryEndpoint.CurrentLocation) }
        }
        val asAddress = ItineraryEndpoint.FromAddress(AddressResult(label = label, city = "", lat = lat, lon = lon))
        if (stopId == null) {
            setEndpoint(target, asAddress)
        } else {
            setEndpoint(target, asAddress) // at once, upgraded to the stop below
            viewModelScope.launch {
                stopRepository.getStopById(stopId)?.let { setEndpoint(target, ItineraryEndpoint.FromStop(it)) }
            }
        }
        return true
    }
}

/**
 * The recent trip a search records, or `null` when one end is the user's position (it is not a
 * place to come back to). Pure.
 */
fun recentTripOf(
    from: ItineraryEndpoint,
    fromPos: Pair<Double, Double>,
    to: ItineraryEndpoint,
    toPos: Pair<Double, Double>,
    searchedAt: Long,
): RecentTrip? {
    if (from.isMyPosition || to.isMyPosition) return null
    return RecentTrip(
        id = 0,
        fromLabel = from.label,
        fromLat = fromPos.first,
        fromLon = fromPos.second,
        fromStopId = from.stopId,
        toLabel = to.label,
        toLat = toPos.first,
        toLon = toPos.second,
        toStopId = to.stopId,
        searchedAt = searchedAt,
    )
}

private const val PREFETCH_RADIUS_M = 700.0
private const val PREFETCH_MAX_STOPS = 6
private const val PREFETCH_DURATION_MS = 3 * 60_000L
private val PARIS = TimeZone.of("Europe/Paris")
