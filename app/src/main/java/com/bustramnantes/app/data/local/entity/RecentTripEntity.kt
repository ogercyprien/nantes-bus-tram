package com.bustramnantes.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A recent itinerary search (table `recent_trip`): its two ends as searched. [fromStopId] /
 * [toStopId] are set when that end is a stop (the planner then starts or ends at its quays).
 * Kept to the 10 newest by [com.bustramnantes.app.data.repository.RecentTripRepositoryImpl].
 */
@Entity(tableName = "recent_trip")
data class RecentTripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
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
