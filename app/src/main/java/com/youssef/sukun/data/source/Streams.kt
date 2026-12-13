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

/**
 * The merged catalogue of a section. Two sources carrying the same show collapse into one
 * row so nothing is listed twice; the resolver still decides which source serves an
 * episode. A year that disagrees, or is missing on one side, keeps the entries apart:
 * a doubtful match is its own row rather than a wrong merge.
 */
object Catalogue {

    fun merge(entries: List<Pair<StreamSource, SourceShow>>): List<Pair<StreamSource, SourceShow>> {
        // The films catalogue is 17k entries and this runs on the screen's path, so it is
        // one pass with one key per entry. A nested scan here froze the grid for minutes.
        val yearsByTitle = HashMap<String, MutableList<Int>>(entries.size * 2)
        val kept = ArrayList<Pair<StreamSource, SourceShow>>(entries.size)
        for (entry in entries) {
            val show = entry.second
            val seen = yearsByTitle.getOrPut(key(show.title)) { ArrayList(1) }
            if (seen.any { same(it, show.year) }) continue
            seen.add(show.year)
            kept.add(entry)
        }
        return kept
    }

    private fun same(storedYear: Int, year: Int): Boolean =
        !(year > 0 && storedYear > 0 && year != storedYear)

    private fun key(title: String): String = title.lowercase()
        .replace("انمي", " ")
        .replace("أنمي", " ")
        .replace(Regex("""[^a-z0-9\u0600-\u06FF]+"""), "")
}
