package com.youssef.sukun.ui.home

import com.youssef.sukun.data.db.AnimeEntity

/**
 * The order search results are shown in.
 *
 * AniList returns every season, part, film and OVA as its own record and orders them by
 * popularity, so a one-episode 1998 pilot sat above the 148-episode series it belongs to.
 * He put it plainly: imagine a giant anime and you give it one episode.
 *
 * The main run leads now. A run of episodes comes before a one-off, more episodes come
 * before fewer, more popular comes before less, and the order the search returned is the
 * last tiebreak so relevance still decides inside a tier.
 *
 * This decides order only. It never decides which entry a show is, and it never merges two
 * entries: grouping does that, from AniList's own relations.
 */
object SearchRank {

    /**
     * Lower sorts first. A TV run leads, then a full web run, then shorts, then the
     * one-offs: an OVA or a special is usually a side story, and a film is its own thing.
     */
    internal fun tier(format: String?): Int = when (format?.uppercase()) {
        "TV" -> 0
        "ONA" -> 1
        "TV_SHORT" -> 2
        "OVA" -> 3
        "SPECIAL" -> 4
        "MOVIE" -> 5
        "MUSIC" -> 6
        else -> 7
    }

    fun rank(items: List<AnimeEntity>): List<AnimeEntity> =
        items
            // A music video is not a show and never belongs in a grid of shows: AniList lists
            // them as their own entries with their own one-episode count.
            .filter { !it.format.orEmpty().equals("MUSIC", ignoreCase = true) }
            .withIndex()
            .sortedWith(
                compareBy(
                    { tier(it.value.format) },
                    { -(it.value.episodes ?: 0) },
                    { -(it.value.popularity ?: 0) },
                    { it.index }
                )
            )
            .map { it.value }
}
