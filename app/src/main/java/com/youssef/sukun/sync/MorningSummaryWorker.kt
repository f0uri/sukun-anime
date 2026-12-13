package com.youssef.sukun.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.youssef.sukun.data.api.AniListApiClient
import com.youssef.sukun.data.api.JikanApiClient
import com.youssef.sukun.R
import com.youssef.sukun.data.db.AnimeDatabase
import com.youssef.sukun.data.repository.AnimeRepository
import com.youssef.sukun.notification.NotificationManager
import com.youssef.sukun.ui.common.formatTimeHHmm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * Daily morning summary: one notification at 08:00 (device time) listing
 * today's episodes — title, episode number and time each. Skipped when
 * nothing airs today or when the summary is disabled in Settings.
 */
class MorningSummaryWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val prefs = applicationContext.getSharedPreferences("anime_radar_settings", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("morning_summary_enabled", true)) return Result.success()
            if (!prefs.getBoolean("notifications_enabled", true)) return Result.success()
            val timezone = prefs.getString("timezone", "Asia/Tokyo") ?: "Asia/Tokyo"

            val database = AnimeDatabase.getDatabase(applicationContext)
            val httpClient = OkHttpClient.Builder().dns(com.youssef.sukun.data.net.DohDns).build()
            val repository = AnimeRepository(
                database,
                AniListApiClient(httpClient),
                JikanApiClient(httpClient),
                CoroutineScope(Dispatchers.IO + SupervisorJob()),
                context = applicationContext
            )

            val zone = ZoneId.of(timezone)
            val today = ZonedDateTime.now(zone).toLocalDate()
            val fromSec = today.atStartOfDay(zone).toEpochSecond()
            val toSec = today.plusDays(1).atStartOfDay(zone).toEpochSecond()
            val result = repository.getDaySchedule(fromSec - 1, toSec, 1)
            val items = result.getOrNull()?.items.orEmpty()
            if (items.isEmpty()) return Result.success()

            val lines = items.take(8).map { item ->
                val title = item.anime.titleEnglish?.takeIf { it.isNotBlank() } ?: item.anime.titleRomaji
                applicationContext.getString(
                    R.string.summary_line,
                    formatTimeHHmm(item.airingAtSec * 1000L, zone),
                    title,
                    item.episode
                )
            }
            NotificationManager(applicationContext).showMorningSummary(lines)
            try {
                com.youssef.sukun.widget.TodayWidgetProvider.updateAll(applicationContext)
            } catch (e: Exception) {
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "morning_summary_work"

        /** Next 08:00 (device time), in milliseconds from now. */
        private fun millisUntilNext8am(): Long {
            val now = ZonedDateTime.now(ZoneId.systemDefault())
            var next = now.withHour(8).withMinute(0).withSecond(0).withNano(0)
            if (!next.isAfter(now)) next = next.plusDays(1)
            return java.time.Duration.between(now, next).toMillis()
        }

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<MorningSummaryWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(millisUntilNext8am(), TimeUnit.MILLISECONDS)
                .setConstraints(
                    androidx.work.Constraints.Builder()
                        .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
