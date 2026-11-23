package com.bustramnantes.app.domain.repository

import com.bustramnantes.app.domain.model.RecentTrip
import kotlinx.coroutines.flow.Flow

/** The itinerary form's "Trajets récents". */
interface RecentTripRepository {
    /** Newest first. */
    fun observeRecentTrips(): Flow<List<RecentTrip>>

    /** Records [trip] as the newest; the same two ends searched again replace the older row. */
    suspend fun addRecentTrip(trip: RecentTrip)

    suspend fun deleteRecentTrip(id: Long)

    suspend fun clearRecentTrips()
}
