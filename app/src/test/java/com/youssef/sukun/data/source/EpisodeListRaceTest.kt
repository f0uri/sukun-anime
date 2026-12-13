package com.youssef.sukun.data.source

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The cold list, as a race rather than a queue.
 *
 * The old walk asked one source at a time and allowed each of them 45 seconds, with the
 * browser source first, so the first open of a show sat on a spinner for witanime's whole
 * budget before snoanime was even started. The walk now asks every source at once and takes
 * the first answer that has rows.
 *
 * What a test may not do here: assume which source wins. The order is the finish order, so
 * every assertion below is about the shape of the race (the fastest answer wins, the losers
 * are cancelled, a slow source cannot hold up a fast one, nothing answered is nothing) and
 * never about which source is "first in the chain".
 */
class EpisodeListRaceTest {

    private fun show(title: String) =
        SourceShow(id = title, title = title, cover = "", episodes = 0, year = 0)

    /**
     * A source whose episode read takes [ms] and whose cancellation is observable.
     *
     * [cancelled] is set when the read is interrupted, which is how "the losers are
     * cancelled" becomes something a test can see instead of something the code claims.
     */
    private class FakeSource(
        sourceId: String,
        private val ms: Long,
        private val rows: Int,
        private val catalogue: List<SourceShow>,
        private val decline: String? = null
    ) : StreamSource {
        @Volatile
        var cancelled: Boolean = false
            private set

        @Volatile
        var asked: Boolean = false
            private set

        override val id: String = sourceId
        override val label: String = sourceId
        override val browserOnly: Boolean = false
        override val homeUrl: String = ""
        override fun searchUrl(query: String): String = ""
        override val lastDecline: String? get() = decline

        override suspend fun catalogue(): List<SourceShow> {
            asked = true
            return catalogue
        }

        override suspend fun episodes(show: SourceShow): List<SourceEpisode> {
            try {
                delay(ms)
            } catch (stop: CancellationException) {
                cancelled = true
                throw stop
            }
            return (1..rows).map { SourceEpisode(it, "الحلقة $it", "k$it") }
        }

        override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? = null
    }

    private suspend fun waitForCancellation(source: FakeSource): Boolean =
        withTimeoutOrNull(2_000L) {
            while (!source.cancelled) delay(10)
            true
        } ?: false

    @Test
    fun theFastestAnswerWins() = runBlocking {
        val quick = FakeSource("quick", ms = 50, rows = 3, catalogue = listOf(show("Hoppers")))
        val slow = FakeSource("slow", ms = 3_000, rows = 9, catalogue = listOf(show("Hoppers")))

        val listing = Streams.episodeList(listOf("Hoppers"), null, listOf(quick, slow))

        assertEquals("quick", listing?.sourceId)
        assertEquals(3, listing?.episodes?.size)
    }

    @Test
    fun aSlowSourceDoesNotHoldUpAFastOne() = runBlocking {
        val quick = FakeSource("quick", ms = 50, rows = 3, catalogue = listOf(show("Hoppers")))
        val slow = FakeSource("slow", ms = 3_000, rows = 9, catalogue = listOf(show("Hoppers")))

        val started = System.currentTimeMillis()
        Streams.episodeList(listOf("Hoppers"), null, listOf(slow, quick))
        val took = System.currentTimeMillis() - started

        assertTrue("the cold list waited for the slow source: " + took + " ms", took < 1_500L)
    }

    @Test
    fun theLosersAreCancelled() = runBlocking {
        val quick = FakeSource("quick", ms = 50, rows = 3, catalogue = listOf(show("Hoppers")))
        val slow = FakeSource("slow", ms = 3_000, rows = 9, catalogue = listOf(show("Hoppers")))

        Streams.episodeList(listOf("Hoppers"), null, listOf(quick, slow))

        assertTrue("the losing source was never cancelled", waitForCancellation(slow))
    }

