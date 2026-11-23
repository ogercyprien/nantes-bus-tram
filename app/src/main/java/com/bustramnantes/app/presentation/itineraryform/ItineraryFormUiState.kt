package com.bustramnantes.app.presentation.itineraryform

import com.bustramnantes.app.domain.model.AddressResult
import com.bustramnantes.app.domain.model.RecentTrip
import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.app.presentation.common.navigation.SearchPrefillTarget
import com.bustramnantes.app.presentation.common.utils.DepartureTimeMode
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/** Label of the user's position as an endpoint. */
const val MY_POSITION = "Ma position"

/**
 * One end of the trip: a stop, a free address, or the user's position (resolved to coordinates
 * only when "Chercher" is pressed).
 */
sealed class ItineraryEndpoint {
    abstract val label: String

    /** Set for a stop: the planner starts or ends at its quays, with no walk. */
    open val stopId: String? get() = null

    /** A stop of the network. */
    data class FromStop(val stop: Stop) : ItineraryEndpoint() {
        override val label: String get() = stop.name
        override val stopId: String get() = stop.id
    }

    /** A free address (or a position handed over with its coordinates). */
    data class FromAddress(val address: AddressResult) : ItineraryEndpoint() {
        override val label: String get() = address.label
    }

    /** "Ma position": the device's location at the time of the search. Never recorded as a recent trip. */
    data object CurrentLocation : ItineraryEndpoint() {
        override val label: String get() = MY_POSITION
    }

    /** Coordinates, `null` for [CurrentLocation] (looked up at search time). */
    val position: Pair<Double, Double>?
        get() = when (this) {
            is FromStop -> stop.lat to stop.lon
            is FromAddress -> address.lat to address.lon
            CurrentLocation -> null
        }

    /** The user's position, whichever way it got here (the default, or picked "Ma position"). */
    val isMyPosition: Boolean get() = this == CurrentLocation || label == MY_POSITION
}

/** A favourite stop offered as "Vers un favori". */
data class FavoriteDestination(val stop: Stop)

/** Single source of truth of the Itinéraire tab (the form), see [ItineraryFormViewModel]. */
data class ItineraryFormUiState(
    /** Last day of the installed timetable - the date picker stops there. */
    val scheduleFeedEnd: LocalDate? = null,
    val from: ItineraryEndpoint? = null,
    val to: ItineraryEndpoint? = null,
    val departureTimeMode: DepartureTimeMode = DepartureTimeMode.NOW,
    /**
     * The instant [departureTimeMode] pins - a departure for `DEPART_AT`, an arrival deadline for
     * `ARRIVE_BY`. Always `null` for `NOW`.
     */
    val departureDateTime: LocalDateTime? = null,
    /** "Trajets récents", newest first, at most [MAX_RECENT_TRIPS_SHOWN]. */
    val recentTrips: List<RecentTrip> = emptyList(),
    /** "Vers un favori": distinct favourite stops, at most [MAX_FAVORITE_DESTINATIONS]. */
    val favoriteDestinations: List<FavoriteDestination> = emptyList(),
    /** "Chercher" is resolving "Ma position". */
    val isLocating: Boolean = false,
) {
    /** Both ends are set: "Chercher" is enabled. */
    val canSearchJourneys: Boolean get() = from != null && to != null

    /** The endpoint of [target]. */
    fun endpoint(target: SearchPrefillTarget): ItineraryEndpoint? =
        if (target == SearchPrefillTarget.DEPART) from else to
}

const val MAX_RECENT_TRIPS_SHOWN = 5
const val MAX_FAVORITE_DESTINATIONS = 6

/** One-shot effects of the form. */
sealed interface ItineraryFormEffect {
    /** Go to the results (an `itinerary_results` route). */
    data class OpenResults(val route: String) : ItineraryFormEffect

    /** A snackbar. */
    data class ShowMessage(val message: String) : ItineraryFormEffect
}

/** Snackbar when "Ma position" cannot be resolved at search time. */
const val POSITION_NOT_FOUND_MESSAGE = "Position introuvable, choisissez un point de départ"
