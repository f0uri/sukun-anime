package com.youssef.sukun.data.source

/**
 * The episode rows for a title.
 *
 * A list that depends on a network call succeeding is empty exactly when the network is the
 * problem, which is the mistake this exists to stop: the count AniList already gave us is
 * the list, and the sources only lend it their titles. A row is a promise to try, and it
 * reports its own failure when it is tapped.
 */
object EpisodeRows {

    fun build(count: Int, fromSource: List<SourceEpisode>): List<SourceEpisode> {
        // A source that lists more rows than the count knows about wins: a completed show
        // that AniList reports as one episode is exactly that case.
        if (fromSource.size > count) return fromSource.sortedBy { it.number }
        // One episode is the same doubt: trust the source's own list when it has one, and
        // still show the single row when it has none.
        if (count <= 1 && fromSource.isNotEmpty()) return fromSource.sortedBy { it.number }
        val titled = fromSource.associateBy { it.number }
        return (1..count).map { number ->
            val known = titled[number]
            SourceEpisode(
                number = number,
                title = known?.title?.takeIf { it.isNotBlank() } ?: ("الحلقة $number"),
                key = known?.key.orEmpty()
            )
        }
    }
}
