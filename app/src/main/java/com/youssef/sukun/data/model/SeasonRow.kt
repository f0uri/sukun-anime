package com.youssef.sukun.data.model

/**
 * The seasons and parts of one show, as the chips row on its page.
 *
 * The row is AniList's own relation graph and nothing else: two entries are the same show
 * when one is the other's prequel, sequel or parent and both are a run of episodes. A film,
 * an OVA, a special or a short never joins the row even when AniList calls it a sequel: it
 * is its own card with its own format label, which is his rule and also the truth.
 *
 * Titles are never compared. "Black Clover" and "Black Clover: Sword of the Wizard King"
 * are a season and a film, and no title comparison can tell those apart from a second season.
 */
object SeasonRow {

    /** A run of episodes rather than a single thing. */
    private val RUN_FORMATS = setOf("TV", "TV_SHORT", "ONA")

    /** Relations that mean "another part of the same run". */
    private val CHAIN = setOf("PREQUEL", "SEQUEL", "PARENT")

    /** One chip: which entry it opens, what it says, and whether it is the one on screen. */
    data class Chip(val id: Int, val label: String, val selected: Boolean)

    /** One entry as the row needs it. */
    data class Entry(
        val id: Int,
        val title: String,
        val format: String?,
        val seasonYear: Int?,
        val relationType: String?
    )

    /**
     * The chips for [current], in the order a run is watched: earliest year first, and the
     * entry's own id as the tiebreak because AniList's ids rise as entries are created.
     *
     * A row of one is not a row: when nothing relates to the entry, the answer is a single
     * chip and the screen keeps it hidden.
     */
    fun of(current: Entry, related: List<Entry>): List<Chip> {
        val members = LinkedHashMap<Int, Entry>()
        members[current.id] = current
        for (entry in related) {
            if (entry.id == current.id) continue
            if (entry.format.orEmpty().uppercase() !in RUN_FORMATS) continue
            if (entry.relationType.orEmpty().uppercase() !in CHAIN) continue
            members[entry.id] = entry
        }
        val ordered = members.values.sortedWith(
            compareBy({ it.seasonYear ?: Int.MAX_VALUE }, { it.id })
        )
        // The earliest entry names the show, so "Show 2nd Season" against it leaves
        // "2nd Season" and the first season itself falls back to its year.
        val base = ordered.first().title
        return ordered.mapIndexed { index, entry ->
            Chip(
                id = entry.id,
                label = labelOf(entry, base, index + 1),
                selected = entry.id == current.id
            )
        }
    }

    /**
     * What a chip says. The entry's own name without the show's name in front of it reads
     * best ("2nd Season"), and when that leaves nothing the year, and when there is no year
     * the position in the row.
     */
    private fun labelOf(entry: Entry, showTitle: String, position: Int): String {
        val own = entry.title.trim()
        val base = showTitle.trim()
        // "Show 2nd Season" against "Show" leaves "2nd Season"; "Show" against "Show" leaves
        // nothing, which is the case the year is for.
        val remainder = if (base.isNotEmpty() && own.startsWith(base, ignoreCase = true)) {
            own.substring(base.length).trim(' ', ':', '-', '–')
        } else own
        return remainder.ifBlank {
            entry.seasonYear?.toString() ?: ("الموسم " + position)
        }
    }
}
