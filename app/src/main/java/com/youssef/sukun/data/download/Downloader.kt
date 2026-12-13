package com.youssef.sukun.data.download

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Starting a download and copying a finished one out of the app.
 *
 * Nothing here starts on its own: a download begins only when the person taps it, and the
 * transfer itself runs in [DownloadService] so it survives leaving the app.
 */
object Downloader {

    /**
     * A big file needs a patient client: no whole-call ceiling, but a read that stalls for
     * thirty seconds is still a dead connection.
     */
    val client: OkHttpClient = OkHttpClient.Builder().dns(com.youssef.sukun.data.net.DohDns)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun enqueue(context: Context, record: DownloadRecord) {
        DownloadStore.init(context)
        DownloadStore.upsert(record.copy(state = DownloadState.QUEUED, error = "", updatedAt = System.currentTimeMillis()))
        val intent = Intent(context, DownloadService::class.java)
            .putExtra(DownloadService.EXTRA_KEY, record.key)
        ContextCompat.startForegroundService(context, intent)
    }

    fun cancel(context: Context, key: String) {
        val intent = Intent(context, DownloadService::class.java)
            .setAction(DownloadService.ACTION_CANCEL)
            .putExtra(DownloadService.EXTRA_KEY, key)
        runCatching { ContextCompat.startForegroundService(context, intent) }
        // The row goes at once, so the list never shows a download that is already gone.
        DownloadStore.remove(key)
    }

    /** Public Downloads needs no permission only from API 29. Below that, the action is hidden. */
    fun canExport(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    /**
     * Copies a finished file into the public Downloads folder through MediaStore, so it
     * needs no storage permission. The in-app copy stays, because that is what plays.
     */
    fun exportToPublicDownloads(context: Context, record: DownloadRecord): Boolean {
        if (!canExport()) return false
        val source = DownloadStore.fileFor(record)
        if (!source.exists()) return false
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, record.fileName)
                put(MediaStore.Downloads.MIME_TYPE, "video/mp4")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Sukun")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                source.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
            } ?: return false
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        }.getOrDefault(false)
    }

    fun fileSize(record: DownloadRecord): Long =
        runCatching { DownloadStore.fileFor(record).length() }.getOrDefault(0L)

    fun exists(record: DownloadRecord): Boolean =
        runCatching { File(DownloadStore.fileFor(record).path).exists() }.getOrDefault(false)
}
