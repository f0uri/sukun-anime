package com.youssef.sukun.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Home-screen widget: today's episodes + countdown to the next followed
 * episode. No config screen; updates are pushed by SyncWorker, the morning
 * summary worker and the app itself (no updatePeriodMillis polling).
 */
class TodayWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateAll(context)
    }

    companion object {
        fun updateAll(context: Context) {
            val appContext = context.applicationContext
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    val views = WidgetUpdater.buildViews(appContext)
                    val manager = AppWidgetManager.getInstance(appContext)
                    val ids = manager.getAppWidgetIds(
                        ComponentName(appContext, TodayWidgetProvider::class.java)
                    )
                    ids.forEach { id -> manager.updateAppWidget(id, views) }
                } catch (e: Exception) {
                }
            }
        }
    }
}
