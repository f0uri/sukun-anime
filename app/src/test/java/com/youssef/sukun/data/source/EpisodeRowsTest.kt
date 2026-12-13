package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rows must exist even when every source refuses: the count AniList gave us is the list.
 * A row is a promise to try, not a claim that the stream is ready.
 */
class EpisodeRowsTest {

    @Test
    fun aKnownCountGivesThatManyRowsWithNoSourceAtAll() {
        val rows = EpisodeRows.build(12, emptyList())
        assertEquals(12, rows.size)
        assertEquals((1..12).toList(), rows.map { it.number })
        assertEquals("الحلقة 7", rows[6].title)
        assertTrue(rows.all { it.key.isEmpty() })
    }

    @Test
    fun sourceTitlesReplaceTheNumbersWhereTheyExist() {
        val fromSource = listOf(
            SourceEpisode(number = 3, title = "الحلقة 3: البداية", key = "https://example.test/3")
        )
        val rows = EpisodeRows.build(5, fromSource)
        assertEquals(5, rows.size)
        assertEquals("الحلقة 3: البداية", rows[2].title)
        assertEquals("https://example.test/3", rows[2].key)
        assertEquals("الحلقة 1", rows[0].title)
    }

    @Test
    fun anUnknownCountFallsBackToWhatTheSourceListed() {
        val fromSource = listOf(
            SourceEpisode(number = 2, title = "الحلقة 2", key = "b"),
            SourceEpisode(number = 1, title = "الحلقة 1", key = "a")
        )
        val rows = EpisodeRows.build(0, fromSource)
        assertEquals(2, rows.size)
        assertEquals(listOf(1, 2), rows.map { it.number })
    }

    @Test
    fun aSourceThatListsMoreRowsThanTheCountWins() {
        val fromSource = (1..24).map {
            SourceEpisode(number = it, title = "الحلقة $it", key = "https://example.test/$it")
        }
        val rows = EpisodeRows.build(1, fromSource)
        assertEquals(24, rows.size)
        assertEquals("https://example.test/1", rows[0].key)
    }

    @Test
    fun aCountOfOneWithNoSourceListIsStillOneRow() {
        val rows = EpisodeRows.build(1, emptyList())
        assertEquals(1, rows.size)
        assertEquals(1, rows[0].number)
    }

    @Test
    fun aRowKeepsItsOwnSourceAddress() {
        val fromSource = listOf(
            SourceEpisode(number = 4, title = "الحلقة 4", key = "https://example.test/ep/4")
        )
        val rows = EpisodeRows.build(12, fromSource)
        assertEquals("https://example.test/ep/4", rows[3].key)
        assertEquals("", rows[4].key)
    }

    @Test
    fun noCountAndNoSourceIsAnEmptyListNotAnInventedOne() {
        assertTrue(EpisodeRows.build(0, emptyList()).isEmpty())
    }

    @Test
    fun aSourceRowWithABlankTitleKeepsItsNumberLabel() {
        val rows = EpisodeRows.build(2, listOf(SourceEpisode(number = 2, title = "  ", key = "k")))
        assertEquals("الحلقة 2", rows[1].title)
        assertEquals("k", rows[1].key)
    }

    @Test
    fun aWholeSourceListWinsOverAnUnknownCount() {
        // The count is missing and the source lists the show's whole run: the run is the list.
        val rows = (1..19).map {
            SourceEpisode(number = it, title = "الحلقة $it", key = "ep-$it")
        }
        val built = EpisodeRows.build(0, rows)
        assertEquals(19, built.size)
        assertEquals("ep-1", built.first().key)
        assertEquals("ep-19", built.last().key)
    }

    @Test
    fun aCountThatKnowsMoreKeepsItsRowsAndBorrowsTheSourceAddresses() {
        val rows = listOf(SourceEpisode(number = 2, title = "الحلقة 2", key = "ep-2"))
        val built = EpisodeRows.build(3, rows)
        assertEquals(listOf(1, 2, 3), built.map { it.number })
        assertEquals("ep-2", built[1].key)
        assertEquals("", built[0].key)
        assertEquals("", built[2].key)
    }

    @Test
    fun oneRowFromTheSourceIsStillOneRow() {
        val rows = listOf(SourceEpisode(number = 1, title = "الحلقة 1", key = "ep-1"))
        assertEquals(1, EpisodeRows.build(0, rows).size)
        assertEquals(1, EpisodeRows.build(1, rows).size)
    }
}
