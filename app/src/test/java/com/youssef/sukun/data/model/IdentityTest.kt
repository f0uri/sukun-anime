package com.youssef.sukun.data.model

import com.youssef.sukun.data.db.AnimeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IdentityTest {

    private fun entry(
        id: Int,
        title: String,
        format: String,
        episodes: Int?,
        popularity: Int = 1000
    ) = AnimeEntity(
        id = id, titleRomaji = title, titleEnglish = null, titleNative = "",
        coverImageUrl = null, bannerImageUrl = null, description = null, season = null,
        seasonYear = null, format = format, status = "FINISHED", episodes = episodes,
        duration = null, startDate = null, endDate = null, nextAiringEpisode = null,
        nextAiringAt = null, averageScore = null, popularity = popularity, genres = "",
        studios = "", source = ""
    )

    @Test
    fun aMusicVideoIsNeverTheShow() {
        val picked = Identity.pick(
            listOf(
                entry(1, "Tokyo Autumn Session", "MUSIC", 1),
                entry(2, "Tokyo Autumn Session", "TV", 12)
            ),
            expectedEpisodes = 12
        )
        assertEquals(2, picked?.id)
    }

    @Test
    fun theCountTheSourceCarriesDecidesBetweenSeasons() {
        val picked = Identity.pick(
            listOf(
                entry(10, "Show", "TV", 12, popularity = 9999),
                entry(11, "Show 2nd Season", "TV", 25, popularity = 500)
            ),
            expectedEpisodes = 25
        )
        assertEquals(11, picked?.id)
    }

    @Test
    fun withNoCountFromTheSourceTheMainRunLeads() {
        val picked = Identity.pick(
            listOf(
                entry(20, "Show OVA", "OVA", 1),
                entry(21, "Show", "TV", 24)
            )
        )
        assertEquals(21, picked?.id)
    }

    @Test
    fun nothingAtAllWhenTheOnlyCandidateIsMusic() {
        assertNull(Identity.pick(listOf(entry(30, "Song", "MUSIC", 1))))
    }
}
