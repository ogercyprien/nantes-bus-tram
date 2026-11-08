package com.bustramnantes.app.presentation.itinerary

import com.bustramnantes.app.domain.model.ItineraryFilters
import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.TransportMode

/*
 * The results screen's "Modes" and "Lignes" filters, pure (unit-tested in ItineraryFiltersTest):
 * which choices to offer and how a tick changes the [ItineraryFilters] the planner gets.
 *
 * - **Modes** offered = the modes of the installed network's lines, in [TransportMode] order - not
 *   just those in the results: unticking bus is how a rider asks for "tram only", which must work
 *   even when every result is a bus; and a fixed row reads the same on every search. A new mode
 *   (tram-train) shows up by itself once the network has a line of it.
 * - **Lines** offered = the lines the results of this screen have used so far (every search of it:
 *   shifts and filter changes add theirs) plus the excluded ones - unticking a line removes it from
 *   the results, it must stay in the list to be ticked again. Grouped by mode, network order inside.
 */

/** One mode's lines in the "Lignes" sheet; [modeExcluded] = all of them are off through "Modes". */
data class FilterLineGroup(
    val mode: TransportMode,
    val lines: List<Line>,
    val modeExcluded: Boolean,
)

/**
 * The filter chips and their sheets. Kept beside [ItineraryResultsUiState] so they stay put (and
 * usable) while a filtered search loads or comes back empty.
 *
 * @property filters what the shown results were planned with.
 * @property modes the network's modes, in [TransportMode] order (see the file comment).
 * @property lineGroups the lines offered, per mode.
 */
data class ItineraryFilterUiState(
    val filters: ItineraryFilters = ItineraryFilters(),
    val modes: List<TransportMode> = emptyList(),
    val lineGroups: List<FilterLineGroup> = emptyList(),
    val sort: ItinerarySort = ItinerarySort.DEPARTURE,
) {
    /** Modes excluded, for the "Modes" chip's count. */
    val excludedModeCount: Int get() = filters.excludedModes.count { it in modes }

    /** Lines excluded on their own, for the "Lignes" chip's count. */
    val excludedLineCount: Int get() = filters.excludedLineIds.size

    /** "Options" set (accessible only, limit walking), for the "Options" chip's count. */
    val optionCount: Int get() = listOf(filters.accessibleOnly, filters.lessWalking).count { it }
}

/**
 * One removable chip of the "Filtres actifs" reminder above the results: [label] says what is
 * excluded or required, [without] = the filters once it is removed (applied as is - a re-plan).
 */
data class ActiveFilterChip(val label: String, val without: ItineraryFilters)

/**
 * The "Filtres actifs" reminder: one chip per restriction, in the chips' order (modes, lines, options),
 * so a filter set on this screen is never forgotten - each removable on its own. [modeLabel] names a
 * mode (the sheets' wording: "Bus" -> "Bus exclu"); [lineName] a line id ("Ligne C1" -> "Ligne C1 exclue"), null to leave out a line the network
 * no longer has. Empty when nothing is restricted.
 */
fun activeFilterChips(
    filters: ItineraryFilters,
    modeLabel: (TransportMode) -> String,
    lineName: (String) -> String?,
): List<ActiveFilterChip> = buildList {
    filters.excludedModes.sortedBy { it.ordinal }.forEach { mode ->
        add(ActiveFilterChip("${modeLabel(mode)} exclu", filters.copy(excludedModes = filters.excludedModes - mode)))
    }
    filters.excludedLineIds.sorted().forEach { id ->
        val name = lineName(id) ?: return@forEach
        add(ActiveFilterChip("$name exclue", filters.copy(excludedLineIds = filters.excludedLineIds - id)))
    }
    if (filters.accessibleOnly) add(ActiveFilterChip("Accessible fauteuil", filters.copy(accessibleOnly = false)))
    if (filters.lessWalking) add(ActiveFilterChip("Marche limitée", filters.copy(lessWalking = false)))
}

/** Ids of the lines ridden by [journeys], in order of first use. */
fun lineIdsOf(journeys: List<Journey>): Set<String> = journeys.asSequence()
    .flatMap { it.sections.asSequence() }
    .filterIsInstance<JourneySection.Transit>()
    .mapTo(LinkedHashSet()) { it.lineId }

/**
 * The chips' state from the installed network's [networkLines] (network order), the line ids the
 * results have used ([resultLineIds]) and the current [filters].
 */
fun itineraryFilterUiState(
    networkLines: List<Line>,
    resultLineIds: Set<String>,
    filters: ItineraryFilters,
): ItineraryFilterUiState {
    val modes = networkLines.mapTo(HashSet()) { it.mode }.sortedBy { it.ordinal }
    val offered = networkLines.filter { it.id in resultLineIds || it.id in filters.excludedLineIds }
    val groups = offered.groupBy { it.mode }.toSortedMap(compareBy { it.ordinal }).map { (mode, lines) ->
        FilterLineGroup(mode = mode, lines = lines, modeExcluded = mode in filters.excludedModes)
    }
    return ItineraryFilterUiState(filters = filters, modes = modes, lineGroups = groups)
}

/**
 * Whether [mode] may be unticked: never the last mode still allowed among [available] - with every
 * mode off only a walk could be offered, and the rider would be left facing an empty list.
 */
fun ItineraryFilters.canExcludeMode(mode: TransportMode, available: List<TransportMode>): Boolean =
    mode !in excludedModes && available.any { it != mode && it !in excludedModes }

/** [mode] ticked <-> unticked; unticking the last allowed one is refused (see [canExcludeMode]). */
fun ItineraryFilters.toggleMode(mode: TransportMode, available: List<TransportMode>): ItineraryFilters = when {
    mode in excludedModes -> copy(excludedModes = excludedModes - mode)
    canExcludeMode(mode, available) -> copy(excludedModes = excludedModes + mode)
    else -> this
}

/** [lineId] ticked <-> unticked. */
fun ItineraryFilters.toggleLine(lineId: String): ItineraryFilters =
    copy(excludedLineIds = if (lineId in excludedLineIds) excludedLineIds - lineId else excludedLineIds + lineId)
