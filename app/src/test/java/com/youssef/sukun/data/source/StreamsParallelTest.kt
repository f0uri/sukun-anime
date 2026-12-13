package com.youssef.sukun.data.source

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A tap's time, which is the thing he actually feels.
 *
 * In series the tap waited for every source to finish before trying the next one: his log had a
 * 1.1 MB catalogue read, a seven-page crawl and an eight-second index read one after another
 * before a frame appeared. The chain is asked in parallel now, the first answer wins, and a
 * source that knows it cannot serve is not asked at all.
 */
class StreamsParallelTest {

    private class FakeSource(
        sourceId: String,
        private val ms: Long,
        private val url: String? = null,
        private val serves: Boolean = true
    ) : StreamSource {
        var asked = false
            private set

        override val id: String = sourceId
        override val label: String = sourceId
        override val browserOnly: Boolean = false
        override val homeUrl: String = "https://example.test/"
        override fun searchUrl(query: String): String = ""
        override fun canServe(): Boolean = serves

        override suspend fun catalogue(): List<SourceShow> {
            asked = true
            delay(ms)
            return listOf(SourceShow(id = "1", title = "Bleach", cover = "", episodes = 366, year = 2004))
        }

        override suspend fun episodes(show: SourceShow): List<SourceEpisode> =
            listOf(SourceEpisode(350, "الحلقة 350", "350"))

        override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? =
            url?.let { SourceStream(it, hls = false, quality = "720p") }
    }

    @Test
    fun aSlowSourceDoesNotHoldUpTheOneThatAnswers() = runBlocking {
        val slow = FakeSource("slow", ms = 1_500)
        val quick = FakeSource("quick", ms = 100, url = "https://quick.test/350.mp4")

        val started = System.currentTimeMillis()
        val resolved = Streams.forTitle(listOf("Bleach"), 350, listOf(slow, quick))
        val took = System.currentTimeMillis() - started

        assertEquals("https://quick.test/350.mp4", resolved?.url)
        assertTrue(
            "the tap waited for the slow source: " + took + " ms",
            took < 1_000L
        )
    }

    @Test
    fun aSourceThatCannotServeIsNeverAsked() = runBlocking {
        val shut = FakeSource("shut", ms = 100, url = "https://shut.test/350.mp4", serves = false)
        val open = FakeSource("open", ms = 100, url = "https://open.test/350.mp4")

        val resolved = Streams.forTitle(listOf("Bleach"), 350, listOf(shut, open))

        assertEquals("https://open.test/350.mp4", resolved?.url)
        assertTrue("a shut source was asked anyway", !shut.asked)
    }

    @Test
    fun aChainWhereNobodyHasItStillEndsWithNothing() = runBlocking {
        val one = FakeSource("one", ms = 50)
        val two = FakeSource("two", ms = 50)

        val resolved = Streams.forTitle(listOf("Bleach"), 350, listOf(one, two))

        assertNull(resolved)
        assertTrue(one.asked && two.asked)
    }
}
