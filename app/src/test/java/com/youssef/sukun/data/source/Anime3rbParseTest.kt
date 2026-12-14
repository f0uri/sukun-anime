package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * anime3rb's four reads, from fixtures in the shapes the site publishes.
 *
 * The source is behind a challenge, so nothing here touches the network: what is pinned is the
 * parsing and the matching, which is where a new source usually goes quietly wrong.
 */
class Anime3rbParseTest {

    private val search = """
        {"data":[
          {"id":1,"slug":"sousou-no-frieren","name":"Sousou no Frieren",
           "alternative_names":["Frieren: Beyond Journey's End","Frieren"],"type":"tv",
           "total_videos_count":28,"web_url":"https://anime3rb.com/titles/sousou-no-frieren"},
          {"id":2,"slug":"outlaw-star","name":"Outlaw Star",
           "alternative_names":"Seihou Bukyou Outlaw Star","type":"tv",
           "total_videos_count":25,"web_url":"https://anime3rb.com/titles/outlaw-star"}
        ]}
    """.trimIndent()

    @Test
    fun everyHitCarriesItsOwnAlternativeNames() {
        val hits = Anime3rbSource.parseSearch(search)

        assertEquals(2, hits.size)
        assertEquals("sousou-no-frieren", hits[0].slug)
        assertTrue(hits[0].alternativeNames.contains("Frieren"))
        // The same field arrives as a string on some entries.
        assertTrue(hits[1].alternativeNames.contains("Seihou Bukyou Outlaw Star"))
    }

    @Test
    fun theSitesOwnNameScoresHigherThanAnAlternative() {
        val hits = Anime3rbSource.parseSearch(search)

        // Our name inside the site's own name is the site's name, however short it is.
        assertEquals(2, Anime3rbSource.scoreOf(hits[0], listOf("Sousou no Frieren")))
        assertEquals(2, Anime3rbSource.scoreOf(hits[0], listOf("Frieren")))

        // Reached only through the site's alternative names: the site calls it "Sousou no
        // Frieren", our English name shares no substring with that, and the alternative list
        // is what carries it.
        assertEquals(1, Anime3rbSource.scoreOf(hits[0], listOf("Frieren: Beyond Journey's End")))
    }

    @Test
    fun aDifferentShowScoresNothingRatherThanMatching() {
        val hits = Anime3rbSource.parseSearch(search)

        assertEquals(0, Anime3rbSource.scoreOf(hits[0], listOf("Outlaw Star")))
    }

    @Test
    fun theEpisodeRowsComeFromTheTitlesRead() {
        val body = """
            {"data":{"id":1,"slug":"sousou-no-frieren","episodes":[
              {"number":2,"label":"الحلقة 2","duration_seconds":1440,"web_url":"https://anime3rb.com/episode/2"},
              {"number":1,"label":"الحلقة 1","duration_seconds":1440,"web_url":"https://anime3rb.com/episode/1"}
            ]}}
        """.trimIndent()

        val rows = Anime3rbSource.parseEpisodes(body)

        assertEquals(listOf(1, 2), rows.map { it.number })
        assertEquals("https://anime3rb.com/episode/1", rows[0].key)
    }

    @Test
    fun thePlayerAddressIsReadOutOfTheEscapedSnapshot() {
        val page = """
            <div wire:snapshot="{&quot;data&quot;:{&quot;video_url&quot;:&quot;https:\/\/video.vid3rb.com\/player\/abc-123?token=t&amp;expires=1&quot;}}"></div>
        """.trimIndent()

        assertEquals(
            "https://video.vid3rb.com/player/abc-123?token=t&expires=1",
            Anime3rbSource.parsePlayerUrl(page)
        )
        assertNull(Anime3rbSource.parsePlayerUrl("<html><body>nothing here</body></html>"))
    }

    @Test
    fun theEmptyPremiumEntryIsSkippedForTheBestRealQuality() {
        val player = """
            <script>
            var video_sources = [
              {"src":"","label":"1080p Premium"},
              {"src":"https://cdn.example/720.mp4","label":"720p"},
              {"src":"https://cdn.example/1080.mp4","label":"1080p"}
            ];
            </script>
        """.trimIndent()

        val chosen = Anime3rbSource.bestSource(player)

        assertEquals("https://cdn.example/1080.mp4", chosen?.first)
        assertEquals("1080p", chosen?.second)
        assertNull(Anime3rbSource.bestSource("<script>var nothing = [];</script>"))
    }
}
