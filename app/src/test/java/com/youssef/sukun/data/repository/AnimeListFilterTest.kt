package com.youssef.sukun.data.repository

import com.youssef.sukun.data.db.AnimeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The bug he caught: every card in the anime grid carried «قريبا». The list the grid gets
 * must contain nothing AniList marks as not yet released. This test is the guard.
 */
class AnimeListFilterTest {

    private fun anime(id: Int, status: String?) = AnimeEntity(
        id = id,
        titleRomaji = "title $id",
        titleEnglish = null,
        titleNative = "عنوان $id",
        coverImageUrl = null,
        bannerImageUrl = null,
        description = null,
        season = null,
        seasonYear = null,
        format = "TV",
        status = status,
        episodes = 12,
        duration = 24,
        startDate = null,
        endDate = null,
        nextAiringEpisode = null,
        nextAiringAt = null,
        averageScore = 80f,
        popularity = 100,
        genres = "Action",
        studios = "Studio",
        source = "ANILIST"
    )

    @Test
    fun aPageWithUpcomingTitlesLosesEveryOneOfThem() {
        val page = listOf(
            anime(1, "RELEASING"),
            anime(2, "NOT_YET_RELEASED"),
            anime(3, "FINISHED"),
            anime(4, "NOT_YET_RELEASED"),
            anime(5, "NOT_YET_RELEASED")
        )

        val shown = AnimeListFilter.releasedOnly(page)

        assertEquals(2, shown.size)
        assertEquals(listOf(1, 3), shown.map { it.id })
        assertTrue(shown.none { it.status == AnimeListFilter.NOT_YET_RELEASED })
    }

    @Test
    fun aPageOfNothingButUpcomingIsEmpty() {
        val page = listOf(anime(7, "NOT_YET_RELEASED"), anime(8, "NOT_YET_RELEASED"))
        assertTrue(AnimeListFilter.releasedOnly(page).isEmpty())
    }

    @Test
    fun aTitleWithNoStatusIsKept() {
        val shown = AnimeListFilter.releasedOnly(listOf(anime(9, null), anime(10, "FINISHED")))
        assertEquals(2, shown.size)
    }

    @Test
    fun anEmptyPageStaysEmpty() {
        assertTrue(AnimeListFilter.releasedOnly(emptyList()).isEmpty())
    }
}
