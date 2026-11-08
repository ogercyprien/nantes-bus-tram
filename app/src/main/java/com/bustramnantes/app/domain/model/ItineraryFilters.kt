package com.bustramnantes.app.domain.model

/**
 * What the itinerary planner must not use, set from the results screen's "Modes" and "Lignes"
 * filters. The planner **plans around** them (RAPTOR never scans the banned lines' routes - see
 * `RaptorRouter`'s `excludedRoutes`), so unticking a line finds another way rather than just hiding
 * the journeys that used it.
 *
 * Kept for the whole results screen - across "plus tôt / plus tard", the real-time recheck and its
 * phantom re-runs, a foreground refresh and process death (its `SavedStateHandle`) - but **not**
 * across searches: a line only means something between those two places, and a mode left excluded
 * by mistake would silently degrade every later itinerary.
 *
 * @property excludedModes every line of these modes is banned (a new [TransportMode] needs nothing
 * here).
 * @property excludedLineIds [Line.id]s banned on their own.
 * @property accessibleOnly wheelchair: board and alight only at quays, and ride only vehicles, that
 * the GTFS marks accessible (`wheelchair_boarding` / `wheelchair_accessible` = 1; unknown = no).
 * @property lessWalking "Limiter la marche": shorter walks to/from the stops and between rides (see
 * `LocalItineraryRepository`'s `LESS_WALKING_*` limits).
 */
data class ItineraryFilters(
    val excludedModes: Set<TransportMode> = emptySet(),
    val excludedLineIds: Set<String> = emptySet(),
    val accessibleOnly: Boolean = false,
    val lessWalking: Boolean = false,
) {
    /** Something is restricted. */
    val isActive: Boolean
        get() = excludedModes.isNotEmpty() || excludedLineIds.isNotEmpty() || accessibleOnly || lessWalking

    /** Whether the planner may board [lineId] (of [mode]). */
    fun allows(lineId: String, mode: TransportMode): Boolean = mode !in excludedModes && lineId !in excludedLineIds
}
