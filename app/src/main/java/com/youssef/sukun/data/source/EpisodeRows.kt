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
        // A source that lists as many rows as the count knows, or more, wins outright: its
        // rows are the ones with an address behind them. This is the case the details
        // screen lives in now that the source hands back a show's whole episode list.
        if (fromSource.size >= count && fromSource.isNotEmpty()) {
            return fromSource.sortedBy { it.number }
        }
        // The count knows more than the source listed: keep every row the count knows about
        // and use the source's own address wherever the two agree on the number.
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
