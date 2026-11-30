package com.bustramnantes.app.presentation.map

import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.transit.lines.LineMapSet

/**
 * UI state for [MapScreen]. Deliberately free of any MapLibre/Android types (LatLng, Style, …) -
 * those are owned by the Compose/View layer inside `MapScreen`/`MapStyle`, keeping this state
 * plain-Kotlin and easy to reason about.
 */
data class MapUiState(
    val stops: List<Stop> = emptyList(),
    val isLoadingStops: Boolean = true,
    /** Stop id to preselect (highlight ring + center camera), from "Voir sur la carte" or the search. */
    val preselectStopId: String? = null,
    /** Our line map (one layout per zoom) for the network in use; null until read at startup. */
    val lineMaps: LineMapSet? = null,
)
