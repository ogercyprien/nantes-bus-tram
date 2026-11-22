package com.bustramnantes.app.presentation.itineraryform

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bustramnantes.app.domain.model.AddressResult
import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.app.domain.model.getOrNull
import com.bustramnantes.app.domain.repository.GeocodingRepository
import com.bustramnantes.app.domain.repository.RealtimeBoardRepository
import com.bustramnantes.app.domain.repository.RealtimePriority
import com.bustramnantes.app.domain.repository.ScheduleCoverageRepository
import com.bustramnantes.app.domain.repository.StopRepository
import com.bustramnantes.app.domain.usecase.PHANTOM_CHECK_HORIZON
import com.bustramnantes.app.domain.usecase.TIMETABLE_REFRESH_INTERVAL_MS
import com.bustramnantes.app.presentation.common.navigation.ItineraryTimeMode
import com.bustramnantes.app.presentation.common.navigation.PickedEndpoint
import com.bustramnantes.app.presentation.common.navigation.Screen
import com.bustramnantes.app.presentation.common.navigation.SearchPrefillTarget
import com.bustramnantes.app.presentation.common.utils.haversineDistanceMeters
import com.bustramnantes.app.presentation.search.location.UserLocationProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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

private const val ADDRESS_DEBOUNCE_MS = 300L
private const val STOP_SEARCH_DEBOUNCE_MS = 150L
private const val MAX_ITINERARY_SUGGESTIONS = 6

/**
 * Backs the Itinéraire tab (the form): the Départ and Arrivée fields, each resolving
 * independently to a stop or a free address, the travel time, the swap, and the hand-off to the
 * results through [buildJourneySearchRoute]. Split out of the old Search screen's ViewModel when
 * search stopped being a tab; prefilled from the [Screen.Itinerary] route args ("Départ d'ici" /
 * "Arrivée ici" of a stop sheet).
 */
