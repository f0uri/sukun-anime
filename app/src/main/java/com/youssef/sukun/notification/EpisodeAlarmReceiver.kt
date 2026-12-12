package com.youssef.sukun.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.youssef.sukun.R
import com.youssef.sukun.data.db.AnimeDatabase
import com.youssef.sukun.data.db.NotificationEntity
import com.youssef.sukun.data.db.NotificationType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Fired by the exact alarms scheduled by [AlarmScheduler] when a followed
 * anime's episode airs (or the chosen minutes before). Records the event
 * in Room and posts the system notification — works while the app is closed.
 */
class EpisodeAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val animeId = intent.getIntExtra("anime_id", 0)
        val episode = intent.getIntExtra("episode", 0)
        val title = intent.getStringExtra("title") ?: return
        if (animeId == 0 || episode == 0) return

        val prefs = context.getSharedPreferences("anime_radar_settings", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("notifications_enabled", true)) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val appContext = context.applicationContext
                val db = AnimeDatabase.getDatabase(appContext)
                db.notificationDao().insert(
                    NotificationEntity(
                        animeId = animeId,
                        episodeNumber = episode,
                        title = title,
                        message = appContext.getString(R.string.episode_aired_msg, episode, title),
                        type = NotificationType.EPISODE_RELEASED
                    )
                )
                NotificationManager(appContext).showEpisodeAired(animeId, episode, title)
            } catch (e: Exception) {
                // Best-effort: the periodic SyncWorker re-checks missed episodes.
            } finally {
                pendingResult.finish()
            }
        }
    }
}
