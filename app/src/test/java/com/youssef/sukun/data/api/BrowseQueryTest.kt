package com.youssef.sukun.data.api

import okhttp3.OkHttpClient
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The «الكل» chip reads its cards from the browse query, and one lost field there shows up
 * as a wrong number on every card rather than as an error. This test is the guard: the
 * browse text must ask for the fields the cards and the ranking read.
 */
class BrowseQueryTest {

    private val query = AniListApiClient(OkHttpClient()).browseQuery

    @Test
    fun theBrowseQueryAsksForTheEpisodeCountTheCardPrints() {
        assertTrue(
            "the browse query no longer asks for episodes:\n" + query,
            Regex("(?m)^\\s*episodes\\s*$").containsMatchIn(query)
        )
    }

    @Test
    fun theBrowseQueryAsksForWhatTheRankingSortsOn() {
        assertTrue(Regex("(?m)^\\s*format\\s*$").containsMatchIn(query))
        assertTrue(Regex("(?m)^\\s*popularity\\s*$").containsMatchIn(query))
    }

    @Test
    fun theBrowseQueryIsAnimeOnlyAndSortedByPopularity() {
        assertTrue(query.contains("type: ANIME"))
        assertTrue(query.contains("sort: POPULARITY_DESC"))
    }
}
