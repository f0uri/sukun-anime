package com.youssef.sukun.data.source

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The stream chain, from the other side: which source is asked first, and what the screen is
 * told when every source refuses.
 *
 * Both matter for the same report. A row's source and the source that failed are usually not
 * the same one - a witanime row is a list row and is played by this chain - so a failure line
 * built from the row's source names a step that was never taken. The chain keeps its own last
 * word, and this is the guard that it keeps the right one.
 */
class StreamsChainDeclineTest {

    private fun show(title: String) =
        SourceShow(id = title, title = title, cover = "", episodes = 1, year = 0)

    private class FakeSource(
        sourceId: String,
        private val decline: String? = null,
        private val url: String? = null,
        private val rows: Boolean = true,
        private val ms: Long = 0
    ) : StreamSource {
        override val id: String = sourceId
        override val label: String = sourceId
        override val browserOnly: Boolean = false
        override val homeUrl: String = "https://example.test/"
        override var lastDecline: String? = decline
        override fun searchUrl(query: String): String = ""

        override suspend fun catalogue(): List<SourceShow> {
            if (ms > 0) kotlinx.coroutines.delay(ms)
            return listOf(SourceShow(id = "1", title = "Bleach", cover = "", episodes = 366, year = 2004))
        }

        override suspend fun episodes(show: SourceShow): List<SourceEpisode> =
            if (rows) listOf(SourceEpisode(350, "الحلقة 350", "350")) else emptyList()

        override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? =
            url?.let { SourceStream(it, hls = false, quality = "720p") }
    }

    @Test
    fun theFirstSourceToAnswerWinsTheRace() = runBlocking {
        // The chain is asked in parallel now, so "first" means first to answer, not first in
        // the list: the slow one is passed on the way and must not delay the tap.
        val slow = FakeSource("slow", decline = "timeout", ms = 600)
        val quick = FakeSource("quick", url = "https://quick.test/350.mp4", ms = 20)
        val third = FakeSource("third", url = "https://third.test/350.mp4", ms = 400)

        val resolved = Streams.forTitle(listOf("Bleach"), 350, listOf(slow, quick, third))

        assertEquals("https://quick.test/350.mp4", resolved?.url)
        assertEquals("quick", resolved?.sourceId)
    }

    @Test
    fun aChainThatEndsWithNothingKeepsTheLastWordThatExplainsIt() = runBlocking {
        val first = FakeSource("snoanime", decline = "timeout")
        val second = FakeSource("blkom", decline = "challenged")

        val resolved = Streams.forTitle(listOf("Bleach"), 350, listOf(first, second))

        assertNull(resolved)
        // Which source is quoted last depends on which one finished last, and they run at the
        // same time now; what matters is that one of the real reasons is kept, not a blank.
        assertTrue(
            "no reason was kept: " + Streams.lastChainDecline,
            Streams.lastChainDecline == "snoanime|timeout" || Streams.lastChainDecline == "blkom|challenged"
        )
    }

    @Test
    fun aSourceThatWasAskedAndAnsweredHasNoDeclineToQuote() = runBlocking {
        // It knew the title, had the row, and handed back no address: the page had no player.
        val quiet = FakeSource("quiet", decline = null, url = null)

        val resolved = Streams.forTitle(listOf("Bleach"), 350, listOf(quiet))

        assertNull(resolved)
        assertNull(Streams.lastChainDecline)
    }

    @Test
    fun aSourceThatDoesNotKnowTheEpisodeIsSkippedWithoutDeclaring() = runBlocking {
        val without = FakeSource("without", decline = null, rows = false)

        val resolved = Streams.forTitle(listOf("Bleach"), 350, listOf(without))

        assertNull(resolved)
        assertNull(Streams.lastChainDecline)
    }
}
