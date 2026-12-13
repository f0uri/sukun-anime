package com.youssef.sukun.data.model

import com.youssef.sukun.data.db.AnimeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Which entry a source's row belongs to, when the search answers with the whole franchise.
 *
 * Three cases from the phone are the reason this file exists: a 1998 pilot standing in for the
 * series, a film standing in for the run, and a one-episode Frieren special standing in for
 * twenty-eight episodes. In each one the entry that got picked could not hold the episode being
 * played, which is an impossibility and not a preference, so it is a hard rule here.
 */
class IdentityFloorTest {

    private fun entry(
        id: Int,
        title: String,
        format: String?,
        episodes: Int?,
        popularity: Int = 0
    ) = AnimeEntity(
        id = id,
        titleRomaji = title,
        titleEnglish = null,
        titleNative = "",
        coverImageUrl = null,
        bannerImageUrl = null,
        description = null,
        season = null,
        seasonYear = null,
        format = format,
        status = null,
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
    fun aOneEpisodeFrierenSpecialCannotStandInForTwentyEightEpisodes() {
        val special = entry(1, "Sousou no Frieren: Marumaru no Mahou", "SPECIAL", 1, popularity = 90000)
        val series = entry(2, "Sousou no Frieren", "TV", 28, popularity = 80000)

        val picked = Identity.pick(listOf(special, series), atLeastEpisodes = 28)

        assertEquals("the series is the entry that can hold episode 28", 2, picked?.id)
    }

    @Test
    fun aFilmCannotStandInForTheRunPastItsOnlyEpisode() {
        val film = entry(3, "Earwig and the Witch", "MOVIE", 1, popularity = 95000)
        val series = entry(4, "Earwig and the Witch", "TV", 12, popularity = 1000)

        val picked = Identity.pick(listOf(film, series), atLeastEpisodes = 5)

        assertEquals("a film has no episode five", 4, picked?.id)
    }

    @Test
    fun a1998PilotCannotStandInForTheSeriesThatFollowed() {
        val pilot = entry(5, "Cowboy Bebop", "SPECIAL", 1, popularity = 99000)
        val series = entry(6, "Cowboy Bebop", "TV", 26, popularity = 98000)

        val picked = Identity.pick(listOf(pilot, series), atLeastEpisodes = 12)

        assertEquals(6, picked?.id)
    }

    @Test
    fun anEntryThatDoesNotSayHowManyEpisodesItHasIsNotRejected() {
        // An airing show reports no count, and refusing it would empty the screen for it.
        val airing = entry(7, "Sousou no Frieren", "TV", null, popularity = 50000)
        val special = entry(8, "Sousou no Frieren Special", "SPECIAL", 1, popularity = 90000)

        val picked = Identity.pick(listOf(special, airing), atLeastEpisodes = 28)

        assertEquals(7, picked?.id)
    }

    @Test
    fun episodeOneRejectsNothingSoAShortShowStillOpens() {
        val only = entry(9, "A One Episode OVA", "OVA", 1, popularity = 10)

        assertEquals(9, Identity.pick(listOf(only), atLeastEpisodes = 1)?.id)
    }

    @Test
    fun aMusicVideoIsStillNeverTheShow() {
        val music = entry(10, "Sousou no Frieren", "MUSIC", 1, popularity = 99000)

        assertNull(Identity.pick(listOf(music), atLeastEpisodes = 1))
    }
}
