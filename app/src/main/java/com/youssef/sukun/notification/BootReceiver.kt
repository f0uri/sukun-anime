package com.youssef.sukun.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.youssef.sukun.sync.MorningSummaryWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Exact alarms do not survive a reboot: re-schedule them here, and
 * re-enqueue the daily morning summary.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                AlarmScheduler.scheduleAllFromDb(context.applicationContext)
                MorningSummaryWorker.schedule(context.applicationContext)
            } catch (e: Exception) {
            } finally {
                pendingResult.finish()
            }
        }
    }
}
