package com.bustramnantes.app.presentation.stop

import com.bustramnantes.app.domain.util.DepartureGroup
import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.domain.model.Favorite
import com.bustramnantes.app.domain.model.FavoriteType
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.LineDirection
import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.app.domain.util.StopDisruptions

/**
 * Single state holder for [StopDetailViewModel] - one `UiState` per screen, exposed via
 * `StateFlow`. Covers both the common "real stop" path and the best-effort "address" path (see
 * class doc on [StopDetailViewModel]).
 */
data class StopDetailUiState(
    val stopId: String,
    val isLoadingStop: Boolean = true,
    val stop: Stop? = null,
    val stopNotFound: Boolean = false,

    /**
     * Lines serving this stop, resolved from the local cache - shown as colored
     * badges under the stop name and available offline (from [Stop.linkedLines]).
     */
    val stopLines: List<Line> = emptyList(),

    /** `true` when this sheet was opened for arbitrary coordinates rather than a resolved [Stop]. */
    val addressMode: Boolean = false,
    val addressLabel: String? = null,
    val addressLat: Double? = null,
    val addressLon: Double? = null,

    /** From the optional `lineId`/`direction` nav args - pre-focuses a section in the departures list. */
    val focusedLineId: String? = null,
    val focusedDirection: String? = null,

    /**
     * The map's pick on a stop split by direction (Toutes Joies): the line directions boarding at
     * the tapped marker. Highlighted like [focusedLineId] and listed first; the rest of the stop follows.
     */
    val focusedDirections: Set<LineDirection> = emptySet(),

    val isLoadingDepartures: Boolean = true,
    val departureGroups: List<DepartureGroup> = emptyList(),
    val departuresErrorMessage: String? = null,
    val lastUpdatedAtEpochMs: Long? = null,
    /**
     * The board was composed without SIRI (GTFS-RT overlay / timetable, while the shared real-time
     * budget is spent or offline): shown as a discreet "provisoire" note until the next SIRI slot.
     */
    val isProvisional: Boolean = false,
    /** What the board's real-time state is, for the line above the departures (see [RealtimeStatus]). */
    val realtimeStatus: RealtimeStatus? = null,

    /** Disruption notices in force (or starting soon) at this stop or on its lines. */
    val disruptions: StopDisruptions = StopDisruptions.NONE,
    /** Lines with one of [disruptions] in force now - an amber dot on their badges. */
    val disruptedLineIds: Set<String> = emptySet(),
    /** The line catalog by id, for the badges of each notice. */
    val linesById: Map<String, Line> = emptyMap(),
    /** The notice opened in a dialog, if any. */
    val openDisruption: Disruption? = null,

    val favoritesForStop: List<Favorite> = emptyList(),
    /** The favorite dialog shown over the sheet, if any (see [FavoriteDialog]). */
    val favoriteDialog: FavoriteDialog? = null,
    val isSavingFavorite: Boolean = false,
) {
    val displayName: String get() = stop?.name ?: addressLabel ?: "Arrêt"

    /** Whether [group]'s block is highlighted: the nav args' line (+ direction) or one of [focusedDirections]. */
    fun isFocused(group: DepartureGroup): Boolean =
        (group.lineId == focusedLineId && (focusedDirection == null || group.direction.code == focusedDirection)) ||
            LineDirection(group.lineId, group.direction.code) in focusedDirections

    /**
     * The headsigns of [focusedDirections] ("Jonelière", or "Jonelière / Gare SNCF" when the lines
     * of the tapped marker go different ways), for the header's "(direction …)"; null without focus.
     */
    val focusedDirectionLabel: String?
        get() = departureGroups
            .filter { LineDirection(it.lineId, it.direction.code) in focusedDirections }
            .map { it.direction.name }
            .filter { it.isNotBlank() }
            .distinct()
            .takeIf { it.isNotEmpty() }
            ?.joinToString(" / ")

    /** The direction names of [focusedDirections], for the header's "Côté …" ([focusSubtitle]). */
    val focusedDirectionNames: List<String>
        get() = departureGroups
            .filter { LineDirection(it.lineId, it.direction.code) in focusedDirections }
            .map { it.direction.name }

    val hasAnyFavorite: Boolean get() = favoritesForStop.isNotEmpty()

    val displayLat: Double? get() = stop?.lat ?: addressLat
    val displayLon: Double? get() = stop?.lon ?: addressLon

    /** Whether the departures section should render at all (address-only mode has none). */
    val showDeparturesSection: Boolean get() = !addressMode
}

/**
 * The favorite dialogs behind the star action. With no favorite at the stop the star opens [Add]
 * directly; otherwise [Manage] ("Favoris à …"), from which [Add] and [Edit] are reached - and
 * "Annuler" there goes back to it ([fromManage]).
 */
sealed interface FavoriteDialog {
    data object Manage : FavoriteDialog

