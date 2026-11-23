package com.bustramnantes.app.data.repository

import com.bustramnantes.app.data.local.dao.RecentTripDao
import com.bustramnantes.app.data.local.entity.RecentTripEntity
import com.bustramnantes.app.domain.model.RecentTrip
import com.bustramnantes.app.domain.repository.RecentTripRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Room-backed [RecentTripRepository]: upsert on the pair of ends, the [MAX_RECENT_TRIPS] newest kept. */
class RecentTripRepositoryImpl @Inject constructor(
    private val dao: RecentTripDao,
) : RecentTripRepository {

    override fun observeRecentTrips(): Flow<List<RecentTrip>> =
        dao.observeAll().map { entities -> entities.map(RecentTripEntity::toDomain) }

    override suspend fun addRecentTrip(trip: RecentTrip) {
        dao.deleteTrip(trip.fromLabel, trip.toLabel)
        dao.insert(trip.toEntity().copy(id = 0))
        dao.trimToCap(MAX_RECENT_TRIPS)
    }

    override suspend fun deleteRecentTrip(id: Long) = dao.deleteById(id)

    override suspend fun clearRecentTrips() = dao.clearAll()

    companion object {
        const val MAX_RECENT_TRIPS = 10
    }
}

internal fun RecentTripEntity.toDomain(): RecentTrip =
    RecentTrip(id, fromLabel, fromLat, fromLon, fromStopId, toLabel, toLat, toLon, toStopId, searchedAt)

internal fun RecentTrip.toEntity(): RecentTripEntity =
    RecentTripEntity(id, fromLabel, fromLat, fromLon, fromStopId, toLabel, toLat, toLon, toStopId, searchedAt)
