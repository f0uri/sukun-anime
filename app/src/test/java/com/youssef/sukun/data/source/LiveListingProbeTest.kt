package com.youssef.sukun.data.source

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The cold listing, through the app's own walk, for the five shows he reported on.
 *
 * This is the only probe that measures `Streams.episodeList` itself rather than a replica of
 * it, so it is the one that compares directly against the 45-second worst case: each show is
 * listed once with nothing warm, and the time printed is what a first open would have cost.
 *
 * It is skipped unless LIVE_PROBE=1, because it needs the network and because two of the five
 * sources only answer on a device:
 *
 *   * witanime and blkom read their pages in the WebView. Without `Sources.context` their
 *     `showFor` returns null at once, so this probe reports them as absent, not as slow. Their
 *     real cost is on-device and can only be measured there.
 *   * snoanime, anime4up and shahiid answer over plain HTTP and are measured here for real.
 *
 *     LIVE_PROBE=1 ./gradlew testReleaseUnitTest --tests '*LiveListingProbeTest*'
 *
 * A wrong identity fails the test rather than printing a number: a show that lists another
 * show's episodes is the bug class this whole night is about, and it must never be a pass.
 */
class LiveListingProbeTest {

    private data class Show(val label: String, val names: List<String>, val minRows: Int)

    private val shows = listOf(
        Show("Sousou no Frieren", listOf("Sousou no Frieren", "Frieren: Beyond Journey's End"), 20),
        Show(
            "Tensei Goblin dakedo Shitsumon Aru?",
            listOf("Tensei Goblin dakedo Shitsumon Aru?", "So I'm a Goblin, What's the Question?"),
            8
        ),
        Show(
            "Yowaki MAX Reijou",
            listOf(
                "Yowaki MAX Reijou Nano ni, Ratsuwan Konyakusha-sama no Kake ni Notte Shimatta",
                "Yowaki MAX Reijo Nano ni, Ratsuwan Konyakusha-sama no Kake ni Notte Shimatta"
            ),
            8
        ),
        Show("One Piece", listOf("One Piece"), 1000),
        Show("Violet Evergarden", listOf("Violet Evergarden"), 12)
    )

    @Test
    fun theColdListOfTheFiveShows() = runBlocking {
        assumeTrue("set LIVE_PROBE=1 to run the live listing probe", System.getenv("LIVE_PROBE") == "1")

        println("show | source | rows | cold ms | resolved title")
        for (show in shows) {
            val started = System.currentTimeMillis()
            val listing = Streams.episodeList(show.names, null, Sources.animeSources)
            val took = System.currentTimeMillis() - started
            val rows = listing?.episodes?.size ?: 0
            val title = listing?.showTitle.orEmpty()
            println("%s | %s | %d | %d | %s".format(show.label, listing?.sourceId ?: "-", rows, took, title))

            assertTrue(
                show.label + ": nothing answered for the whole chain",
                listing != null && rows > 0
            )
            assertTrue(
                show.label + ": " + listing?.sourceId + " resolved to \"" + title + "\"",
                agreesWithTheShow(title, show.names)
            )
            assertTrue(
                show.label + ": " + rows + " rows, which cannot be this show",
                rows >= show.minRows
            )
        }
    }

    /** The resolved title must be one of the show's names, in the same season. */
    private fun agreesWithTheShow(resolved: String, names: List<String>): Boolean {
        val here = Streams.identity(resolved)
        if (here.base.isEmpty()) return false
        return names.any { name ->
            val wanted = Streams.identity(name)
            wanted.base.isNotEmpty() && wanted.season == here.season &&
                (wanted.base.contains(here.base) || here.base.contains(wanted.base))
        }
    }
}
