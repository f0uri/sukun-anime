package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Reading akwam's listing pages, which is what the film chips and the film search use.
 * The markup is the site's own; a page that changes shape must not throw.
 */
class AkwamListingTest {

    private val listing = """
        <div class="entry-box entry-box-1">
          <div class="labels d-flex"><span class="label quality">WEB-DL</span></div>
          <div class="entry-image">
            <a href="https://akwam.ss/movie/11804/justice-falls" class="box">
              <img src="https://img-akwam.dl365s.com/thumb/178x260/placeholder.png"
                   data-src="https://img-akwam.dl365s.com/thumb/178x260/uploads/j6fEq.webp"
                   alt="Justice Falls"/>
            </a>
          </div>
        </div>
        <div class="entry-box entry-box-1">
          <div class="entry-image">
            <a href="https://akwam.ss/series/6038/tantara" class="box">
              <img data-src="https://img-akwam.dl365s.com/thumb/178x260/placeholder.png" alt="Tantara"/>
            </a>
          </div>
        </div>
        <div class="entry-box entry-box-1">
          <div class="entry-image"><a href="https://akwam.ss/tag/action">no poster, not a title</a></div>
        </div>
    """.trimIndent()

    @Test
    fun aListingPageGivesOneEntryPerCard() {
        val entries = AkwamCatalogue.parseListing(listing)
        assertEquals(2, entries.size)
        assertEquals("https://akwam.ss/movie/11804/justice-falls", entries[0].url)
        assertEquals("Justice Falls", entries[0].title)
        assertEquals("https://img-akwam.dl365s.com/thumb/178x260/uploads/j6fEq.webp", entries[0].cover)
        assertEquals("WEB-DL", entries[0].quality)
    }

    @Test
    fun aPlaceholderPosterIsNotACover() {
        val entries = AkwamCatalogue.parseListing(listing)
        assertEquals("", entries[1].cover)
        assertEquals("Tantara", entries[1].title)
    }

    @Test
    fun aPageWithNoCardsIsEmptyNotACrash() {
        assertTrue(AkwamCatalogue.parseListing("").isEmpty())
        assertTrue(AkwamCatalogue.parseListing("<html><body>blocked</body></html>").isEmpty())
    }

    @Test
    fun aFilmPageGivesItsSynopsisAndPoster() {
        val page = """
            <html><head>
            <meta property="og:image" content="https://img-akwam.dl365s.com/thumb/830x506/uploads/j5pCm.jpeg">
            <meta property="og:description" content="يعود رامبو لمهمته الأخيرة.">
            </head><body><h1 class="text-white">Rambo 5: Last Blood</h1></body></html>
        """.trimIndent()
        val details = AkwamCatalogue.parseDetails(page)
        assertEquals("Rambo 5: Last Blood", details.title)
        assertEquals("يعود رامبو لمهمته الأخيرة.", details.synopsis)
        assertTrue(details.cover.endsWith("j5pCm.jpeg"))
    }
}
