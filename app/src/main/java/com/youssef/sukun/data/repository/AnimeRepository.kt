package com.youssef.sukun.data.repository
import android.content.Context
import com.youssef.sukun.R
import com.youssef.sukun.data.db.NotificationType

import com.youssef.sukun.data.api.AniListApiClient
import com.youssef.sukun.data.api.JikanApiClient
import com.youssef.sukun.data.db.AnimeDatabase
import com.youssef.sukun.data.db.AnimeEntity
import com.youssef.sukun.data.db.EpisodeEntity
import com.youssef.sukun.data.db.NotificationEntity
import com.youssef.sukun.data.db.WatchStatusEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class AnimeRepository(
    private val database: AnimeDatabase,
    private val anilistClient: AniListApiClient,
    private val jikanClient: JikanApiClient,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
    /** Optional: when set, stored notification messages are localized; otherwise Arabic. */
    private val context: Context? = null
) {
    
    // Anime DAO
    private val animeDao = database.animeDao()
    private val watchStatusDao = database.watchStatusDao()
    private val episodeDao = database.episodeDao()
    private val notificationDao = database.notificationDao()

    /**
     * In-memory copy of every anime the UI has already shown this session.
     * The details sheet reads it synchronously on open, so tapping any
     * visible anime shows its content instantly — no DB or network wait,
     * and no full error screen when the network then fails.
     */
    private val memoryCache = java.util.concurrent.ConcurrentHashMap<Int, AnimeEntity>()

    fun cachedAnime(animeId: Int): AnimeEntity? = memoryCache[animeId]

    private fun remember(anime: AnimeEntity) {
        memoryCache[anime.id] = anime
    }

    private fun rememberAll(animeList: List<AnimeEntity>) {
        for (anime in animeList) memoryCache[anime.id] = anime
    }

    // Followed (Following tab) — Room is the followed store
    fun getFollowedAnime(): Flow<List<AnimeEntity>> = animeDao.getFollowed()

    /** Follow/unfollow one anime. Returns true when it is followed afterwards. */
    suspend fun toggleFollow(anime: AnimeEntity): Boolean {
        val existing = watchStatusDao.getByAnimeId(anime.id).first()
        return if (existing != null) {
            watchStatusDao.deleteByAnimeId(anime.id)
            // Real notifications: cancel this anime's episode alarm now.
            context?.let {
                try {
                    com.youssef.sukun.notification.AlarmScheduler.cancelForAnime(it, anime.id)
                } catch (e: Exception) {
                    // Best-effort; the periodic sync also reconciles alarms.
                }
            }
            false
        } else {
            remember(anime)
            animeDao.insert(anime)
            watchStatusDao.insert(
                WatchStatusEntity(
                    animeId = anime.id,
                    status = com.youssef.sukun.data.db.WatchStatus.PLAN_TO_WATCH,
                    currentEpisode = 0,
                    currentSeason = 1,
                    isFavorite = false,
                    addedAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
            )
            // Real notifications: schedule the episode alarm immediately,
            // not at next app start.
            context?.let {
                try {
                    com.youssef.sukun.notification.AlarmScheduler.scheduleAllFromDb(it)
                } catch (e: Exception) {
                    // Best-effort; the periodic sync also reconciles alarms.
                }
            }
            true
        }
    }

    // Home Screen Data (network, Claude design). Every successful list is
    // also cached in Room, so tapping any visible anime opens its details
    // from the DB even when the network then fails (slow connection /
    // AniList rate limit) instead of a full error screen.
    /**
     * Upcoming anime appears nowhere in the app. Every list that comes back from
     * AniList passes through here before a screen or the cache sees it.
     */
    private fun List<AnimeEntity>.releasedOnly(): List<AnimeEntity> =
        filter { it.status != "NOT_YET_RELEASED" }

    private suspend fun cacheList(result: Result<List<AnimeEntity>>): Result<List<AnimeEntity>> {
        val released = result.map { it.releasedOnly() }
        released.getOrNull()?.let { rememberAll(it) }
        try {
            released.getOrNull()?.let { if (it.isNotEmpty()) animeDao.insertAll(it) }
        } catch (e: Exception) {
            // Caching is best-effort; never fail the load over it.
        }
        return released
    }

    suspend fun getHomeAiringTrending(page: Int = 1): Result<List<AnimeEntity>> =
        cacheList(anilistClient.getAiringTrending(page))

    suspend fun getHomeUpcoming(page: Int = 1): Result<List<AnimeEntity>> =
        cacheList(anilistClient.getUpcoming(page))

    suspend fun getHomeTopScored(page: Int = 1): Result<List<AnimeEntity>> =
        cacheList(anilistClient.getTopScored(page))

    suspend fun getHomeOldAnime(page: Int = 1): Result<List<AnimeEntity>> =
        cacheList(anilistClient.getOldAnime(page))

    suspend fun searchNetwork(query: String): Result<List<AnimeEntity>> =
        cacheList(anilistClient.searchNetwork(query))

    suspend fun getDaySchedule(fromSec: Long, toSec: Long, page: Int): Result<com.youssef.sukun.data.api.DayScheduleResult> {
        val result = anilistClient.getDaySchedule(fromSec, toSec, page)
        result.getOrNull()?.items?.map { it.anime }?.let { rememberAll(it) }
        try {
            result.getOrNull()?.items?.map { it.anime }?.let {
                if (it.isNotEmpty()) animeDao.insertAll(it)
            }
        } catch (e: Exception) {
            // Best-effort cache only.
        }
        return result
    }

    /**
     * Fetches one anime from the network and caches it in Room.
     * Never throws outward: a network failure, an empty flow, or a DB
     * insert failure all come back as Result.failure (the details sheet
     * shows the generic error instead of crashing).
     */
    suspend fun fetchAnimeById(animeId: Int): Result<AnimeEntity?> {
        return try {
            val result = anilistClient.getAnimeById(animeId).first()
            result.onSuccess { anime ->
                anime?.let {
                    remember(it)
                    animeDao.insert(it)
                }
            }
            result
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Rich details (trailer, characters, relations, similar) for one anime.
     * Similar/related anime are cached as minimal entities (IGNORE, never
     * overwriting fuller data) so tapping one opens its sheet with content
     * immediately, then the network refresh fills the rest.
     */
    suspend fun getMediaDetails(animeId: Int): Result<com.youssef.sukun.data.api.MediaRichDetails> {
        val result = anilistClient.getMediaDetails(animeId)
        try {
            result.getOrNull()?.let { details ->
                val minimal = (details.similar.map { Triple(it.id, it.title, it.coverUrl) } +
                    details.relations.map { Triple(it.id, it.title, it.coverUrl) })
                    .map { (id, title, coverUrl) ->
                        AnimeEntity(
                            id = id,
                            titleRomaji = title,
                            titleEnglish = title,
                            titleNative = title,
                            coverImageUrl = coverUrl,
                            bannerImageUrl = null,
                            description = null,
                            season = null,
                            seasonYear = null,
                            format = null,
                            status = null,
                            episodes = null,
                            duration = null,
                            startDate = null,
                            endDate = null,
                            nextAiringEpisode = null,
                            nextAiringAt = null,
                            averageScore = null,
                            popularity = null,
                            genres = "",
                            studios = "",
                            source = ""
                        )
                    }
                for (anime in minimal) memoryCache.putIfAbsent(anime.id, anime)
                if (minimal.isNotEmpty()) animeDao.insertIgnoreAll(minimal)
            }
        } catch (e: Exception) {
            // Best-effort cache only.
        }
        return result
    }

    /** Browse: one page of the huge library (popularity order, optional season). */
    suspend fun getBrowsePage(page: Int, season: String?, seasonYear: Int?): Result<com.youssef.sukun.data.api.BrowsePageResult> {
        val result = anilistClient.getBrowsePage(page, season, seasonYear)
            .map { it.copy(items = it.items.releasedOnly()) }
        result.getOrNull()?.items?.let { rememberAll(it) }
        try {
            result.getOrNull()?.items?.let {
                if (it.isNotEmpty()) animeDao.insertAll(it)
            }
        } catch (e: Exception) {
            // Best-effort cache only.
        }
        return result
    }

    /** Advanced filter: genre + season + year, or studio (Studio query). */
    suspend fun filterAnime(
        genres: List<String>,
        season: String?,
        seasonYear: Int?,
        studio: String?
    ): Result<List<AnimeEntity>> {
        return cacheList(
            if (!studio.isNullOrBlank()) {
                anilistClient.searchByStudio(studio.trim())
            } else {
                anilistClient.filterAnime(genres, season, seasonYear)
            }
        )
    }

    /** Random pick from the popular pages, for "ماذا أشاهد؟". */
    suspend fun getSurpriseAnime(): Result<AnimeEntity?> {
        val page = (1..5).random()
        val result = anilistClient.getTrendingPage(page).mapCatching { list ->
            list.releasedOnly().randomOrNull() ?: throw Exception("لا توجد نتائج")
        }
        result.getOrNull()?.let { remember(it) }
        try {
            result.getOrNull()?.let { animeDao.insert(it) }
        } catch (e: Exception) {
            // Best-effort cache only.
        }
        return result
    }

    /** Refreshes the next-episode data of every followed anime from the network. */
    suspend fun refreshFollowedAnime() {
        val followedIds = watchStatusDao.getAll().first().map { it.animeId }
        for (id in followedIds) {
            try {
                fetchAnimeById(id)
            } catch (e: Exception) {
                // Keep the cached copy on failure
            }
        }
    }

    fun getFollowedAnimeCount(): Flow<Int> = animeDao.getFollowedCount()

    fun getTodaysEpisodes(timezone: String): Flow<List<AnimeEntity>> {
        val (startOfDay, endOfDay) = getDayBounds(timezone)
        return animeDao.getTodaysEpisodes(startOfDay, endOfDay)
    }

    /**
     * Airing episodes only, and never a title that has not been released: an announced
     * show has nothing to play, so it does not belong in any list.
     */
    fun getUpcomingEpisodes(limit: Int = 10): Flow<List<AnimeEntity>> =
        animeDao.getUpcoming(System.currentTimeMillis(), limit)
            .map { list -> list.filter { it.status != "NOT_YET_RELEASED" } }

    fun getLatestNotifications(limit: Int = 10): Flow<List<NotificationEntity>> = notificationDao.getAll().map { it.take(limit) }

    fun getFavorites(): Flow<List<AnimeEntity>> = animeDao.getFavorites()

    // Library Screen Data
    fun getLibraryByStatus(status: String?): Flow<List<AnimeEntity>> {
        return if (status == null || status == "ALL") {
            animeDao.getAll()
        } else {
            animeDao.getByWatchStatus(status)
        }
    }

    fun getWatchStatus(animeId: Int): Flow<WatchStatusEntity?> = watchStatusDao.getByAnimeId(animeId)

    suspend fun updateWatchStatus(status: WatchStatusEntity) {
        watchStatusDao.insert(status)
    }

    suspend fun removeFromWatchlist(animeId: Int) {
        watchStatusDao.deleteByAnimeId(animeId)
    }

    fun getAllWatchStatuses(): Flow<List<WatchStatusEntity>> = watchStatusDao.getAll()

    // Schedule Screen Data
    fun getWeekEpisodes(startOfWeek: Long, endOfWeek: Long): Flow<List<EpisodeEntity>> = 
        episodeDao.getWeeksEpisodes(startOfWeek, endOfWeek)

    // Details Screen Data
    fun getAnimeById(animeId: Int): Flow<AnimeEntity?> = animeDao.getById(animeId)

    fun getEpisodesByAnimeId(animeId: Int): Flow<List<EpisodeEntity>> = episodeDao.getByAnimeId(animeId)

    fun getNextEpisode(animeId: Int, currentEpisode: Int): Flow<EpisodeEntity?> = 
        episodeDao.getNextEpisode(animeId, currentEpisode)

    fun getLatestAiredEpisode(animeId: Int): Flow<EpisodeEntity?> = episodeDao.getLatestAiredEpisode(animeId)

    // Notifications
    fun getAllNotifications(): Flow<List<NotificationEntity>> = notificationDao.getAll()

    suspend fun markNotificationAsRead(id: Int) {
        notificationDao.markAsRead(id)
    }

    suspend fun markAllNotificationsAsRead() {
        notificationDao.markAllAsRead()
    }

    suspend fun deleteNotification(id: Int) {
        notificationDao.deleteById(id)
    }

    // Search
    fun searchAnime(query: String): Flow<List<AnimeEntity>> = animeDao.search(query)

    // Sync Operations
    suspend fun syncTrendingAnime() {
        anilistClient.getTrending(1, 50).collect { result ->
            result.onSuccess { animeList ->
                animeDao.insertAll(animeList)
            }.onFailure { error ->
                // Log error
            }
        }
    }

    suspend fun syncAnimeDetails(animeId: Int) {
        anilistClient.getAnimeById(animeId).collect { result ->
            result.onSuccess { anime ->
                anime?.let { animeDao.insert(it) }
            }.onFailure { error ->
                // Log error
            }
        }
        // Also get airing schedule
        anilistClient.getAiringSchedule(animeId).collect { result ->
            result.onSuccess { episodes ->
                episodeDao.insertAll(episodes)
            }.onFailure { error ->
                // Log error
            }
        }
    }

    suspend fun syncWeeklySchedule(timezone: String) {
        jikanClient.getSchedule().collect { result ->
            result.onSuccess { scheduleMap ->
                // Process schedule and save episodes
                scheduleMap.forEach { (day, items) ->
                    items.forEach { item ->
                        // Convert to EpisodeEntity and save
                        // This is a simplified version - would need proper date parsing
                    }
                }
            }.onFailure { error ->
                // Log error
            }
        }
    }

    // Notification Helpers
    suspend fun checkAndCreateNotifications(timezone: String) {
        val now = System.currentTimeMillis()
        val (startOfDay, endOfDay) = getDayBounds(timezone)
        
        // Get episodes airing today
        val todaysEpisodes = episodeDao.getTodaysEpisodes(startOfDay, endOfDay).first()
        
        for (episode in todaysEpisodes) {
            // Check if notification already exists
            val existing = notificationDao.checkExists(
                episode.animeId, 
                episode.episodeNumber, 
                NotificationType.EPISODE_RELEASED.name
            ).first()
            
            if (existing == null && episode.isAired) {
                // Get anime info
                val anime = animeDao.getById(episode.animeId).first()
                anime?.let {
                    val notification = NotificationEntity(
                        animeId = episode.animeId,
                        episodeNumber = episode.episodeNumber,
                        title = it.titleRomaji,
                        message = context?.getString(R.string.episode_aired_msg, episode.episodeNumber, it.titleRomaji)
                            ?: "تم إصدار الحلقة ${episode.episodeNumber} من ${it.titleRomaji}",
                        type = NotificationType.EPISODE_RELEASED
                    )
                    notificationDao.insert(notification)
                }
            }
        }
        
        // Check for expected episodes (not yet confirmed as aired)
        val upcomingEpisodes = episodeDao.getUpcomingEpisodes(now, 20).first()
        
        for (episode in upcomingEpisodes) {
            if (!episode.isAired && episode.isConfirmed) {
                val existing = notificationDao.checkExists(
                    episode.animeId,
                    episode.episodeNumber,
                    NotificationType.EPISODE_EXPECTED.name
                ).first()
                
                if (existing == null) {
                    val anime = animeDao.getById(episode.animeId).first()
                    anime?.let {
                        val notification = NotificationEntity(
                            animeId = episode.animeId,
                            episodeNumber = episode.episodeNumber,
                            title = it.titleRomaji,
                            message = context?.getString(R.string.episode_expected_msg, episode.episodeNumber, it.titleRomaji)
                                ?: "الحلقة ${episode.episodeNumber} من ${it.titleRomaji} متوقعة قريباً",
                            type = NotificationType.EPISODE_EXPECTED
                        )
                        notificationDao.insert(notification)
                    }
                }
            }
        }
    }

    private fun getDayBounds(timezone: String): Pair<Long, Long> {
        val zone = java.time.ZoneId.of(timezone)
        val now = java.time.ZonedDateTime.now(zone)
        val startOfDay = now.toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        val endOfDay = now.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return startOfDay to endOfDay
    }

    // Initialize with some trending anime if empty
    suspend fun initializeIfEmpty() {
        val count = animeDao.getAll().first().size
        if (count == 0) {
            syncTrendingAnime()
        }
    }
}
