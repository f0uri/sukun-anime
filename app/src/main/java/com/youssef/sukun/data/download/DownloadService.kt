package com.youssef.sukun.data.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.FileOutputStream

/**
 * The transfer itself, in a foreground service so it keeps running when he leaves the app.
 *
 * The notification shows the title and a real percentage, and it is only dismissible when
 * nothing is running: while a file is moving it is ongoing, and when the queue empties the
 * notification is removed rather than left behind.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var worker: Job? = null

    @Volatile private var currentKey: String? = null
    @Volatile private var cancelled = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        DownloadStore.init(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val key = intent?.getStringExtra(EXTRA_KEY)
        if (intent?.action == ACTION_CANCEL) {
            if (key != null && key == currentKey) cancelled = true
            if (key != null) {
                DownloadStore.remove(key)
                if (key == currentKey) worker?.cancel()
            }
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, buildNotification("جارٍ التنزيل", 0, 0L, 0L, true))
        if (worker?.isActive != true) {
            worker = scope.launch { runQueue() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        worker?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun runQueue() {
        while (true) {
            val next = DownloadStore.records.value.firstOrNull { it.state == DownloadState.QUEUED }
                ?: break
            currentKey = next.key
            cancelled = false
            transfer(next)
            currentKey = null
        }
        // Nothing is running, so the notification goes rather than sitting there.
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun transfer(record: DownloadRecord) {
        val partial = DownloadStore.partialFor(record)
        val already = if (record.rangeSupported) partial.takeIf { it.exists() }?.length() ?: 0L else 0L
        if (already == 0L) partial.delete()
        update(record.copy(state = DownloadState.DOWNLOADING, bytesDone = already, error = ""))

        val request = Request.Builder()
            .url(record.url)
            .apply { if (already > 0) header("Range", "bytes=$already-") }
            .build()

        runCatching {
            Downloader.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    fail(record, "تعذر التنزيل (HTTP ${response.code})")
                    return@use
                }
                val body = response.body ?: run {
                    fail(record, "تعذر التنزيل")
                    return@use
                }
                val resuming = response.code == 206
                val ranges = resuming ||
                    response.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                val start = if (resuming) already else 0L
                if (!resuming) partial.delete()
                val total = if (body.contentLength() > 0) start + body.contentLength() else 0L

                val free = DownloadStore.folder().usableSpace
                if (total > 0 && free > 0 && free < total) {
                    fail(record, "لا توجد مساحة كافية")
                    return@use
                }

                var written = start
                FileOutputStream(partial, resuming).use { out ->
                    val buffer = ByteArray(64 * 1024)
                    body.byteStream().use { input ->
                        var lastReport = 0L
                        while (true) {
                            if (cancelled || !scope.isActive) throw CancellationException()
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            written += read
                            val now = System.currentTimeMillis()
                            if (now - lastReport > 800L) {
                                lastReport = now
                                report(record, written, total, ranges)
                            }
                        }
                    }
                }
                val target = DownloadStore.fileFor(record)
                target.delete()
                if (!partial.renameTo(target)) {
                    fail(record, "تعذر حفظ الملف")
                    return@use
                }
                val size = target.length()
                DownloadStore.upsert(
                    record.copy(
                        state = DownloadState.DONE,
                        bytesDone = size,
                        bytesTotal = size,
                        rangeSupported = ranges,
                        error = "",
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }.onFailure { error ->
            when (error) {
                is CancellationException -> partial.delete()
                else -> fail(record, error.javaClass.simpleName)
            }
        }
    }

    private fun report(record: DownloadRecord, written: Long, total: Long, ranges: Boolean) {
        DownloadStore.upsert(
            record.copy(
                state = DownloadState.DOWNLOADING,
                bytesDone = written,
                bytesTotal = total,
                rangeSupported = ranges,
                updatedAt = System.currentTimeMillis()
            )
        )
        val percent = if (total > 0) ((written * 100) / total).toInt() else 0
        notify(buildNotification(record.episodeTitle.ifEmpty { record.showTitle }, percent, written, total, true))
    }

    private fun fail(record: DownloadRecord, message: String) {
        DownloadStore.partialFor(record).delete()
        DownloadStore.upsert(
            record.copy(
                state = DownloadState.FAILED,
                error = message,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun update(record: DownloadRecord) {
        DownloadStore.upsert(record.copy(updatedAt = System.currentTimeMillis()))
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL,
            "التنزيلات",
            NotificationManager.IMPORTANCE_LOW
        ).apply { setShowBadge(false) }
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    private fun buildNotification(
        title: String,
        percent: Int,
        done: Long,
        total: Long,
        ongoing: Boolean
    ): Notification {
        val cancel = PendingIntent.getService(
            this,
            1,
            Intent(this, DownloadService::class.java)
                .setAction(ACTION_CANCEL)
                .putExtra(EXTRA_KEY, currentKey),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = if (total > 0) {
            percent.toString() + "% · " + megabytes(done) + " / " + megabytes(total)
        } else {
            megabytes(done)
        }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setProgress(100, percent, total <= 0)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .addAction(0, "إلغاء", cancel)
            .build()
    }

    private fun notify(notification: Notification) {
        runCatching {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
        }
    }

    private fun megabytes(bytes: Long): String =
        if (bytes >= 1024L * 1024L) {
            ((bytes / (1024L * 1024L)).toString() + " MB")
        } else {
            (bytes / 1024L).toString() + " KB"
        }

    companion object {
        const val EXTRA_KEY = "key"
        const val ACTION_CANCEL = "com.youssef.sukun.CANCEL_DOWNLOAD"
        private const val CHANNEL = "downloads"
        private const val NOTIFICATION_ID = 4201
    }
}
