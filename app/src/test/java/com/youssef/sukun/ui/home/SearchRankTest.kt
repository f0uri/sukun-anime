package com.youssef.sukun.ui.home

import com.youssef.sukun.data.db.AnimeEntity
import com.youssef.sukun.ui.common.FormatLabel
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The ranking that put a one-episode 1998 pilot above the series he searched for.
 *
 * Ranking decides order and nothing else: it never picks which entry a show is, and it
 * never merges two entries.
 */
class SearchRankTest {

    private fun anime(
        id: Int,
        title: String,
        format: String?,
        episodes: Int?,
        popularity: Int?
    ) = AnimeEntity(
        id = id,
        titleRomaji = title,
        titleEnglish = title,
        titleNative = title,
        coverImageUrl = null,
        bannerImageUrl = null,
        description = null,
        season = null,
        seasonYear = null,
        format = format,
        status = "FINISHED",
        episodes = episodes,
        duration = null,
        startDate = null,
        endDate = null,
        nextAiringEpisode = null,
        nextAiringAt = null,
        averageScore = null,
        popularity = popularity,
        genres = "",
        studios = "",
        source = ""
    )

    @Test
    fun aTvRunLeadsOverAPilotOva() {
        val pilot = anime(1, "HUNTER×HUNTER Pilot-ban", "OVA", 1, 9000)
        val series = anime(2, "HUNTER×HUNTER", "TV", 148, 500)
        val ranked = SearchRank.rank(listOf(pilot, series))
        assertEquals(listOf(2, 1), ranked.map { it.id })
    }

    @Test
    fun aFilmDoesNotLeadOverARun() {
        val film = anime(3, "Black Clover: Sword of the Wizard King", "MOVIE", 1, 9000)
        val series = anime(4, "Black Clover", "TV", 170, 100)
        assertEquals(listOf(4, 3), SearchRank.rank(listOf(film, series)).map { it.id })
    }

    @Test
    fun moreEpisodesComeBeforeFewerInsideTheSameFormat() {
        val short = anime(5, "Show", "TV", 12, 9000)
        val long = anime(6, "Show", "TV", 148, 100)
        assertEquals(listOf(6, 5), SearchRank.rank(listOf(short, long)).map { it.id })
    }

    @Test
    fun popularityBreaksATieAndTheSearchOrderBreaksTheLastOne() {
        val quiet = anime(7, "Show", "TV", 24, 100)
        val loud = anime(8, "Show", "TV", 24, 900)
        assertEquals(listOf(8, 7), SearchRank.rank(listOf(quiet, loud)).map { it.id })
        val first = anime(9, "Show", "TV", 24, 100)
        val second = anime(10, "Show", "TV", 24, 100)
        assertEquals(listOf(9, 10), SearchRank.rank(listOf(first, second)).map { it.id })
    }

    @Test
    fun anEntryWithNoFormatIsRankedLastButNeverDropped() {
        val unknown = anime(11, "Show", null, null, null)
        val series = anime(12, "Show", "TV", 12, null)
        val ranked = SearchRank.rank(listOf(unknown, series))
        assertEquals(2, ranked.size)
        assertEquals(12, ranked.first().id)
    }

    @Test
    fun theCardSaysWhatItIsAndHowLongItIs() {
        assertEquals("OVA · حلقة واحدة", FormatLabel.cardLine("OVA", 1))
        assertEquals("مسلسل · 148 حلقة", FormatLabel.cardLine("TV", 148))
        assertEquals("مسلسل · حلقتان", FormatLabel.cardLine("TV", 2))
        assertEquals("فيلم", FormatLabel.cardLine("MOVIE", null))
    }
}
