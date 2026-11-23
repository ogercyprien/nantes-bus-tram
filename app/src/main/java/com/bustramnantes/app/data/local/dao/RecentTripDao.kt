package com.bustramnantes.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.bustramnantes.app.data.local.entity.RecentTripEntity
import kotlinx.coroutines.flow.Flow

/** The `recent_trip` table, newest first. */
@Dao
interface RecentTripDao {

    @Insert
    suspend fun insert(trip: RecentTripEntity): Long

    @Query("SELECT * FROM recent_trip ORDER BY searchedAt DESC")
    fun observeAll(): Flow<List<RecentTripEntity>>

    @Query("SELECT * FROM recent_trip")
    suspend fun getAll(): List<RecentTripEntity>

    /** Removes the rows with these two ends (before the same trip is inserted again, newest). */
    @Query("DELETE FROM recent_trip WHERE fromLabel = :fromLabel AND toLabel = :toLabel")
    suspend fun deleteTrip(fromLabel: String, toLabel: String)

    @Query("DELETE FROM recent_trip WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM recent_trip")
    suspend fun clearAll()

    @Update
    suspend fun updateAll(trips: List<RecentTripEntity>)

    /** Deletes all but the [cap] most recent rows. */
    @Query("DELETE FROM recent_trip WHERE id NOT IN (SELECT id FROM recent_trip ORDER BY searchedAt DESC LIMIT :cap)")
    suspend fun trimToCap(cap: Int)
}