    @Test
    fun aLateAnswerNeverReplacesTheWinner() = runBlocking {
        val quick = FakeSource("quick", ms = 50, rows = 3, catalogue = listOf(show("Hoppers")))
        val slow = FakeSource("slow", ms = 400, rows = 9, catalogue = listOf(show("Hoppers")))

        val listing = Streams.episodeList(listOf("Hoppers"), null, listOf(quick, slow))

        assertEquals("quick", listing?.sourceId)
        assertEquals(3, listing?.episodes?.size)

        // And it is still the winner's list after the slow source would have finished.
        delay(700)
        assertEquals("quick", listing?.sourceId)
        assertEquals(3, listing?.episodes?.size)
    }

    @Test
    fun aSourceWithNoRowsDoesNotWinTheRace() = runBlocking {
        val empty = FakeSource("empty", ms = 20, rows = 0, catalogue = listOf(show("Hoppers")))
        val hasThem = FakeSource("has-them", ms = 200, rows = 4, catalogue = listOf(show("Hoppers")))

        val listing = Streams.episodeList(listOf("Hoppers"), null, listOf(empty, hasThem))

        assertEquals("has-them", listing?.sourceId)
        assertEquals(4, listing?.episodes?.size)
    }

    @Test
    fun aSourceThatDoesNotKnowTheTitleCannotWin() = runBlocking {
        val other = FakeSource("other", ms = 20, rows = 5, catalogue = listOf(show("Bleach")))
        val hasIt = FakeSource("has-it", ms = 200, rows = 2, catalogue = listOf(show("Hoppers")))

        val listing = Streams.episodeList(listOf("Hoppers"), null, listOf(other, hasIt))

        assertEquals("has-it", listing?.sourceId)
        assertTrue("the source with another show was asked", other.asked)
    }

    /**
     * A read that cannot be interrupted must not hold the list.
     *
     * A plain OkHttp call does not look at cancellation, so the walk cannot rely on cancel() to
     * end a child. The winner has to be handed back while the slow read is still on the wire,
     * which is what a coroutineScope could not do: it waited for every child.
     */
    @Test
    fun aSourceThatCannotBeCancelledDoesNotHoldTheWinner() = runBlocking {
        val quick = FakeSource("quick", ms = 50, rows = 3, catalogue = listOf(show("Hoppers")))
        val stuck = StuckSource("stuck", 2_000L)

        val started = System.currentTimeMillis()
        val listing = Streams.episodeList(listOf("Hoppers"), null, listOf(stuck, quick))
        val took = System.currentTimeMillis() - started

        assertEquals("quick", listing?.sourceId)
        assertTrue(
            "the list waited for a read that cannot be cancelled: " + took + " ms",
            took < 1_000L
        )
    }

    /** A source whose read blocks its thread and never looks at cancellation. */
    private class StuckSource(sourceId: String, private val ms: Long) : StreamSource {
        override val id: String = sourceId
        override val label: String = sourceId
        override val browserOnly: Boolean = false
        override val homeUrl: String = ""
        override fun searchUrl(query: String): String = ""

        override suspend fun catalogue(): List<SourceShow> =
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                Thread.sleep(ms)
                listOf(SourceShow(id = "1", title = "Hoppers", cover = "", episodes = 9, year = 0))
            }

        override suspend fun episodes(show: SourceShow): List<SourceEpisode> =
            (1..9).map { SourceEpisode(it, "الحلقة $it", "k$it") }

        override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? = null
    }

    @Test
    fun nothingAnsweredIsNothing() = runBlocking {
        val one = FakeSource("one", ms = 20, rows = 5, catalogue = listOf(show("Bleach")))
        val two = FakeSource("two", ms = 30, rows = 5, catalogue = listOf(show("Naruto")))

        val listing = Streams.episodeList(listOf("Hoppers"), null, listOf(one, two))

        assertNull(listing)
        assertTrue(one.asked && two.asked)
    }
}
