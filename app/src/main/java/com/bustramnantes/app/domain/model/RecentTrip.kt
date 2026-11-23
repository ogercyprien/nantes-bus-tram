package com.bustramnantes.app.domain.model

/**
 * An itinerary searched recently, shown as "Trajets récents" under the itinerary form (Room table
 * `recent_trip`, the 10 newest). A "Ma position" end is never recorded.
 *
 * @property fromStopId set when the Départ is a stop; [toStopId] likewise for the Arrivée.
 */
data class RecentTrip(
    val id: Long,
    val fromLabel: String,
    val fromLat: Double,
    val fromLon: Double,
    val fromStopId: String?,
    val toLabel: String,
    val toLat: Double,
    val toLon: Double,
    val toStopId: String?,
    val searchedAt: Long,
)