@HiltViewModel
class ItineraryFormViewModel @Inject constructor(
    private val stopRepository: StopRepository,
    private val geocodingRepository: GeocodingRepository,
    private val userLocationProvider: UserLocationProvider,
    private val scheduleCoverageRepository: ScheduleCoverageRepository,
    private val realtimeBoards: RealtimeBoardRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ItineraryFormUiState())
    val uiState: StateFlow<ItineraryFormUiState> = _uiState.asStateFlow()

    private val itineraryStopJobs = mutableMapOf<SearchPrefillTarget, Job>()
    private val itineraryAddressJobs = mutableMapOf<SearchPrefillTarget, Job>()

    init {
        viewModelScope.launch {
            val feedEnd = scheduleCoverageRepository.lastScheduledDate()
            _uiState.update { it.copy(scheduleFeedEnd = feedEnd) }
        }
        applyPrefillArgs(savedStateHandle)
        prefetchDepartureBoards()
    }

    /** Last known position, for sorting suggestions by distance; `null` without permission. */
    private fun userLocation(): Pair<Double, Double>? = userLocationProvider.getLastKnownLocation()

    /** A field gained or lost focus: its suggestions show while it has it. */
    fun onItineraryFieldFocusChanged(target: SearchPrefillTarget, focused: Boolean) {
        _uiState.update { state ->
            val active = when {
                focused -> target
                state.activeItineraryField == target -> null
                else -> state.activeItineraryField
            }
            state.copy(activeItineraryField = active)
        }
    }

    /** Typing in a field: unresolves it and searches stops and addresses for suggestions. */
    fun onItineraryQueryChange(target: SearchPrefillTarget, query: String) {
        updateField(target) { it.copy(query = query, resolved = null) }
        val location = userLocation()

        itineraryStopJobs[target]?.cancel()
        itineraryStopJobs[target] = viewModelScope.launch {
            val stops = if (query.isBlank()) {
                emptyList()
            } else {
                delay(STOP_SEARCH_DEBOUNCE_MS)
                stopRepository.searchStops(query, location?.first, location?.second).take(MAX_ITINERARY_SUGGESTIONS)
            }
            updateField(target) { it.copy(stopSuggestions = stops) }
        }

        itineraryAddressJobs[target]?.cancel()
        if (query.isBlank()) {
            updateField(target) { it.copy(addressSuggestions = emptyList(), isSearchingAddress = false) }
            return
        }
        itineraryAddressJobs[target] = viewModelScope.launch {
            updateField(target) { it.copy(isSearchingAddress = true) }
            delay(ADDRESS_DEBOUNCE_MS)
            val addresses = geocodingRepository.searchAddresses(query, location?.first, location?.second)
                .getOrNull()
                .orEmpty()
                .take(MAX_ITINERARY_SUGGESTIONS)
            updateField(target) { it.copy(addressSuggestions = addresses, isSearchingAddress = false) }
        }
    }

    /** A stop suggestion was picked: the field is resolved to it. */
    fun onItineraryStopSelected(target: SearchPrefillTarget, stop: Stop) {
        cancelItineraryJobs(target)
        updateField(target) {
            it.copy(
                query = stop.name,
                resolved = ItineraryEndpoint.FromStop(stop),
                stopSuggestions = emptyList(),
                addressSuggestions = emptyList(),
                isSearchingAddress = false,
            )
        }
        _uiState.update { it.copy(activeItineraryField = null) }
    }

    /** An address suggestion was picked: the field is resolved to it. */
    fun onItineraryAddressSelected(target: SearchPrefillTarget, address: AddressResult) {
        cancelItineraryJobs(target)
        updateField(target) {
            it.copy(
                query = address.label,
                resolved = ItineraryEndpoint.FromAddress(address),
                stopSuggestions = emptyList(),
                addressSuggestions = emptyList(),
                isSearchingAddress = false,
            )
        }
        _uiState.update { it.copy(activeItineraryField = null) }
    }

    /** Opens the travel-time picker. */
    fun onOpenDepartureTimePicker() {
        _uiState.update { it.copy(isDepartureTimePickerOpen = true) }
    }

    /** Closes the travel-time picker without a change. */
    fun onDismissDepartureTimePicker() {
        _uiState.update { it.copy(isDepartureTimePickerOpen = false) }
    }

    /** The travel-time picker confirmed [mode] at [dateTime] (ignored for "maintenant"). */
    fun onDepartureTimeSelected(mode: DepartureTimeMode, dateTime: LocalDateTime?) {
        _uiState.update {
            it.copy(
                departureTimeMode = mode,
                departureDateTime = if (mode == DepartureTimeMode.NOW) null else dateTime,
                isDepartureTimePickerOpen = false,
            )
        }
    }

    /**
     * The itinerary results screen shifted the searched time in place ("Arriver plus tôt / plus
     * tard"); mirror it into the form so going back shows - and re-searches with - the shifted time.
     * Args use the nav contract's encodings (see `Screen.Itinerary.ITINERARY_TIME_MODE_RESULT_KEY`);
     * an unparseable timestamp is ignored rather than wiping the user's choice.
     */
    fun onItineraryTimeShiftedInResults(timeMode: ItineraryTimeMode, departureAt: String) {
        val mode = when (timeMode) {
            ItineraryTimeMode.NOW -> DepartureTimeMode.NOW
            ItineraryTimeMode.DEPART_AT -> DepartureTimeMode.DEPART_AT
            ItineraryTimeMode.ARRIVE_BY -> DepartureTimeMode.ARRIVE_BY
        }
        val dateTime = runCatching { LocalDateTime.parse(departureAt) }.getOrNull()
        if (mode != DepartureTimeMode.NOW && dateTime == null) return
        _uiState.update {
            it.copy(
                departureTimeMode = mode,
                departureDateTime = if (mode == DepartureTimeMode.NOW) null else dateTime,
            )
        }
    }

    /**
     * A place chosen in the search screen's pick mode ([PickedEndpoint]): its field is resolved to
     * that stop (or, without a stop id or when the id no longer resolves, to its position).
     */
    fun onEndpointPicked(picked: PickedEndpoint) {
        val target = runCatching { SearchPrefillTarget.valueOf(picked.target) }.getOrNull() ?: return
        cancelItineraryJobs(target)
        val asAddress = ItineraryEndpoint.FromAddress(AddressResult(label = picked.label, city = "", lat = picked.lat, lon = picked.lon))
        viewModelScope.launch {
            val resolved = picked.stopId?.let { stopRepository.getStopById(it) }?.let { ItineraryEndpoint.FromStop(it) } ?: asAddress
            updateField(target) {
                it.copy(
                    query = picked.label,
                    resolved = resolved,
                    stopSuggestions = emptyList(),
                    addressSuggestions = emptyList(),
                    isSearchingAddress = false,
                )
            }
            _uiState.update { it.copy(activeItineraryField = null) }
        }
    }

    /** Swaps Départ and Arrivée (the swap button, or a swap made in the results). */
    fun onSwapItineraryFields() {
        itineraryStopJobs.values.forEach { it.cancel() }
        itineraryAddressJobs.values.forEach { it.cancel() }
        itineraryStopJobs.clear()
        itineraryAddressJobs.clear()
        _uiState.update { state ->
            state.copy(
                departField = state.arriveField.copy(target = SearchPrefillTarget.DEPART, label = "Départ"),
                arriveField = state.departField.copy(target = SearchPrefillTarget.ARRIVE, label = "Arrivée"),
                activeItineraryField = null,
            )
        }
    }

    /** Returns the `itinerary_results` route once both endpoints are resolved, else `null`. */
    fun buildJourneySearchRoute(): String? {
        val state = _uiState.value
        val from = state.departField.resolved ?: return null
        val to = state.arriveField.resolved ?: return null
        return Screen.ItineraryResults.createRoute(
            fromLabel = from.label,
            fromLat = from.lat,
            fromLon = from.lon,
            fromStopId = from.stopId,
            toLabel = to.label,
            toLat = to.lat,
            toLon = to.lon,
            toStopId = to.stopId,
            timeMode = state.departureTimeMode.toNavTimeMode(),
            // Only carried for a scheduled mode; ISO-8601, per the nav contract.
            departureAt = state.departureDateTime
                .takeIf { state.departureTimeMode != DepartureTimeMode.NOW }
                ?.toString(),
        )
    }

    /**
     * Warms the real-time boards the itinerary search will need: as soon as the Départ is set (and the
     * trip leaves now or within [PHANTOM_CHECK_HORIZON]), registers its stop - or, for an address, the
     * stops within [PREFETCH_RADIUS_M] - with the shared SIRI scheduler, so the results screen's
     * phantom check usually finds fresh boards instead of waiting for the next 30 s slot. Re-asked every
     * 30 s (interest lapses after ~75 s) for at most [PREFETCH_DURATION_MS], so a form left open doesn't
     * keep spending the quota. Restarted whenever the Départ or the time changes.
     */
    private fun prefetchDepartureBoards() {
        viewModelScope.launch {
            _uiState
                .map { Triple(it.departField.resolved, it.departureTimeMode, it.departureDateTime) }
                .distinctUntilChanged()
                .collectLatest { (from, mode, at) ->
                    if (from == null || !leavesSoon(mode, at)) return@collectLatest
                    val stopIds = when (from) {
                        is ItineraryEndpoint.FromStop -> listOf(from.stop.id)
                        is ItineraryEndpoint.FromAddress ->
                            stopRepository.getNearbyStops(from.lat, from.lon, PREFETCH_MAX_STOPS)
                                .filter { haversineDistanceMeters(from.lat, from.lon, it.lat, it.lon) <= PREFETCH_RADIUS_M }
                                .map { it.id }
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

    private fun cancelItineraryJobs(target: SearchPrefillTarget) {
        itineraryStopJobs.remove(target)?.cancel()
        itineraryAddressJobs.remove(target)?.cancel()
    }

    private fun updateField(target: SearchPrefillTarget, transform: (ItineraryFieldUiState) -> ItineraryFieldUiState) {
        _uiState.update { state ->
            when (target) {
                SearchPrefillTarget.DEPART -> state.copy(departField = transform(state.departField))
                SearchPrefillTarget.ARRIVE -> state.copy(arriveField = transform(state.arriveField))
            }
        }
    }

    /**
     * Incoming prefill args ([Screen.Itinerary] route, from a stop sheet's "Départ d'ici" /
     * "Arrivée ici"): the named field is resolved to that stop (or, when the id no longer resolves,
     * to its position as a free address).
     */
    private fun applyPrefillArgs(savedStateHandle: SavedStateHandle) {
        val label = savedStateHandle.get<String>("prefillLabel") ?: return
        val lat = savedStateHandle.get<String>("prefillLat")?.toDoubleOrNull() ?: return
        val lon = savedStateHandle.get<String>("prefillLon")?.toDoubleOrNull() ?: return
        val stopId = savedStateHandle.get<String>("prefillStopId")
        val target = savedStateHandle.get<String>("prefillTarget")
            ?.let { runCatching { SearchPrefillTarget.valueOf(it) }.getOrNull() }
            ?: SearchPrefillTarget.DEPART
        val asAddress = ItineraryEndpoint.FromAddress(AddressResult(label = label, city = "", lat = lat, lon = lon))
        if (stopId == null) {
            updateField(target) { it.copy(query = label, resolved = asAddress) }
            return
        }
        viewModelScope.launch {
            val resolved = stopRepository.getStopById(stopId)?.let { ItineraryEndpoint.FromStop(it) } ?: asAddress
            updateField(target) { it.copy(query = label, resolved = resolved) }
        }
    }
}

private const val PREFETCH_RADIUS_M = 700.0
private const val PREFETCH_MAX_STOPS = 6
private const val PREFETCH_DURATION_MS = 3 * 60_000L
private val PARIS = TimeZone.of("Europe/Paris")
