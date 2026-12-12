package com.youssef.sukun.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Embedded
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EpisodeDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(episodes: List<EpisodeEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(episode: EpisodeEntity)

    @Update
    suspend fun update(episode: EpisodeEntity)

    @Query("SELECT * FROM episodes WHERE animeId = :animeId ORDER BY episodeNumber ASC")
    fun getByAnimeId(animeId: Int): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episodes WHERE animeId = :animeId AND episodeNumber = :episodeNumber")
    fun getByAnimeIdAndNumber(animeId: Int, episodeNumber: Int): Flow<EpisodeEntity?>

    @Query("SELECT * FROM episodes WHERE animeId = :animeId AND episodeNumber > :currentEpisode ORDER BY episodeNumber ASC LIMIT 1")
    fun getNextEpisode(animeId: Int, currentEpisode: Int): Flow<EpisodeEntity?>

    @Query("SELECT * FROM episodes WHERE animeId = :animeId AND isAired = 1 ORDER BY episodeNumber DESC LIMIT 1")
    fun getLatestAiredEpisode(animeId: Int): Flow<EpisodeEntity?>

    @Query("SELECT * FROM episodes WHERE airDate IS NOT NULL AND airDate > :now ORDER BY airDate ASC LIMIT :limit")
    fun getUpcomingEpisodes(now: Long, limit: Int): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episodes WHERE airDate IS NOT NULL AND airDate > :startOfDay AND airDate < :endOfDay ORDER BY airDate ASC")
    fun getTodaysEpisodes(startOfDay: Long, endOfDay: Long): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episodes WHERE airDate IS NOT NULL AND airDate >= :startOfWeek AND airDate < :endOfWeek ORDER BY airDate ASC")
    fun getWeeksEpisodes(startOfWeek: Long, endOfWeek: Long): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episodes WHERE airDate IS NOT NULL AND airDate >= :startOfWeek AND airDate < :endOfWeek ORDER BY airDate ASC")
    fun getWeekEpisodesWithAnime(startOfWeek: Long, endOfWeek: Long): Flow<List<EpisodeWithAnime>>

    @Transaction
    @Query("SELECT * FROM episodes WHERE animeId = :animeId ORDER BY episodeNumber ASC")
    fun getEpisodesWithAnime(animeId: Int): Flow<List<EpisodeWithAnime>>

    @Query("DELETE FROM episodes WHERE animeId = :animeId")
    suspend fun deleteByAnimeId(animeId: Int)

    @Query("DELETE FROM episodes WHERE updatedAt < :threshold")
    suspend fun deleteOld(threshold: Long)
}

data class EpisodeWithAnime(
    @Embedded val episode: EpisodeEntity,
    @Relation(
        parentColumn = "animeId",
        entityColumn = "id"
    ) val anime: AnimeEntity?
)
