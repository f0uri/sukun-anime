package com.youssef.sukun.data.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The resolver's contract, tested from the answers it actually gives.
 *
 * The titles parameter is not politeness: AniList refuses the server's egress, so the server
 * finds a show by name and the id is only the key. The base title and the season title go
 * together, because one alone matched one source and not the other.
 */
class ResolverClientTest {

    @Test
    fun theTitlesGoTogetherAndEncoded() {
        val encoded = ResolverClient.titlesParam(listOf("Black Clover", "Black Clover Season 2"))
        assertTrue(encoded.contains("%7C"))
        assertEquals(
            "Black+Clover%7CBlack+Clover+Season+2",
            encoded
        )
    }

    @Test
    fun blankAndDuplicateNamesAreDropped() {
        assertEquals("Naruto", ResolverClient.titlesParam(listOf(" ", "Naruto", "Naruto", "")))
    }

    @Test
    fun theEpisodeUrlCarriesTheIdTheNamesAndTheCount() {
        val url = ResolverClient.episodesUrl(
            "https://resolver.example.com",
            anilistId = 86393,
            titles = listOf("Black Clover", "Black Clover Season 2"),
            count = 24
        )
        assertEquals(
            "https://resolver.example.com/v1/shows/86393/episodes" +
                "?titles=Black+Clover%7CBlack+Clover+Season+2&count=24",
            url
        )
        assertTrue(
            ResolverClient.streamsUrl(
                "https://resolver.example.com", 86393, 5,
                listOf("Black Clover"), 24
            ).endsWith("/v1/shows/86393/episodes/5/streams?titles=Black+Clover&count=24")
        )
    }

    @Test
    fun anAnswerThatWorkedSaysWhoAnsweredAndWhatWasTried() {
        val body = """
            {"outcome":{"ok":true,"code":"ok","source":"ristoanime","attempts":[
              {"source":"shahiid","code":"not_here","detail":"scanned 6 archive pages"},
              {"source":"ristoanime","code":"ok"}]}}
        """.trimIndent()
        val outcome = ResolverClient.parseOutcome(body)
        assertTrue(outcome.ok)
        assertEquals("ristoanime", outcome.source)
        assertEquals(2, outcome.lines.size)
        assertTrue(outcome.summary().startsWith("ok via ristoanime"))
        assertTrue(outcome.summary().contains("shahiid=not_here"))
    }

    @Test
    fun aTypedFailureIsReadRatherThanTreatedAsSuccess() {
        val outcome = ResolverClient.parseOutcome(
            """{"outcome":{"ok":false,"code":"titles_required","attempts":[]}}"""
        )
        assertEquals(false, outcome.ok)
        assertEquals("titles_required", outcome.code)
        assertEquals("titles_required", outcome.summary())
    }

    @Test
    fun theEpisodeListIsNumbersAndLabelsInOrder() {
        val rows = ResolverClient.parseEpisodes(
            """{"episodes":[{"number":2,"title":"الحلقة 2"},{"number":1,"title":"الحلقة 1"}]}"""
        )
        assertEquals(listOf(1, 2), rows.map { it.first })
        assertEquals("الحلقة 1", rows.first().second)
    }

    @Test
    fun aStreamThatIsOnlyAHostPageIsNotAStream() {
        // The real answer carried {"url":"https://www.mp4upload.com"} with no file behind it.
        assertNull(
            ResolverClient.parseStream(
                """{"streams":[{"url":"https://www.mp4upload.com","type":"mp4","quality":""}]}"""
            )
        )
    }

    @Test
    fun aRealMediaAddressIsTakenWithItsQuality() {
        val stream = ResolverClient.parseStream(
            """{"streams":[
                 {"url":"https://www.mp4upload.com","type":"mp4","quality":""},
                 {"url":"https://cdn.example.com/ep5-1080.mp4","type":"mp4","quality":"1080p"}]}"""
        )
        assertEquals("https://cdn.example.com/ep5-1080.mp4", stream?.first)
        assertEquals("1080p", stream?.second)
        assertEquals(false, stream?.third)
        val hls = ResolverClient.parseStream(
            """{"streams":[{"url":"https://cdn.example.com/master.m3u8","quality":""}]}"""
        )
        assertEquals(true, hls?.third)
    }

    @Test
    fun thePayloadItPostsCarriesEveryRowWithItsOwnAddress() {
        val body = ResolverClient.episodePayload(
            source = "witanime",
            ref = "https://witanime.site/anime/black-clover-2nd-season",
            title = "Black Clover 2nd Season",
            episodes = listOf(
                com.youssef.sukun.data.source.SourceEpisode(
                    1, "الحلقة 1", "https://witanime.site/watch/black-clover-2nd-season/1"
                ),
                com.youssef.sukun.data.source.SourceEpisode(
                    2, "الحلقة 2", "https://witanime.site/watch/black-clover-2nd-season/2"
                )
            )
        )
        val json = org.json.JSONObject(body)
        assertEquals("witanime", json.getString("source"))
        assertEquals("https://witanime.site/anime/black-clover-2nd-season", json.getString("ref"))
        val rows = json.getJSONArray("episodes")
        assertEquals(2, rows.length())
        assertEquals(1, rows.getJSONObject(0).getInt("number"))
        assertEquals(
            "https://witanime.site/watch/black-clover-2nd-season/1",
            rows.getJSONObject(0).getString("ref")
        )
    }
}
