package com.bustramnantes.app.presentation.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bustramnantes.app.data.network.LineMapRepository
import com.bustramnantes.app.domain.model.BoardingQuay
import com.bustramnantes.app.domain.model.LineDirection
import com.bustramnantes.app.domain.repository.StopRepository
import com.bustramnantes.transit.lines.LineMap
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel for [MapScreen]. Owns only plain-Kotlin state - the MapLibre `MapView`/
 * `MapLibreMap`/camera are owned by the Compose layer since they are platform View objects tied to
 * lifecycle, not app state that survives configuration in a meaningful way here (default camera is
 * cheaply recomputed).
 *
 * The Plan tab has no search of its own: its search pill opens the full-screen search
 * (`NavController.openSearch`), which hands a chosen stop back as a preselection.
 */
@HiltViewModel
class MapViewModel @Inject constructor(
    private val stopRepository: StopRepository,
    lineMapRepository: LineMapRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MapUiState())
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            stopRepository.observeStops().collect { stops ->
                _uiState.update { it.copy(stops = stops, isLoadingStops = false) }
            }
        }
        viewModelScope.launch {
            lineMapRepository.lineMaps.collect { maps -> _uiState.update { it.copy(lineMaps = maps) } }
        }
    }

    /**
     * The stop handed in by "Voir sur la carte" or chosen in a search opened from this tab: delivered
     * on the Map back-stack entry's *own* `SavedStateHandle` (see
     * [com.bustramnantes.app.presentation.common.navigation.showStopOnMap]) and forwarded by
     * [MapScreen], which drives the highlight and the camera (`selectStopOnMap`).
     */
    fun onPreselectStop(stopId: String) {
        _uiState.update { it.copy(preselectStopId = stopId) }
    }

    /**
     * The line directions to focus in the sheet for a tap on [marker] (see [StopMarkerPick.directionsAt]):
     * empty unless its StopPlace has several markers in [markers].
     */
    suspend fun directionsAtMarker(marker: LineMap.StopMarker, markers: List<LineMap.StopMarker>): Set<LineDirection> {
        if (markers.count { it.stopId == marker.stopId } < 2) return emptySet()
        val quays = runCatching { stopRepository.getStopPlaceQuays(marker.stopId) }.getOrDefault(emptyList())
        return StopMarkerPick.directionsAt(marker, markers, quays)
    }

    /**
     * Where each line direction boards at [stopId] (its quays at their GTFS positions, with what boards
     * at each), for the quay bubbles of the open stop; empty if the network can't tell.
     */
    suspend fun boardingQuays(stopId: String): List<BoardingQuay> =
        runCatching { stopRepository.getBoardingQuays(stopId) }.getOrDefault(emptyList())
}
