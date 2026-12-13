package com.youssef.sukun.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which entries share a card.
 *
 * The rule is AniList's own relation graph. These tests are built from what he saw: four
 * Blue Lock cards and seven Black Clover cards, where one is a second season, one is a
 * film, one is a side story and one is a short, and a title comparison cannot tell them
 * apart.
 */
class ShowGraphTest {

    private fun tv(id: Int, title: String, year: Int?, edges: List<ShowEdge> = emptyList()) =
        ShowNode(id = id, title = title, format = "TV", seasonYear = year, edges = edges)

    private fun edge(type: String, target: ShowNode) =
        ShowEdge(type, target.id, target.format, target.seasonYear, target.title)

    @Test
    fun twoSeasonsOfOneShowShareACard() {
        val seasonOne = tv(1, "Blue Lock", 2022)
        val seasonTwo = tv(2, "Blue Lock Season 2", 2024, listOf(edge("PREQUEL", seasonOne)))
        val groups = ShowGraph.group(
            listOf(seasonOne.copy(edges = listOf(edge("SEQUEL", seasonTwo))), seasonTwo)
        )
        assertEquals(1, groups.size)
        assertEquals(2, groups.first().seasonCount)
        // The earliest year is the first season, so that is what the card is called.
        assertEquals("Blue Lock", groups.first().title)
        assertEquals(listOf(1, 2), groups.first().seasons.map { it.id })
    }

    @Test
    fun aFilmSequelStaysItsOwnCardEvenWhenAniListCallsItASequel() {
        val series = tv(10, "Black Clover", 2017)
        val film = ShowNode(
            id = 11,
            title = "Black Clover: Sword of the Wizard King",
            format = "MOVIE",
            seasonYear = 2023,
            edges = listOf(edge("PREQUEL", series))
        )
        val groups = ShowGraph.group(
            listOf(series.copy(edges = listOf(edge("SEQUEL", film))), film)
        )
        assertEquals(2, groups.size)
        assertTrue(groups.any { it.id == 11 && it.seasonCount == 1 })
    }

    @Test
    fun aSideStoryIsItsOwnCardAndIsNotMergedIntoTheRun() {
        val series = tv(20, "Black Clover", 2017)
        val sideStory = ShowNode(
            id = 21,
            title = "Petit Clover",
            format = "TV_SHORT",
            seasonYear = 2018,
            edges = listOf(edge("SIDE_STORY", series))
        )
        val groups = ShowGraph.group(
            listOf(series.copy(edges = listOf(edge("SIDE_STORY", sideStory))), sideStory)
        )
        assertEquals(2, groups.size)
        assertEquals(setOf(20, 21), groups.map { it.id }.toSet())
    }

    @Test
    fun similarTitlesAreNeverGroupedWithoutARelation() {
        // This is the fault the title matching caused once already: two different shows
        // whose names contain each other are still two shows.
        val one = tv(30, "Black Clover", 2017)
        val other = tv(31, "Black Clover: The Movie", 2018)
        val groups = ShowGraph.group(listOf(one, other))
        assertEquals(2, groups.size)
        assertFalse(groups.any { it.seasonCount > 1 })
    }

    @Test
    fun aRelationToAnEntryWeDoNotHoldDoesNotMergeAnything() {
        val seasonTwo = tv(
            41,
            "Blue Lock Season 2",
            2024,
            listOf(
                ShowEdge("PREQUEL", 999, "TV", 2022, "Blue Lock")
            )
        )
        val groups = ShowGraph.group(listOf(seasonTwo))
        assertEquals(1, groups.size)
        assertEquals(1, groups.first().seasonCount)
    }

    @Test
    fun threeSeasonsChainThroughTheMiddleOne() {
        val one = tv(50, "Show", 2015)
        val two = tv(51, "Show 2", 2017, listOf(edge("PREQUEL", one)))
        val three = tv(52, "Show 3", 2019, listOf(edge("PREQUEL", two)))
        val groups = ShowGraph.group(
            listOf(
                one.copy(edges = listOf(edge("SEQUEL", two))),
                two,
                three
            )
        )
        assertEquals(1, groups.size)
        assertEquals(listOf(50, 51, 52), groups.first().seasons.map { it.id })
        assertEquals(3, groups.first().seasonCount)
    }

    @Test
    fun theGroupsKeepTheOrderTheEntriesArrivedIn() {
        val first = tv(60, "A", 2020)
        val second = tv(61, "B", 2010)
        val groups = ShowGraph.group(listOf(first, second))
        assertEquals(listOf(60, 61), groups.map { it.id })
    }

    @Test
    fun anEntryWithNoRelationsIsItsOwnCard() {
        val groups = ShowGraph.group(listOf(tv(70, "Alone", 2001)))
        assertEquals(1, groups.size)
        assertEquals(1, groups.first().seasonCount)
    }
}
