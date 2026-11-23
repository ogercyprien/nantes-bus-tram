package com.bustramnantes.app.data.repository

import com.bustramnantes.app.data.local.dao.RecentTripDao
import com.bustramnantes.app.data.local.entity.RecentTripEntity
import com.bustramnantes.app.domain.model.RecentTrip
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** "Trajets récents": the same two ends replace the older row, the ten newest kept. */
class RecentTripRepositoryTest {

    /** The DAO's SQL, in memory. */
    private class MemoryDao : RecentTripDao {
        val rows = MutableStateFlow<List<RecentTripEntity>>(emptyList())
        private var nextId = 1L
        override suspend fun insert(trip: RecentTripEntity): Long { val id = nextId++; rows.value = rows.value + trip.copy(id = id); return id }
        override fun observeAll(): Flow<List<RecentTripEntity>> = rows.map { list -> list.sortedByDescending { it.searchedAt } }
        override suspend fun getAll() = rows.value
        override suspend fun deleteTrip(fromLabel: String, toLabel: String) { rows.value = rows.value.filterNot { it.fromLabel == fromLabel && it.toLabel == toLabel } }
        override suspend fun deleteById(id: Long) { rows.value = rows.value.filterNot { it.id == id } }
        override suspend fun clearAll() { rows.value = emptyList() }
        override suspend fun updateAll(trips: List<RecentTripEntity>) = Unit
        override suspend fun trimToCap(cap: Int) { rows.value = rows.value.sortedByDescending { it.searchedAt }.take(cap) }
    }

    private fun trip(from: String, to: String, at: Long) = RecentTrip(0, from, 0.0, 0.0, null, to, 1.0, 1.0, null, at)

    @Test
    fun `the same trip searched again moves to the top, once`() = runTest {
        val repo = RecentTripRepositoryImpl(MemoryDao())
        repo.addRecentTrip(trip("Commerce", "Chanzy", 1))
        repo.addRecentTrip(trip("Michelet", "Gare Sud", 2))
        repo.addRecentTrip(trip("Commerce", "Chanzy", 3))
        assertEquals(listOf("Commerce", "Michelet"), repo.observeRecentTrips().first().map { it.fromLabel })
    }

    @Test
    fun `only the ten newest are kept, and a trip can be deleted`() = runTest {
        val repo = RecentTripRepositoryImpl(MemoryDao())
        (1..12).forEach { repo.addRecentTrip(trip("A$it", "B", it.toLong())) }
        val kept = repo.observeRecentTrips().first()
        assertEquals(RecentTripRepositoryImpl.MAX_RECENT_TRIPS, kept.size)
        assertEquals("A12", kept.first().fromLabel)
        repo.deleteRecentTrip(kept.first().id)
        assertEquals("A11", repo.observeRecentTrips().first().first().fromLabel)
    }
}
