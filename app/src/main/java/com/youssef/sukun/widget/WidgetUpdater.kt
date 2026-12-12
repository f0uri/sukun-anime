package com.youssef.sukun.widget

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.youssef.sukun.R
import com.youssef.sukun.data.db.AnimeDatabase
import com.youssef.sukun.ui.MainActivity
import com.youssef.sukun.ui.common.formatTimeHHmm
import com.youssef.sukun.ui.common.timeUntilText
import kotlinx.coroutines.flow.first
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Builds the widget content: today's episodes of followed anime (up to 4,
 * title + time) and the countdown to the next followed episode.
 */
object WidgetUpdater {

    private val ROW_IDS = intArrayOf(
        R.id.widget_row_0,
        R.id.widget_row_1,
        R.id.widget_row_2,
        R.id.widget_row_3
    )
    private val ROW_TITLE_IDS = intArrayOf(
        R.id.widget_row_title_0,
        R.id.widget_row_title_1,
        R.id.widget_row_title_2,
        R.id.widget_row_title_3
    )
    private val ROW_TIME_IDS = intArrayOf(
        R.id.widget_row_time_0,
        R.id.widget_row_time_1,
        R.id.widget_row_time_2,
        R.id.widget_row_time_3
    )

    suspend fun buildViews(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_today)
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openApp)
        try {
            val prefs = context.getSharedPreferences("anime_radar_settings", Context.MODE_PRIVATE)
            val timezone = prefs.getString("timezone", "Asia/Tokyo") ?: "Asia/Tokyo"
            val zone = ZoneId.of(timezone)
            val db = AnimeDatabase.getDatabase(context)
            val followed = db.animeDao().getFollowed().first()
            val now = System.currentTimeMillis()

            val today = ZonedDateTime.now(zone).toLocalDate()
            val startMs = today.atStartOfDay(zone).toInstant().toEpochMilli()
            val endMs = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val todays = followed
                .filter { (it.nextAiringAt ?: Long.MAX_VALUE) in startMs until endMs }
                .sortedBy { it.nextAiringAt }
                .take(4)

            val next = followed
                .mapNotNull { anime -> anime.nextAiringAt?.let { it to anime } }
                .filter { it.first > now }
                .minByOrNull { it.first }

            if (next != null) {
                val title = next.second.titleEnglish?.takeIf { it.isNotBlank() }
                    ?: next.second.titleRomaji
                views.setTextViewText(
                    R.id.widget_countdown,
                    context.getString(R.string.widget_next, title, timeUntilText(context, next.first))
                )
            } else {
                views.setTextViewText(R.id.widget_countdown, context.getString(R.string.widget_no_next))
            }

            if (todays.isEmpty()) {
                views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_empty, View.GONE)
            }
            ROW_IDS.forEachIndexed { index, rowId ->
                val anime = todays.getOrNull(index)
                if (anime == null) {
                    views.setViewVisibility(rowId, View.GONE)
                } else {
                    val title = anime.titleEnglish?.takeIf { it.isNotBlank() } ?: anime.titleRomaji
                    views.setViewVisibility(rowId, View.VISIBLE)
                    views.setTextViewText(ROW_TITLE_IDS[index], title)
                    views.setTextViewText(
                        ROW_TIME_IDS[index],
                        formatTimeHHmm(anime.nextAiringAt ?: now, zone)
                    )
                    val rowIntent = Intent(context, MainActivity::class.java).apply {
                        putExtra("anime_id", anime.id)
                    }
                    val rowPending = PendingIntent.getActivity(
                        context,
                        anime.id,
                        rowIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(rowId, rowPending)
                }
            }
        } catch (e: Exception) {
            // Keep the last good widget content on failure.
        }
        return views
    }
}
