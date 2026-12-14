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

    private fun entry(title: String, rows: Int, searchedWith: List<String> = listOf(title)) =
        EpisodeListCache.Entry(
        showKey = "15417",
        sourceId = "witanime",
        showId = "sousou-no-frieren",
        showTitle = title,
        titles = searchedWith,
        rows = (1..rows).map { SourceEpisode(it, "الحلقة " + it, "https://witanime.site/watch/x/" + it) },
        at = 0L
    )

    @Test
    fun aListThatBelongsToAnotherShowNeverWinsHoweverLongItIs() {
        // Frieren's 28 rows were stored under other shows and no correct two-row list could
        // ever displace them, because only the length was compared.
        // The misfiling as it actually was stored: the entry was searched with this show's
        // names and the row kept Frieren's title, so its own title agrees with none of them.
        val wrong = entry("Sousou no Frieren", 28, searchedWith = listOf("Outlaw Star"))
        val right = entry("Outlaw Star", 2)

        assertTrue("the misfiled list was kept", EpisodeListCache.wins(wrong, right))
    }

    @Test
    fun aListThatCannotBeProvenToBeAnotherShowDoesNotDisplaceTheHeldOne() {
        // Both titles are this entry's own (an Arabic source title beside the AniList name),
        // so neither can be shown to be another show: the shorter one waits.
        val held = entry("هجوم العمالقة", 25, searchedWith = listOf("Attack on Titan"))
        val arriving = entry("Attack on Titan", 5, searchedWith = listOf("Attack on Titan"))

        assertTrue("a shorter list displaced the held one", !EpisodeListCache.wins(held, arriving))
    }

    @Test
    fun theSameShowStillKeepsTheFullerList() {
        val short = entry("Outlaw Star", 9)
        val long = entry("Outlaw Star", 11)

        assertTrue("the fuller list did not replace the shorter one", EpisodeListCache.wins(short, long))
        assertTrue("a shorter list replaced a fuller one", !EpisodeListCache.wins(long, short))
    }
}
