package com.youssef.sukun.data.download

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * The one place that knows what is on this device. The list is read from a manifest beside
 * the files, so it works in airplane mode; the files themselves are the truth about whether
 * something can be played.
 *
 * Everything lives in app-specific external storage: no storage permission, and the files
 * leave with the app.
 */
object DownloadStore {

    private const val MANIFEST = "downloads.json"

    private val _records = MutableStateFlow<List<DownloadRecord>>(emptyList())
    val records: StateFlow<List<DownloadRecord>> = _records

    private var manifestFile: File? = null
    private var folder: File? = null
    private var loaded = false

    fun init(context: Context) {
        if (loaded) return
        loaded = true
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            ?: context.filesDir
        folder = File(base, "downloads").apply { mkdirs() }
        manifestFile = File(context.filesDir, MANIFEST)
        _records.value = DownloadManifest.fromJson(
            manifestFile?.takeIf { it.exists() }?.readText().orEmpty()
        )
    }

    fun folder(): File = folder ?: File(".").apply { mkdirs() }

    /** Where a finished file lives. */
    fun fileFor(record: DownloadRecord): File = File(folder(), record.fileName)

    /** Where the bytes land while the download runs. */
    fun partialFor(record: DownloadRecord): File = File(folder(), record.fileName + ".part")

    /**
     * The local file for a show and episode, or null. This is what the player asks before it
     * resolves anything over the network.
     */
    fun localFileFor(showTitle: String, episodeNumber: Int): File? {
        val key = DownloadRecord.keyFor(showTitle, episodeNumber)
        val record = _records.value.firstOrNull { it.key == key } ?: return null
        if (record.state != DownloadState.DONE) return null
        val file = fileFor(record)
        val present = file.exists() && file.length() > 0
        // A record that says "downloaded" about a file that is gone is worse than no record:
        // the list offers a file the device does not have, and the player would open a dead
        // path. The file is the truth, so the record goes and the network is asked instead.
        if (!present) remove(key)
        return file.takeIf { present }
    }

    fun recordFor(showTitle: String, episodeNumber: Int): DownloadRecord? =
        _records.value.firstOrNull { it.key == DownloadRecord.keyFor(showTitle, episodeNumber) }

    fun upsert(record: DownloadRecord) {
        val current = _records.value.toMutableList()
        val index = current.indexOfFirst { it.key == record.key }
        if (index >= 0) current[index] = record else current.add(record)
        _records.value = current.sortedByDescending { it.updatedAt }
        save()
    }

    fun remove(key: String) {
        val record = _records.value.firstOrNull { it.key == key }
        if (record != null) {
            runCatching { fileFor(record).delete() }
            runCatching { partialFor(record).delete() }
        }
        _records.value = _records.value.filterNot { it.key == key }
        save()
    }

    /** Bytes still to fetch for a record that has a partial file. */
    fun partialBytes(record: DownloadRecord): Long =
        runCatching { partialFor(record).takeIf { it.exists() }?.length() ?: 0L }.getOrDefault(0L)

    private fun save() {
        runCatching {
            manifestFile?.writeText(DownloadManifest.toJson(_records.value))
        }
    }
}
