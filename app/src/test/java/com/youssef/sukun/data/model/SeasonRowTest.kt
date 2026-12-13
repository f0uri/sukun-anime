package com.youssef.sukun.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeasonRowTest {

    private fun entry(
        id: Int,
        title: String,
        format: String,
        year: Int?,
        relation: String? = null
    ) = SeasonRow.Entry(id, title, format, year, relation)

    @Test
    fun aShowWithNoRelatedRunHasOneChipAndTheScreenKeepsItHidden() {
        val chips = SeasonRow.of(entry(1, "Solo Show", "TV", 2020), emptyList())
        assertEquals(1, chips.size)
        assertTrue(chips[0].selected)
    }

    @Test
    fun seasonsAndPartsBecomeOneRowInWatchOrder() {
        val current = entry(2, "Show 2nd Season", "TV", 2021)
        val related = listOf(
            entry(1, "Show", "TV", 2019, "PREQUEL"),
            entry(3, "Show 3rd Season", "TV", 2023, "SEQUEL")
        )
        val chips = SeasonRow.of(current, related)
        assertEquals(listOf(1, 2, 3), chips.map { it.id })
        assertTrue(chips[1].selected)
        assertEquals("2nd Season", chips[1].label)
    }

    @Test
    fun aFilmOrAnOvaIsNeverASeason() {
        val current = entry(10, "Show", "TV", 2020)
        val related = listOf(
            entry(11, "Show: The Movie", "MOVIE", 2021, "SEQUEL"),
            entry(12, "Show OVA", "OVA", 2022, "SEQUEL"),
            entry(13, "Show Short", "SPECIAL", 2022, "SEQUEL"),
            entry(14, "Show 2nd Season", "TV", 2023, "SEQUEL")
        )
        val chips = SeasonRow.of(current, related)
        assertEquals(listOf(10, 14), chips.map { it.id })
    }

    @Test
    fun aParentJoinsTheRowBecauseItIsTheSameRun() {
        val current = entry(20, "Show", "TV", 2022)
        val chips = SeasonRow.of(current, listOf(entry(21, "Show Part 1", "ONA", 2021, "PARENT")))
        assertEquals(listOf(21, 20), chips.map { it.id })
    }

    @Test
    fun aChipWithNoNameOfItsOwnFallsBackToTheYearThenThePosition() {
        val current = entry(30, "Show", "TV", 2020)
        val chips = SeasonRow.of(
            current,
            listOf(entry(31, "Show", "TV", 2021, "SEQUEL"), entry(32, "", "TV", null, "SEQUEL"))
        )
        assertEquals("2021", chips[1].label)
        assertEquals("الموسم 3", chips[2].label)
    }

    @Test
    fun theSameEntryListedTwiceIsOneChip() {
        val current = entry(40, "Show", "TV", 2020)
        val chips = SeasonRow.of(
            current,
            listOf(entry(40, "Show", "TV", 2020, "PREQUEL"), entry(41, "Show 2", "TV", 2021, "SEQUEL"))
        )
        assertEquals(listOf(40, 41), chips.map { it.id })
    }
}
