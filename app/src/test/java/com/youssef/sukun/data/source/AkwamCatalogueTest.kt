package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The films catalogue, read from a fixture instead of the network, so the result is the same
 * on every machine. A malformed row must be skipped, never thrown: one bad <loc> used to be
 * able to take the whole catalogue with it.
 */
class AkwamCatalogueTest {

    private val base = "https://akwam.ss"

    private val sitemap = """
        <?xml version="1.0" encoding="UTF-8"?>
        <urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
          <url><loc>https://akwam.ss/movie/11804/justice-falls</loc></url>
          <url><loc>https://akwam.ss/movie/227/الفيل-الأزرق-3</loc></url>
          <url><loc>https://akwam.ss/series/6038/tantara</loc></url>
          <url><loc>https://akwam.ss/tag/action</loc></url>
          <url><loc>https://akwam.ss/movie/9999/</loc></url>
          <url><loc></loc></url>
          <url><loc>not a url at all</loc></url>
        </urlset>
    """.trimIndent()

    @Test
    fun filmsAndSeriesAreKeptAndEverythingElseIsSkipped() {
        val entries = AkwamCatalogue.parseSitemap(sitemap, base)

        assertEquals(3, entries.size)
        assertEquals(
            listOf(
                "https://akwam.ss/movie/11804/justice-falls",
                "https://akwam.ss/movie/227/الفيل-الأزرق-3",
                "https://akwam.ss/series/6038/tantara"
            ),
            entries.map { it.url }
        )
    }

    @Test
    fun titlesAreTheLastSegmentWithDashesAsSpaces() {
        val entries = AkwamCatalogue.parseSitemap(sitemap, base)
        assertEquals("justice falls", entries[0].title)
        assertEquals("الفيل الأزرق 3", entries[1].title)
        assertEquals("tantara", entries[2].title)
    }

    @Test
    fun aMalformedSitemapReturnsNothingInsteadOfThrowing() {
        assertTrue(AkwamCatalogue.parseSitemap("", base).isEmpty())
        assertTrue(AkwamCatalogue.parseSitemap("<urlset><url></urlset>", base).isEmpty())
    }

    @Test
    fun theSnapshotCarriesTheSameShape() {
        val json = """[{"u":"https://akwam.ss/movie/1/a-film","t":"a film","y":2019},"""
            .plus("""{"t":"no url"},""")
            .plus("""{"u":"https://akwam.ss/series/2/a-series","t":"a series","y":0}]""")

        val entries = AkwamCatalogue.parseSnapshot(json)

        assertEquals(2, entries.size)
        assertEquals("a film", entries[0].title)
        assertEquals(2019, entries[0].year)
        assertEquals("a series", entries[1].title)
    }

    @Test
    fun aTmdbPosterWinsOverAkwamsOwnCover() {
        val json = """[{"u":"https://akwam.ss/movie/1/a-film","t":"a film",""" +
            """"p":"/thumb/178x260/uploads/abc.webp","m":"/xyz789.jpg"}]"""
        val entries = AkwamCatalogue.parseSnapshot(json)
        assertEquals(
            "https://image.tmdb.org/t/p/w500/xyz789.jpg",
            entries[0].cover
        )
    }

    @Test
    fun withoutATmdbPosterAkwamsCoverIsKept() {
        val json = """[{"u":"https://akwam.ss/movie/1/a-film","t":"a film",""" +
            """"p":"/thumb/178x260/uploads/abc.webp"}]"""
        val entries = AkwamCatalogue.parseSnapshot(json)
        assertEquals(
            "https://img-akwam.dl365s.com/thumb/178x260/uploads/abc.webp",
            entries[0].cover
        )
    }

    @Test
    fun withNeitherPosterTheCoverIsEmptyAndTheGradientShows() {
        val json = """[{"u":"https://akwam.ss/movie/1/a-film","t":"a film"}]"""
        val entries = AkwamCatalogue.parseSnapshot(json)
        assertEquals("", entries[0].cover)
    }
}
