package com.youssef.sukun.data.download

import com.youssef.sukun.data.source.Catalogue

/** Where a download is in its life. Nothing else decides what the UI shows. */
enum class DownloadState { QUEUED, DOWNLOADING, PAUSED, FAILED, DONE }

/**
 * One downloaded episode or film.
 *
 * [key] is the show's identity plus the episode number, the same identity the catalogue uses
 * to decide one card per show, so the player can find a local file without knowing which
 * source served it.
 */
data class DownloadRecord(
    val key: String,
    val showTitle: String,
    val episodeNumber: Int,
    val episodeTitle: String,
    val poster: String,
    val url: String,
    val fileName: String,
    val bytesTotal: Long,
    val bytesDone: Long,
    val state: DownloadState,
    val error: String,
    /** Whether the server answered a Range request, so a paused download can continue. */
    val rangeSupported: Boolean,
    val updatedAt: Long
) {
    val fraction: Float
        get() = if (bytesTotal > 0) (bytesDone.toFloat() / bytesTotal).coerceIn(0f, 1f) else 0f

    val running: Boolean
        get() = state == DownloadState.QUEUED || state == DownloadState.DOWNLOADING

    companion object {
        fun keyFor(showTitle: String, episodeNumber: Int): String =
            Catalogue.identity(showTitle) + "|" + episodeNumber

        /** A file name that is unique per show and episode and safe on any filesystem. */
        fun fileNameFor(showTitle: String, episodeNumber: Int): String {
            val slug = Catalogue.identity(showTitle)
                .replace(Regex("""[^a-z0-9\u0600-\u06FF]+"""), "-")
                .trim('-')
                .take(60)
                .ifEmpty { "episode" }
            return slug + "-" + episodeNumber + ".mp4"
        }
    }
}
