package com.youssef.sukun.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.youssef.sukun.data.api.AniListApiClient
import com.youssef.sukun.data.api.JikanApiClient
import com.youssef.sukun.data.db.AnimeDatabase
import com.youssef.sukun.data.repository.AnimeRepository
import com.youssef.sukun.notification.AlarmScheduler
import com.youssef.sukun.notification.NotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class SyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val database = AnimeDatabase.getDatabase(applicationContext)
            val httpClient = OkHttpClient.Builder().dns(com.youssef.sukun.data.net.DohDns).build()
            val anilistClient = AniListApiClient(httpClient)
            val jikanClient = JikanApiClient(httpClient)
            val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
            val repository = AnimeRepository(database, anilistClient, jikanClient, scope, context = applicationContext)
            
            // Get timezone from settings
            val prefs = applicationContext.getSharedPreferences("anime_radar_settings", Context.MODE_PRIVATE)
            val timezone = prefs.getString("timezone", "Asia/Tokyo") ?: "Asia/Tokyo"
            val notificationsEnabled = prefs.getBoolean("notifications_enabled", true)
            
            // Sync trending anime
            repository.syncTrendingAnime()
            
            // Sync details for followed anime
            val watchStatuses = repository.getAllWatchStatuses().first()
            watchStatuses.forEach { status ->
                repository.syncAnimeDetails(status.animeId)
            }

            // Re-schedule the exact alarms from the refreshed next-episode data,
            // so notifications keep arriving even when the app stays closed.
            try {
                AlarmScheduler.scheduleAllFromDb(applicationContext)
            } catch (e: Exception) {
            }
            try {
                MorningSummaryWorker.schedule(applicationContext)
            } catch (e: Exception) {
            }
            try {
                com.youssef.sukun.widget.TodayWidgetProvider.updateAll(applicationContext)
            } catch (e: Exception) {
            }
            
            // Sync weekly schedule
            repository.syncWeeklySchedule(timezone)
            
            // Check for new episodes and create notifications
            if (notificationsEnabled) {
                repository.checkAndCreateNotifications(timezone)
                
                // Send actual system notifications for new episodes
                val notificationManager = NotificationManager(applicationContext)
                val newNotifications = repository.getAllNotifications().first()
                    .filter { !it.isRead && it.timestamp > System.currentTimeMillis() - (15 * 60 * 1000) } // Last 15 minutes
                
                newNotifications.forEach { notification ->
                    notificationManager.showEpisodeNotification(notification)
                }
            }
            
            Result.success()
        } catch (e: Exception) {
            // Log error and retry later
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "anime_sync_work"
        
        fun schedulePeriodicSync(context: Context) {
            val constraints = androidx.work.Constraints.Builder()
                .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                .build()
            
            val syncRequest = PeriodicWorkRequestBuilder<SyncWorker>(
                15, TimeUnit.MINUTES, // 15 minutes as required
                5, TimeUnit.MINUTES // Flex interval
            )
                .setConstraints(constraints)
                .build()
            
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                syncRequest
            )
        }
        
        fun cancelSync(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
