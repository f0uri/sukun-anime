package com.youssef.sukun.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.youssef.sukun.R
import com.youssef.sukun.data.db.AnimeDatabase
import com.youssef.sukun.data.db.AnimeEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Label for the notification timing offset (minutes before airing). */
@Composable
fun notificationOffsetLabel(minutes: Int): String = when (minutes) {
    10 -> stringResource(R.string.offset_10)
    30 -> stringResource(R.string.offset_30)
    else -> stringResource(R.string.offset_at_airing)
}

/**
 * Exact-alarm engine: one alarm per followed anime, fired at
 * nextAiringAt minus the user's chosen offset, so the notification
 * arrives even when the app is closed. Falls back to an inexact alarm
 * when the system did not grant SCHEDULE_EXACT_ALARM.
 */
object AlarmScheduler {

    private const val PREFS = "anime_radar_settings"
    private const val ACTION_EPISODE_ALARM = "com.youssef.sukun.EPISODE_ALARM"

    fun getOffsetMinutes(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt("notification_offset_minutes", 0)

    /** Re-reads the followed anime from Room and (re)schedules every alarm. */
    suspend fun scheduleAllFromDb(context: Context) {
        withContext(Dispatchers.IO) {
            try {
                val db = AnimeDatabase.getDatabase(context.applicationContext)
                val followed = db.animeDao().getFollowed().first()
                scheduleAll(context.applicationContext, followed)
            } catch (e: Exception) {
                // Alarms are best-effort; the periodic SyncWorker retries them.
            }
        }
    }

    fun scheduleAll(context: Context, followed: List<AnimeEntity>) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val offsetMs = getOffsetMinutes(context) * 60_000L
        val now = System.currentTimeMillis()
        for (anime in followed) {
            val episode = anime.nextAiringEpisode ?: continue
            val airingAt = anime.nextAiringAt ?: continue
            val triggerAt = airingAt - offsetMs
            if (triggerAt <= now) continue
            val intent = Intent(context, EpisodeAlarmReceiver::class.java).apply {
                action = ACTION_EPISODE_ALARM
                putExtra("anime_id", anime.id)
                putExtra("episode", episode)
                putExtra("title", anime.titleEnglish?.takeIf { it.isNotBlank() } ?: anime.titleRomaji)
                putExtra("cover_url", anime.coverImageUrl)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                anime.id,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        }
    }

    fun cancelForAnime(context: Context, animeId: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, EpisodeAlarmReceiver::class.java).apply {
            action = ACTION_EPISODE_ALARM
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            animeId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }
}
