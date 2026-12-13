package com.youssef.sukun.data.source

import kotlinx.coroutines.withTimeoutOrNull

/** A stream that is ready for the player, with what the source says about it. */
data class ResolvedStream(
    val url: String,
    val hls: Boolean,
    val quality: String,
    val sourceId: String,
    val title: String
)

/**
 * The failover chain for one episode. Sources are tried in their declared order and the
 * first that answers wins; a source with no such title, no such episode or no live mirror
 * is skipped, so the switch is invisible to the person watching.
 */
object Streams {

    private const val PER_SOURCE_MS = 15000L

    suspend fun forTitle(title: String, episode: Int): ResolvedStream? {
        for (source in Sources.animeSources) {
            if (source.browserOnly) continue
            val resolved = withTimeoutOrNull(PER_SOURCE_MS) {
                runCatching { attempt(source, title, episode) }.getOrNull()
            }
            if (resolved != null) return resolved
        }
        return null
    }

    private suspend fun attempt(
        source: StreamSource,
        title: String,
        episode: Int
    ): ResolvedStream? {
        val show = source.catalogue()
            .asSequence()
            .filter { similar(it.title, title) }
            .minByOrNull { it.title.length }
            ?: return null
        val wanted = source.episodes(show).firstOrNull { it.number == episode } ?: return null
        val stream = source.stream(show, wanted) ?: return null
        return ResolvedStream(stream.url, stream.hls, stream.quality, source.id, show.title)
    }

    /** Titles differ by punctuation and by the site's decorations, not by words. */
    private fun similar(candidate: String, wanted: String): Boolean {
        val a = normalise(candidate)
        val b = normalise(wanted)
        if (a.isEmpty() || b.isEmpty()) return false
        return a == b || a.startsWith(b) || b.startsWith(a) || a.contains(b) || b.contains(a)
    }

    private fun normalise(value: String): String =
        value.lowercase()
            .replace("انمي", " ")
            .replace("أنمي", " ")
            .replace(Regex("""الحلقة\s*\d+"""), "")
            .replace(Regex("""[^a-z0-9\u0600-\u06FF]+"""), " ")
            .trim()
}
