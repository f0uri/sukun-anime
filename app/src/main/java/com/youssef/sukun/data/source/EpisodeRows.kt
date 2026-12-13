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

    /**
     * The rows that have a source behind them, and nothing else.
     *
     * It used to fill every number up to the AniList count, with a row that had no address
     * and could only fail when tapped. That made a complete-looking list that was entirely
     * fake, and every tap on it ended in the same error. A row we cannot back is not drawn:
     * a short honest list beats a full dishonest one.
     */
    fun build(count: Int, fromSource: List<SourceEpisode>): List<SourceEpisode> =
        fromSource
            .filter { it.key.isNotBlank() }
            .distinctBy { it.number }
            .sortedBy { it.number }

    /** How many episodes the entry has that no source gave us, for the one line that says so. */
    fun shortfall(count: Int, rows: List<SourceEpisode>): Int =
        if (count <= 0) 0 else (count - rows.size).coerceAtLeast(0)
}
