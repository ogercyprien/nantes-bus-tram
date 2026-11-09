package com.bustramnantes.app.domain.model

/** A line in one direction: [direction] is the GTFS `direction_id` (`"0"`/`"1"`), like [Direction.code]. */
data class LineDirection(val lineId: String, val direction: String)

/**
 * One quay of a GTFS StopPlace: where it is and what can be boarded there ([boarding]; a run the quay
 * only ends is left out, as in [ServedLine]). The map uses it to tell which directions a marker of a
 * stop split by direction stands for (Toutes Joies).
 */
data class StopQuay(val lat: Double, val lon: Double, val boarding: Set<LineDirection>)

/**
 * One line direction boardable at a [BoardingQuay], with what its map bubble shows: the badge
 * ([lineNumber], colours **without** `#` like [Line.color], [mode] for the badge's shape) and the
 * direction's canonical name ([directionName], the most common headsign - the same name as the Stop
 * Detail block of that direction, so the bubble and the sheet read alike).
 */
data class QuayLine(
    val lineId: String,
    val lineNumber: String,
    val lineColor: String,
    val lineTextColor: String,
    val mode: TransportMode,
    val direction: String,
    val directionName: String,
) {
    val lineDirection: LineDirection get() = LineDirection(lineId, direction)
}

/**
 * Where to board at a stop: the exact GTFS position of a quay (the pole on the pavement, not the
 * stop's marker on the map's lines) and the line directions boarding there ([lines], terminus-aware:
 * a direction the quay only ends is left out; ordered like the line catalogue, then by direction).
 * Quays of a merged stop's every member StopPlace count ([stopPlaceId] = the quay's own one); quays a
 * few metres apart (the same pole listed twice) are one boarding point.
 *
 * Shown as bubbles on the Plan tab when a stop is open: at Rond-Point de Rennes the 26 and the C2 don't
 * board at the same place, at Bretéché the two C6 directions are not even facing each other.
 */
data class BoardingQuay(
    val stopPlaceId: String,
    val lat: Double,
    val lon: Double,
    val lines: List<QuayLine>,
) {
    /** The line directions boarding here, for the sheet's focus ([LineDirection] like its blocks). */
    val lineDirections: Set<LineDirection> get() = lines.mapTo(LinkedHashSet()) { it.lineDirection }
}
