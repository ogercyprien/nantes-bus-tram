package com.bustramnantes.app.presentation.line

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.app.domain.repository.DisruptionRepository
import com.bustramnantes.app.domain.repository.LineRepository
import com.bustramnantes.app.domain.repository.StopRepository
import com.bustramnantes.app.domain.util.LineDisplayOrder
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock

/** A stop of the line sheet, with the other lines that serve it (trams first). */
data class LineStopRow(val stop: Stop, val otherLines: List<Line>)

/**
 * The line sheet: [line], its two directions ([directionCode] chosen), the stops of that direction
 * in order, and the line's notices in force.
 */
data class LineDetailUiState(
    val line: Line? = null,
    val directionCode: String = "0",
    val stops: List<LineStopRow> = emptyList(),
    val isLoading: Boolean = true,
    val disruptions: List<Disruption> = emptyList(),
    val linesById: Map<String, Line> = emptyMap(),
    val openDisruption: Disruption? = null,
)

/** Backs the line sheet ([Screen.LineDetail][com.bustramnantes.app.presentation.common.navigation.Screen.LineDetail]). */
@HiltViewModel
class LineDetailViewModel @Inject constructor(
    private val lineRepository: LineRepository,
    private val stopRepository: StopRepository,
    private val disruptionRepository: DisruptionRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val lineId: String = savedStateHandle.get<String>("lineId").orEmpty()

    private val _uiState = MutableStateFlow(LineDetailUiState())
    val uiState: StateFlow<LineDetailUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val line = lineRepository.getLineById(lineId)
            val all = lineRepository.observeLines().first()
            val first = line?.directions?.firstOrNull()?.code ?: "0"
            _uiState.update { it.copy(line = line, directionCode = first, linesById = all.associateBy { l -> l.id }) }
            loadStops(first)
        }
        viewModelScope.launch {
            disruptionRepository.disruptions.collect { all ->
                val now = Clock.System.now()
                _uiState.update { s -> s.copy(disruptions = all.filter { it.isActiveAt(now) && it.concernsLine(lineId) }) }
            }
        }
        viewModelScope.launch { disruptionRepository.refreshIfStale() }
    }

    /** A direction chip. */
    fun onDirectionSelected(code: String) {
        if (code == _uiState.value.directionCode) return
        _uiState.update { it.copy(directionCode = code) }
        loadStops(code)
    }

    fun onDisruptionClicked(disruption: Disruption?) {
        _uiState.update { it.copy(openDisruption = disruption) }
    }

    private fun loadStops(code: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val stops = stopRepository.getLineStops(lineId, code)
            val byShortName = _uiState.value.linesById.values.associateBy { it.shortName }
            val shortName = _uiState.value.line?.shortName
            val rows = stops.map { stop ->
                LineStopRow(stop, stop.linkedLines.filter { it != shortName }.mapNotNull(byShortName::get).sortedWith(LineDisplayOrder))
            }
            _uiState.update { it.copy(stops = rows, isLoading = false) }
        }
    }
}
