package com.youssef.sukun.notification
import com.youssef.sukun.data.db.NotificationType

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.youssef.sukun.ui.MainActivity
import com.youssef.sukun.R
import com.youssef.sukun.data.db.NotificationEntity

class NotificationManager(private val context: Context) {

    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager

    init {
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        // Episode released channel
        val episodeChannel = NotificationChannel(
            CHANNEL_EPISODE_RELEASED,
            context.getString(R.string.channel_episodes),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_episodes_desc)
            enableVibration(true)
            setShowBadge(true)
        }
        
        // Episode expected channel
        val expectedChannel = NotificationChannel(
            CHANNEL_EPISODE_EXPECTED,
            context.getString(R.string.channel_expected),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_expected_desc)
            enableVibration(false)
            setShowBadge(true)
        }
        
        // Update channel
        val updateChannel = NotificationChannel(
            CHANNEL_APP_UPDATE,
            context.getString(R.string.channel_update),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_update_desc)
            setShowBadge(true)
        }

        // Daily morning summary channel
        val summaryChannel = NotificationChannel(
            CHANNEL_DAILY_SUMMARY,
            context.getString(R.string.channel_summary),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_summary_desc)
            setShowBadge(true)
        }
        
        notificationManager.createNotificationChannels(listOf(episodeChannel, expectedChannel, updateChannel, summaryChannel))
    }

    fun showEpisodeNotification(notification: NotificationEntity) {
        val channelId = when (notification.type) {
            NotificationType.EPISODE_RELEASED -> CHANNEL_EPISODE_RELEASED
            NotificationType.EPISODE_EXPECTED -> CHANNEL_EPISODE_EXPECTED
            NotificationType.EPISODE_CONFIRMED -> CHANNEL_EPISODE_RELEASED
        }
        
        val title = when (notification.type) {
            NotificationType.EPISODE_RELEASED -> context.getString(R.string.notif_title_released)
            NotificationType.EPISODE_EXPECTED -> context.getString(R.string.notif_title_expected)
            NotificationType.EPISODE_CONFIRMED -> context.getString(R.string.notif_title_confirmed)
        }
        
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("anime_id", notification.animeId)
            putExtra("notification_id", notification.id)
        }
        
        val pendingIntent = PendingIntent.getActivity(
            context,
            notification.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(notification.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notification.message))
            .setPriority(when (notification.type) {
                NotificationType.EPISODE_RELEASED -> NotificationCompat.PRIORITY_HIGH
                else -> NotificationCompat.PRIORITY_DEFAULT
            })
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setShowWhen(true)
            .setWhen(notification.timestamp)
        
        // Use unique notification ID based on animeId and episode to prevent duplicates
        val notificationId = (notification.animeId * 1000 + notification.episodeNumber)
        
        notificationManager.notify(notificationId, builder.build())
    }

    fun showUpdateNotification(version: String, notes: String?) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("open_settings", true)
        }
        
        val pendingIntent = PendingIntent.getActivity(
            context,
            9999,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val builder = NotificationCompat.Builder(context, CHANNEL_APP_UPDATE)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(context.getString(R.string.update_notif_text, version))
            .setContentText(notes ?: context.getString(R.string.install_tap_hint))
            .setStyle(NotificationCompat.BigTextStyle().bigText(notes ?: context.getString(R.string.update_notif_bigtext)))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
        
        notificationManager.notify(NOTIFICATION_UPDATE_ID, builder.build())
    }

    fun cancelNotification(animeId: Int, episodeNumber: Int) {
        val notificationId = (animeId * 1000 + episodeNumber)
        notificationManager.cancel(notificationId)
    }

    /** Posted by the exact-alarm receiver when a followed episode airs. */
    fun showEpisodeAired(animeId: Int, episode: Int, title: String) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("anime_id", animeId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            animeId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val message = context.getString(R.string.episode_aired_msg, episode, title)
        val builder = NotificationCompat.Builder(context, CHANNEL_EPISODE_RELEASED)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(context.getString(R.string.notif_new_episodes_sub, episode))
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis())
        notificationManager.notify(animeId * 1000 + episode, builder.build())
    }

    /** One daily notification at 08:00 listing today's episodes. */
    fun showMorningSummary(lines: List<String>) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_SUMMARY_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val body = lines.joinToString("\n")
        val builder = NotificationCompat.Builder(context, CHANNEL_DAILY_SUMMARY)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(context.getString(R.string.morning_summary_title, lines.size))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis())
        notificationManager.notify(NOTIFICATION_SUMMARY_ID, builder.build())
    }

    fun cancelAllNotifications() {
        notificationManager.cancelAll()
    }

    companion object {
        private const val CHANNEL_EPISODE_RELEASED = "episode_released"
        private const val CHANNEL_EPISODE_EXPECTED = "episode_expected"
        private const val CHANNEL_APP_UPDATE = "app_update"
        private const val CHANNEL_DAILY_SUMMARY = "daily_summary"
        private const val NOTIFICATION_UPDATE_ID = 9999
        private const val NOTIFICATION_SUMMARY_ID = 9001
    }
}
