package com.youssef.sukun.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AnimeDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(animeList: List<AnimeEntity>)

    /** Minimal similar/related rows: never overwrite fuller cached data. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreAll(animeList: List<AnimeEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(anime: AnimeEntity)

    @Update
    suspend fun update(anime: AnimeEntity)

    @Query("SELECT * FROM anime WHERE id = :id")
    fun getById(id: Int): Flow<AnimeEntity?>

    @Query("SELECT * FROM anime WHERE id IN (:ids)")
    fun getByIds(ids: List<Int>): Flow<List<AnimeEntity>>

    @Query("SELECT * FROM anime WHERE (status IS NULL OR status != 'NOT_YET_RELEASED') ORDER BY titleRomaji ASC")
    fun getAll(): Flow<List<AnimeEntity>>

    @Query("SELECT * FROM anime WHERE (status IS NULL OR status != 'NOT_YET_RELEASED') AND (titleRomaji LIKE '%' || :query || '%' OR titleEnglish LIKE '%' || :query || '%' OR titleNative LIKE '%' || :query || '%') ORDER BY titleRomaji ASC")
    fun search(query: String): Flow<List<AnimeEntity>>

    @Query("SELECT * FROM anime WHERE nextAiringAt IS NOT NULL AND nextAiringAt > :now ORDER BY nextAiringAt ASC LIMIT :limit")
    fun getUpcoming(now: Long, limit: Int): Flow<List<AnimeEntity>>

    @Query("SELECT * FROM anime WHERE nextAiringAt IS NOT NULL AND nextAiringAt > :startOfDay AND nextAiringAt < :endOfDay ORDER BY nextAiringAt ASC")
    fun getTodaysEpisodes(startOfDay: Long, endOfDay: Long): Flow<List<AnimeEntity>>

    @Query("DELETE FROM anime WHERE updatedAt < :threshold")
    suspend fun deleteOld(threshold: Long)

    @Transaction
    @Query("SELECT * FROM anime WHERE id IN (SELECT animeId FROM watch_status WHERE status = :status) ORDER BY titleRomaji ASC")
    fun getByWatchStatus(status: String): Flow<List<AnimeEntity>>

    @Transaction
    @Query("SELECT * FROM anime WHERE id IN (SELECT animeId FROM watch_status WHERE isFavorite = 1) ORDER BY titleRomaji ASC")
    fun getFavorites(): Flow<List<AnimeEntity>>

    @Transaction
    @Query("SELECT * FROM anime WHERE id IN (SELECT animeId FROM watch_status) ORDER BY titleRomaji ASC")
    fun getFollowed(): Flow<List<AnimeEntity>>

    @Query("SELECT COUNT(*) FROM anime WHERE id IN (SELECT animeId FROM watch_status)")
    fun getFollowedCount(): Flow<Int>
}
