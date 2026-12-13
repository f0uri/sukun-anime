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
        if (count <= 0) return fromSource.sortedBy { it.number }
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