    data class Add(val fromManage: Boolean) : FavoriteDialog

    /** Rewrites favorite [favoriteId] in place; also opened straight from Home's "Modifier". */
    data class Edit(val favoriteId: String, val fromManage: Boolean) : FavoriteDialog
}

/** The real-time state of a Stop Detail board, as told to the rider above the departures. */
sealed interface RealtimeStatus {
    /** Fresh SIRI data (this or the previous 30 s slot). */
    data class Live(val fetchedAtMs: Long) : RealtimeStatus

    /** A cached SIRI snapshot a few minutes old; [refreshing] when fresher data is on its way. */
    data class Cached(val fetchedAtMs: Long, val refreshing: Boolean) : RealtimeStatus

    /** Timetable for now; the real-time data is being fetched (next shared slot). */
    data object Fetching : RealtimeStatus

    /** Okina just failed (offline, rate-limited by another device on the same IP): timetable only. */
    data object Unavailable : RealtimeStatus

    /** A stop real time doesn't cover (a bac landing): the timetable is the board. */
    data object TimetableOnly : RealtimeStatus
}

/** User intents for [StopDetailViewModel.onEvent] - events enter via onEvent(intent). */
sealed interface StopDetailEvent {
    /** Star icon tapped in the actions row. */
    data object FavoriteActionClicked : StopDetailEvent

    /** "Ajouter un favori à cet arrêt" in [StopFavoritesDialog]. */
    data object AddFavoriteClicked : StopDetailEvent

    /** "Modifier" on a favorite row of [StopFavoritesDialog]. */
    data class EditFavoriteClicked(val favoriteId: String) : StopDetailEvent

    /** "Retirer" on a favorite row, or "Retirer ce favori" in the editor. */
    data class RemoveFavoriteClicked(val favorite: Favorite) : StopDetailEvent

    /** "Annuler" on the "Favori ajouté" snackbar: removes [favorite] again, silently. */
    data class UndoAddFavoriteClicked(val favorite: Favorite) : StopDetailEvent

    /** "Annuler" on the "Favori retiré" snackbar: puts [favorite] back as it was. */
    data class UndoRemoveFavoriteClicked(val favorite: Favorite) : StopDetailEvent

    /** "Enregistrer" in [FavoriteGranularityDialog]: adds, or rewrites the edited favorite. */
    data class FavoriteGranularityChosen(
        val type: FavoriteType,
        val lineId: String?,
        val lineShortName: String?,
        val lineColor: String?,
        val lineTextColor: String?,
        val direction: String?,
        val directionName: String?,
    ) : StopDetailEvent

    data object DismissFavoriteDialog : StopDetailEvent
    data object PlanFromHereClicked : StopDetailEvent
    data object PlanToHereClicked : StopDetailEvent
    data object RetryDeparturesClicked : StopDetailEvent

    /** "Voir sur la carte" - show this stop on the map with the sheet lowered to a peek. */
    data object ShowOnMapClicked : StopDetailEvent

    /** A disruption notice tapped - opens it in a dialog. */
    data class DisruptionClicked(val disruption: Disruption) : StopDetailEvent

    data object DismissDisruption : StopDetailEvent

    /** "Horaires théoriques" tapped on a line+direction row - open its full scheduled timetable. */
    data class TimetableClicked(val group: DepartureGroup) : StopDetailEvent

    /**
     * "Où monter" tapped on a line+direction row (the Plan tab's sheet only): focus that direction and
     * show its quay on the map ([StopDetailEffect.LocateOnMap]).
     */
    data class LocateDirectionClicked(val group: DepartureGroup) : StopDetailEvent
}

/** One-shot side effects, delivered via SharedFlow. */
sealed interface StopDetailEffect {
    /** "Départ d'ici" / "Arrivée ici": open the Itinéraire tab on [route] (a `Screen.Itinerary` route). */
    data class NavigateToItinerary(val route: String) : StopDetailEffect
    /** A snackbar; with [actionLabel], tapping it sends [action] back to the ViewModel. */
    data class ShowMessage(
        val message: String,
        val actionLabel: String? = null,
        val action: StopDetailEvent? = null,
    ) : StopDetailEffect

    /** Open the map centered on this stop (preselected + search bar prefilled), sheet lowered. */
    data class ShowOnMap(val stopId: String, val stopName: String) : StopDetailEffect

    /**
     * Show where [direction] boards on the map (the Plan tab moves the camera to its quay's bubble).
     * Sent on every tap, even when the focus doesn't change: the map may have been moved since.
     */
    data class LocateOnMap(val direction: LineDirection) : StopDetailEffect

    /** Open the theoretical-timetable screen for a line+direction at this stop (today's date). */
    data class OpenTimetable(
        val stopId: String,
        val lineNumber: String,
        val directionId: Int,
        val stopName: String,
    ) : StopDetailEffect
}
