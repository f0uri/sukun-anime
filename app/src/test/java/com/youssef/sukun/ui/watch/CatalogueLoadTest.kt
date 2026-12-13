package com.youssef.sukun.ui.watch

import com.youssef.sukun.data.source.SourceEpisode
import com.youssef.sukun.data.source.SourceShow
import com.youssef.sukun.data.source.SourceStream
import com.youssef.sukun.data.source.StreamSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The films screen must always leave the loading state with something to say. Three sources,
 * three ways to fail, one rule.
 */
class CatalogueLoadTest {

    private class FakeSource(
        sourceId: String,
        private val answer: suspend () -> List<SourceShow>
    ) : StreamSource {
        override val id: String = sourceId
        override val label: String = sourceId
        override val browserOnly: Boolean = false
        override val homeUrl: String = "https://example.test/"
        override suspend fun catalogue(): List<SourceShow> = answer()
        override suspend fun episodes(show: SourceShow): List<SourceEpisode> = emptyList()
        override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? = null
        override fun searchUrl(query: String): String = homeUrl
        override fun isStreamFrame(url: String): Boolean = false
        override suspend fun resolve(embedUrl: String): String? = null
    }

    private fun show(id: String, title: String) =
        SourceShow(id = id, title = title, cover = "", episodes = 1, year = 0)

    @Test
    fun aSourceThatThrowsResolvesToTheFailureMessage() = runBlocking {
        val outcome = CatalogueLoad.run(
            listOf(FakeSource("broken") { throw IllegalStateException("boom") })
        )
        assertEquals(CatalogueLoad.FAILED, outcome.message)
        assertTrue(outcome.entries.isEmpty())
    }

    @Test
    fun aSourceThatAnswersNothingResolvesToTheEmptyMessage() = runBlocking {
        val outcome = CatalogueLoad.run(listOf(FakeSource("empty") { emptyList() }))
        assertEquals(CatalogueLoad.NOTHING, outcome.message)
        assertTrue(outcome.entries.isEmpty())
    }

    @Test
    fun aSourceThatNeverAnswersIsStoppedByTheWatchdog() = runBlocking {
        val started = System.currentTimeMillis()
        val outcome = CatalogueLoad.run(
            listOf(FakeSource("hangs") { delay(60_000); emptyList() }),
            watchdogMs = 200
        )
        val took = System.currentTimeMillis() - started

        assertEquals(CatalogueLoad.FAILED, outcome.message)
        assertTrue(outcome.entries.isEmpty())
        assertTrue("the watchdog did not fire, the call took $took ms", took < 5_000)
    }

    @Test
    fun aWorkingSourceGivesTheGridItsEntriesAndNoMessage() = runBlocking {
        val outcome = CatalogueLoad.run(
            listOf(FakeSource("works") { listOf(show("1", "a film"), show("2", "another")) })
        )
        assertEquals(2, outcome.entries.size)
        assertNull(outcome.message)
    }

    @Test
    fun anEntryWithNoEpisodeIsNotShown() = runBlocking {
        val outcome = CatalogueLoad.run(
            listOf(
                FakeSource("works") {
                    listOf(show("1", "has an episode"), show("2", "nothing yet").copy(episodes = 0))
                }
            )
        )
        assertEquals(1, outcome.entries.size)
        assertEquals("has an episode", outcome.entries[0].second.title)
    }

    @Test
    fun oneBrokenSourceDoesNotHideAWorkingOne() = runBlocking {
        val outcome = CatalogueLoad.run(
            listOf(
                FakeSource("broken") { throw IllegalStateException("boom") },
                FakeSource("works") { listOf(show("1", "a film")) }
            )
        )
        assertEquals(1, outcome.entries.size)
        assertNull(outcome.message)
    }
}
