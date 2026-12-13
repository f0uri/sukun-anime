package com.youssef.sukun.data.download

import org.json.JSONArray
import org.json.JSONObject

/**
 * The list of downloads as it is stored on disk, with no Android in it so it can be tested.
 *
 * A row that cannot be read is dropped rather than allowed to take the whole list with it:
 * losing one record is a re-download, losing the list is losing every file he has.
 */
object DownloadManifest {

    fun toJson(records: List<DownloadRecord>): String {
        val array = JSONArray()
        records.forEach { record ->
            array.put(
                JSONObject().apply {
                    put("key", record.key)
                    put("show", record.showTitle)
                    put("number", record.episodeNumber)
                    put("episode", record.episodeTitle)
                    put("poster", record.poster)
                    put("url", record.url)
                    put("file", record.fileName)
                    put("total", record.bytesTotal)
                    put("done", record.bytesDone)
                    put("state", record.state.name)
                    put("error", record.error)
                    put("range", record.rangeSupported)
                    put("at", record.updatedAt)
                }
            )
        }
        return array.toString()
    }

    fun fromJson(text: String): List<DownloadRecord> {
        val array = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val key = item.optString("key")
            val file = item.optString("file")
            if (key.isEmpty() || file.isEmpty()) return@mapNotNull null
            val state = runCatching { DownloadState.valueOf(item.optString("state")) }
                .getOrDefault(DownloadState.FAILED)
            DownloadRecord(
                key = key,
                showTitle = item.optString("show"),
                episodeNumber = item.optInt("number", 0),
                episodeTitle = item.optString("episode"),
                poster = item.optString("poster"),
                url = item.optString("url"),
                fileName = file,
                bytesTotal = item.optLong("total", 0L),
                bytesDone = item.optLong("done", 0L),
                state = state,
                error = item.optString("error"),
                rangeSupported = item.optBoolean("range", false),
                updatedAt = item.optLong("at", 0L)
            )
        }
    }
}
