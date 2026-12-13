package com.youssef.sukun.data.model

/**
 * Whether a list a source returned can be the list this entry has.
 *
 * The fault this exists for: the one-episode "HUNTER×HUNTER Pilot-ban" OVA showed eleven
 * episodes, because a source matched the pilot's name to the big series and handed over its
 * run. Nothing was wrong with the read; the list was simply not this entry's list.
 *
 * So a list is accepted only when its length is compatible with the count AniList holds for
 * the entry, and the tolerance is stated rather than guessed:
 *
 * - A source may lag the count while a show is airing: up to 2 episodes, or a tenth of the
 *   run when that is larger, is fine.
 * - A source may list a little more than the count, because a page can carry a special or a
 *   split cour alongside the run: up to 2, or half the run when that is larger.
 * - One episode can never become eleven, and eleven can never become one. Those are outside
 *   both bounds at every size, which is the point of having bounds instead of a hunch.
 */
object ListFit {

    /** The shortest list that can still be this entry's, given what AniList holds. */
    fun shortest(known: Int): Int = known - maxOf(2, known / 10)

    /** The longest list that can still be this entry's. */
    fun longest(known: Int): Int = known + maxOf(2, known / 2)

    /**
     * True when [listed] rows can be the run of an entry AniList says has [known] episodes.
     * An unknown count accepts anything: there is nothing to contradict.
     */
    fun accepts(known: Int?, listed: Int): Boolean {
        if (listed <= 0) return false
        if (known == null || known <= 0) return true
        if (listed == known) return true
        return listed in shortest(known)..longest(known)
    }
}
