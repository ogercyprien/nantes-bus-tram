package com.bustramnantes.app.presentation.common.navigation

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/**
 * A place chosen in the search screen's pick mode, handed back to the itinerary form on the
 * Itinerary entry's `SavedStateHandle` under [Screen.Itinerary.PICKED_ENDPOINT_KEY].
 *
 * @property target [SearchPrefillTarget] name: the field it goes to.
 * @property stopId set for a stop (the planner starts or ends at its quays), `null` for an address
 *   or "Ma position".
 */
@Parcelize
data class PickedEndpoint(
    val target: String,
    val label: String,
    val lat: Double,
    val lon: Double,
    val stopId: String?,
) : Parcelable
