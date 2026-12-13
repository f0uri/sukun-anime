package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two parsers, against the shape the site actually serves.
 *
 * The show listing is the site's own catalogue: a poster block per show with the title under
 * it. The episode archive is where the episodes are, because a show page carries none.
 */
class ShahiidParseTest {

    // Cut down from the real listing, keeping its markup.
    private val listing = """
        <div class="one-poster col-lg-2 col-md-3 col-sm-4 col-xs-6">
          <div class="wrap-poster clearfix">
            <a href="https://shahiid-anime.net/anime/chou-kaguya-hime/">
              <img width="200" height="283"
                   src="https://shahiid-anime.net/wp-content/uploads/153953l-200x283.jpg" alt="أونا">
            </a>
            <h2><a href="https://shahiid-anime.net/anime/chou-kaguya-hime/">أونا Chou Kaguya-hime! مترجم</a></h2>
          </div>
        </div>
        <div class="one-poster col-lg-2 col-md-3 col-sm-4 col-xs-6">
          <div class="wrap-poster clearfix">
            <a href="https://shahiid-anime.net/anime/mononoke-movie-3-hebigami/">
              <img src="https://shahiid-anime.net/wp-content/uploads/mononoke.jpg" alt="فيلم">
            </a>
            <h2><a href="https://shahiid-anime.net/anime/mononoke-movie-3-hebigami/">فيلم Mononoke Movie 3: Hebigami مترجم</a></h2>
          </div>
        </div>
    """.trimIndent()

    @Test
    fun theListingGivesEachShowItsSlugItsTitleAndItsPoster() {
        val shows = ShahiidSource.parseShows(listing)
        assertEquals(2, shows.size)
        assertEquals("chou-kaguya-hime", shows[0].id)
        assertEquals("أونا Chou Kaguya-hime! مترجم", shows[0].title)
        assertTrue(shows[0].cover.contains("153953l-200x283.jpg"))
        assertEquals("mononoke-movie-3-hebigami", shows[1].id)
    }

    @Test
    fun aPageWithNoPostersIsAnEmptyListNotAPartialOne() {
        assertEquals(0, ShahiidSource.parseShows("<html><body>404</body></html>").size)
    }

    @Test
    fun theArchiveGivesEachEpisodeItsSlugAndItsAddress() {
        val archive = """
            <div>
              <a href="https://shahiid-anime.net/episodes/ao-ashi-season-2-ep-11/">الحلقة 11</a>
              <a href="https://shahiid-anime.net/episodes/black-clover-2nd-season-ep-3/">الحلقة 3</a>
              <a href="https://shahiid-anime.net/episodes/page/2/">التالي</a>
            </div>
        """.trimIndent()
        val links = ShahiidSource.parseEpisodeLinks(archive)
        assertEquals(2, links.size)
        assertEquals("ao-ashi-season-2-ep-11", links[0].first)
        assertEquals("https://shahiid-anime.net/episodes/ao-ashi-season-2-ep-11/", links[0].second)
        // A pagination link is not an episode.
        assertTrue(links.none { it.first.startsWith("page") })
    }
}
