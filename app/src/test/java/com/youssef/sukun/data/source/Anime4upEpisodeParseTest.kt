package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The episode list of an anime4up title comes out of the episode post's own detail page.
 *
 * The search index is a feed of the newest post of each show, one entry per title, so
 * reading episodes out of it gave every show a single episode and the list he saw was one
 * row. The detail page carries the whole run, each row with its own id, and that id is what
 * its mirrors are fetched with.
 */
class Anime4upEpisodeParseTest {

    // Cut down from a real detail page, keeping its shape: the newest episode first, then
    // the ones before it, each with its own id and its own servers.
    private val detail = """
        {
          "id": "be59bf829ce1",
          "type": "episode",
          "title": "انمي المحقق كونان Detective Conan الحلقة 1221 مترجمة",
          "episodes_count": 3,
          "episodes": [
            {"number": 1221, "label": "الحلقة1221", "id": "be59bf829ce1",
             "watch_servers": [{"host": "mega.nz", "embed_url": "https://mega.nz/embed/AAA"}]},
            {"number": 1220, "label": "الحلقة1220", "id": "aa11bb22cc33",
             "watch_servers": [{"host": "vidmoly.org", "embed_url": "https://vidmoly.org/embed-x.html"}]},
            {"number": 1219, "label": "الحلقة1219", "id": "dd44ee55ff66",
             "watch_servers": []}
          ]
        }
    """.trimIndent()

    @Test
    fun everyEpisodeOnTheDetailPageBecomesARow() {
        val rows = Anime4upSource.parseEpisodes(detail)
        assertEquals(3, rows?.size)
        assertEquals(listOf(1221, 1220, 1219), rows?.map { it.number })
    }

    @Test
    fun eachRowCarriesItsOwnAddressNotTheShowsFirstOne() {
        val rows = Anime4upSource.parseEpisodes(detail).orEmpty()
        assertEquals("be59bf829ce1", rows[0].key)
        assertEquals("aa11bb22cc33", rows[1].key)
        assertEquals("dd44ee55ff66", rows[2].key)
    }

    @Test
    fun aDetailPageWithNoEpisodeListIsNullRatherThanInventedRows() {
        assertNull(Anime4upSource.parseEpisodes("""{"id":"x","episodes":[]}"""))
        assertNull(Anime4upSource.parseEpisodes("""{"id":"x"}"""))
        assertNull(Anime4upSource.parseEpisodes("not json at all"))
    }

    @Test
    fun anEpisodeWithoutItsOwnIdIsSkipped() {
        val rows = Anime4upSource.parseEpisodes(
            """{"episodes":[{"number":1,"id":""},{"number":2,"id":"keep-me"}]}"""
        )
        assertEquals(1, rows?.size)
        assertEquals("keep-me", rows?.first()?.key)
    }
}
