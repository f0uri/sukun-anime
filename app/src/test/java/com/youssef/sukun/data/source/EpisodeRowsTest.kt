package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Only rows with a source behind them are drawn. A count AniList knows is not a list: filling
 * one in produces rows that look real, cannot play, and every tap on them ends in the same
 * error.
 */
class EpisodeRowsTest {

    @Test
    fun aKnownCountWithNoSourceDrawsNoRows() {
        assertTrue(EpisodeRows.build(12, emptyList()).isEmpty())
    }

    @Test
    fun theSourcesOwnRowsAreKeptAsTheyAre() {
        val fromSource = listOf(
            SourceEpisode(number = 3, title = "الحلقة 3: البداية", key = "https://example.test/3"),
            SourceEpisode(number = 1, title = "الحلقة 1", key = "https://example.test/1")
        )
        val rows = EpisodeRows.build(5, fromSource)
        assertEquals(listOf(1, 3), rows.map { it.number })
        assertEquals("https://example.test/3", rows[1].key)
    }

    @Test
    fun aRowWithoutAnAddressIsNotARow() {
        val mixed = listOf(
            SourceEpisode(number = 1, title = "الحلقة 1", key = "https://example.test/1"),
            SourceEpisode(number = 2, title = "الحلقة 2", key = "")
        )
        assertEquals(listOf(1), EpisodeRows.build(2, mixed).map { it.number })
    }

    @Test
    fun theSameEpisodeListedTwiceIsOneRow() {
        val twice = listOf(
            SourceEpisode(number = 4, title = "أ", key = "a"),
            SourceEpisode(number = 4, title = "ب", key = "b")
        )
        assertEquals(1, EpisodeRows.build(0, twice).size)
    }

    @Test
    fun theShortfallIsWhatTheEntryHasAndNoSourceGave() {
        val rows = listOf(SourceEpisode(1, "الحلقة 1", "a"), SourceEpisode(3, "الحلقة 3", "c"))
        assertEquals(10, EpisodeRows.shortfall(12, rows))
        assertEquals(0, EpisodeRows.shortfall(0, rows))
        assertEquals(0, EpisodeRows.shortfall(2, rows))
    }
}
