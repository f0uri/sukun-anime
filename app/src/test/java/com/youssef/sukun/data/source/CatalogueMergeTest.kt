package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * The same show arrives from two sites with different decoration, and it must become one
 * card. Different shows, or a different season of the same show, must stay apart. The
 * matching is exact on the normalised form, never fuzzy.
 */
class CatalogueMergeTest {

    private class Site(private val sourceId: String) : StreamSource {
        override val id: String = sourceId
        override val label: String = sourceId
        override val browserOnly: Boolean = false
        override val homeUrl: String = "https://example.test/"
        override suspend fun catalogue(): List<SourceShow> = emptyList()
        override suspend fun episodes(show: SourceShow): List<SourceEpisode> = emptyList()
        override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? = null
        override fun searchUrl(query: String): String = homeUrl
        override fun isStreamFrame(url: String): Boolean = false
        override suspend fun resolve(embedUrl: String): String? = null
    }

    private val a = Site("anime4up")
    private val b = Site("snoanime")

    private fun show(title: String, year: Int = 0) =
        SourceShow(id = title, title = title, cover = "", episodes = 12, year = year)

    @Test
    fun theSameShowDecoratedDifferentlyBecomesOneCard() {
        val merged = Catalogue.merge(
            listOf(
                a to show("Hoppers الحلقة 3 مترجمة"),
                b to show("انمي Hoppers FHD"),
                a to show("Hoppers اون لاين 1080p")
            )
        )
        assertEquals(1, merged.size)
        assertEquals("Hoppers الحلقة 3 مترجمة", merged[0].second.title)
    }

    @Test
    fun arabicDiacriticsAndLetterFormsDoNotSplitAShow() {
        val merged = Catalogue.merge(
            listOf(
                a to show("مُغَامَرَة إيما"),
                b to show("مغامرة ايما")
            )
        )
        assertEquals(1, merged.size)
    }

    @Test
    fun theSameSeasonWrittenAsAWordOrADigitCollapses() {
        val merged = Catalogue.merge(
            listOf(
                a to show("Hoppers الموسم الثاني"),
                b to show("Hoppers الموسم 2")
            )
        )
        assertEquals(1, merged.size)
    }

    @Test
    fun aDifferentSeasonStaysADifferentCard() {
        val merged = Catalogue.merge(
            listOf(
                a to show("Hoppers الموسم 2"),
                b to show("Hoppers الموسم 3")
            )
        )
        assertEquals(2, merged.size)
    }

    @Test
    fun twoDifferentShowsWithSimilarNamesStayApart() {
        val merged = Catalogue.merge(
            listOf(
                a to show("Attack on Titan"),
                b to show("Attack on Titan: Final Season")
            )
        )
        assertEquals(2, merged.size)
    }

    @Test
    fun aFilmSequelNumberIsNotAnEpisodeTail() {
        val merged = Catalogue.merge(
            listOf(
                a to show("الفيل الأزرق 3"),
                b to show("الفيل الأزرق 4")
            )
        )
        assertEquals(2, merged.size)
        assertNotEquals(Catalogue.identity("الفيل الأزرق 3"), Catalogue.identity("الفيل الأزرق 4"))
    }

    @Test
    fun theNormalisedFormDropsTheEpisodeTailAndTheQualityWords() {
        assertEquals(
            Catalogue.identity("Hoppers"),
            Catalogue.identity("Hoppers الحلقة 12 مترجمة FHD")
        )
    }
}
