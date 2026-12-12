package com.youssef.sukun.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchStatusDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(status: WatchStatusEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(statusList: List<WatchStatusEntity>)

    @Update
    suspend fun update(status: WatchStatusEntity)

    @Query("SELECT * FROM watch_status WHERE animeId = :animeId")
    fun getByAnimeId(animeId: Int): Flow<WatchStatusEntity?>

    @Query("SELECT * FROM watch_status WHERE status = :status")
    fun getByStatus(status: String): Flow<List<WatchStatusEntity>>

    @Query("SELECT * FROM watch_status WHERE isFavorite = 1")
    fun getFavorites(): Flow<List<WatchStatusEntity>>

    @Query("SELECT * FROM watch_status")
    fun getAll(): Flow<List<WatchStatusEntity>>

    @Query("DELETE FROM watch_status WHERE animeId = :animeId")
    suspend fun deleteByAnimeId(animeId: Int)

    @Query("SELECT COUNT(*) FROM watch_status")
    fun getCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM watch_status WHERE status = 'WATCHING'")
    fun getWatchingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM watch_status WHERE status = 'COMPLETED'")
    fun getCompletedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM watch_status WHERE status = 'ON_HOLD'")
    fun getOnHoldCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM watch_status WHERE status = 'PLAN_TO_WATCH'")
    fun getPlanToWatchCount(): Flow<Int>
}
