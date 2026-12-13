package com.youssef.sukun.data.model

import com.youssef.sukun.data.db.AnimeEntity

/**
 * Which AniList entry a title from a source is.
 *
 * A source gives a name and, often, a number of episodes it actually carries. AniList gives
 * several entries for that name, and they are not interchangeable: the same search returns the
 * series, its seasons, its films, its OVAs and, for a surprising number of titles, a music
 * video. Picking the first title hit is how a show page ended up describing a six-minute
 * music video with one episode.
 *
 * So the rules are stated here: a music video is never a match, and the entry whose episode
 * count is closest to what the source carries wins, with the main-run order breaking ties.
 */
object Identity {

    private val NOT_A_SHOW = setOf("MUSIC")

    /**
     * The best entry for a title a source carries [expectedEpisodes] of, or null when nothing
     * may match. A null or zero [expectedEpisodes] means the source did not say, so only the
     * main-run order decides.
     */
    fun pick(candidates: List<AnimeEntity>, expectedEpisodes: Int? = null): AnimeEntity? =
        candidates
            .filter { it.format.orEmpty().uppercase() !in NOT_A_SHOW }
            .filter { it.titleRomaji.isNotBlank() || !it.titleEnglish.isNullOrBlank() }
            .sortedWith(
                compareBy(
                    { distance(it, expectedEpisodes) },
                    { tierOf(it.format) },
                    { -(it.episodes ?: 0) },
                    { -(it.popularity ?: 0) }
                )
            )
            .firstOrNull()

    /** How far an entry's episode count is from what the source carries; unknown counts last. */
    private fun distance(entry: AnimeEntity, expected: Int?): Int {
        if (expected == null || expected <= 0) return 0
        val count = entry.episodes ?: return Int.MAX_VALUE
        return kotlin.math.abs(count - expected)
    }

    /** A run of episodes leads, then shorts, then the one-offs: a film is its own thing. */
    private fun tierOf(format: String?): Int = when (format?.uppercase()) {
        "TV" -> 0
        "ONA" -> 1
        "TV_SHORT" -> 2
        "OVA" -> 3
        "SPECIAL" -> 4
        "MOVIE" -> 5
        else -> 7
    }
}
