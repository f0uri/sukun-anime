package com.youssef.sukun.data.source

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rule itself, stated where a test can read it: a list wins only when it is at least as
 * complete as the one already held. The storage call is Android-bound, so the comparison is
 * kept as its own function.
 */
class EpisodeListCacheRuleTest {

    @Test
    fun aFullerListWins() {
        assertTrue(EpisodeListCache.wins(held = 9, arriving = 11))
        assertTrue(EpisodeListCache.wins(held = 11, arriving = 11))
    }

    @Test
    fun aShorterListNeverOverwritesAFullerOne() {
        assertTrue(!EpisodeListCache.wins(held = 11, arriving = 9))
        assertTrue(!EpisodeListCache.wins(held = 148, arriving = 1))
    }

    @Test
    fun theFirstListForAShowAlwaysWins() {
        assertTrue(EpisodeListCache.wins(held = 0, arriving = 1))
    }
}
