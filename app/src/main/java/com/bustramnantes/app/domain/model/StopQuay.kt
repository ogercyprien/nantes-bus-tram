package com.bustramnantes.app.domain.model

/** A line in one direction: [direction] is the GTFS `direction_id` (`"0"`/`"1"`), like [Direction.code]. */
data class LineDirection(val lineId: String, val direction: String)

/**
 * One quay of a GTFS StopPlace: where it is and what can be boarded there ([boarding]; a run the quay
 * only ends is left out, as in [ServedLine]). The map uses it to tell which directions a marker of a
 * stop split by direction stands for (Toutes Joies).
 */
data class StopQuay(val lat: Double, val lon: Double, val boarding: Set<LineDirection>)
