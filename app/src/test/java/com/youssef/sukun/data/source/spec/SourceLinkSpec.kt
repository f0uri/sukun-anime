package com.youssef.sukun.data.source.spec

import com.youssef.sukun.data.source.Streams

/**
 * The persistent show-to-source link, as an executable specification.
 *
 * PRODUCTION DOES NOT IMPLEMENT THIS YET on `feat/base-title`: there is no table, no
 * confidence column and no `verified_at`. This object exists so the rule can be tested
 * before it is built, and so the implementation has cases to satisfy rather than a
 * paragraph to interpret. It is test-only; it ships in nothing, and it touches no
 * production file. When the real type lands, point [SourceLinkSpecTest] at it and delete
 * this file.
 *
 * The shape, as the architecture study gave it:
 *
 *     source_link(anilist_id, source_id, source_show_id, source_title, matched_query,
 *                 confidence, verified_at, next_check_at, episode_count)
 *
 * The two rules this file exists for:
 *
 *   1. A confirmed row is never displaced by a heuristic one. The same rule
 *      EpisodeListCache.wins already applies to lists, and the reason is the same: one bad
 *      match must not become the truth for a show until something longer comes along.
 *   2. A row whose stored title is none of the show's names cannot lead a search. That is
 *      the rule Streams.namesFor already applies to a row's title tonight, and it is what
 *      keeps every show from becoming Frieren.
 */
object SourceLinkSpec {

    enum class Confidence { CONFIRMED, HEURISTIC }

    data class Link(
        val anilistId: Int,
        val sourceId: String,
        val sourceShowId: String,
        val sourceTitle: String,
        val matchedQuery: String,
        val confidence: Confidence,
        val verifiedAt: Long,
        val nextCheckAt: Long,
        val episodeCount: Int
    )

    /** Whether [arriving] may take the place of [held] for the same show and source. */
    fun mayReplace(held: Link?, arriving: Link): Boolean {
        if (held == null) return true
        if (held.confidence == Confidence.CONFIRMED && arriving.confidence == Confidence.HEURISTIC) {
            return false
        }
        return true
    }

    /**
     * Whether a stored row may lead the search for this show.
     *
     * A row is a name a source agreed to once. It leads only while that name is still one of
     * the show's names, compared the way Streams.pick compares a candidate: same base name,
     * same season. The moment the show's names change (a corrected entry, a different AniList
     * match) the stored row is evidence to re-check, not an instruction to obey.
     *
     * The season is part of it on purpose. `Streams.agreesWith` compares names only, so
     * "Sousou no Frieren 2nd Season" agrees with "Sousou no Frieren"; a stored row that led on
     * that agreement would serve the sequel's rows for the first season, which is the same
     * class of bug as the one this index exists to end.
     */
    fun mayLead(link: Link, names: List<String>): Boolean {
        val stored = Streams.identity(link.sourceTitle)
        if (stored.base.isEmpty()) return false
        return names.any { name ->
            val wanted = Streams.identity(name)
            wanted.base.isNotEmpty() &&
                wanted.season == stored.season &&
                (wanted.base.contains(stored.base) || stored.base.contains(wanted.base))
        }
    }
}
