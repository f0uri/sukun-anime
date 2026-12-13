package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * An akwam row's number and label come from the page's own text, never from where the row
 * sits.
 *
 * The links are bare ids (/episode/188, 189, 190 ... with gaps), so counting rows labelled
 * the run by position. On a page listed newest first, or with one link missing, every label
 * would be wrong and a tap would play a different episode than the label says. The page
 * shows the real number beside each link, and it names the series, which is also how a link
 * from a related block is kept out.
 */
class AkwamEpisodeNumberTest {

    private val series = "عائلة الأستاذ شلش"

    private fun link(id: Int, text: String) =
        PageLink("https://akwam.ss/episode/$id", text)

    // The real page: ids skip 194, 198 and 199, and the text carries the true number.
    private val realPage = listOf(
        link(188, "حلقة 1 : مسلسل عائلة الأستاذ شلش"),
        link(189, "حلقة 2 : مسلسل عائلة الأستاذ شلش"),
        link(190, "حلقة 3 : مسلسل عائلة الأستاذ شلش"),
        link(193, "حلقة 6 : مسلسل عائلة الأستاذ شلش"),
        link(195, "حلقة 7 : مسلسل عائلة الأستاذ شلش"),
        link(200, "حلقة 10 : مسلسل عائلة الأستاذ شلش"),
        link(205, "حلقة 15 : مسلسل عائلة الأستاذ شلش")
    )

    @Test
    fun theNumberIsTheOneThePageShowsNotThePosition() {
        val rows = AkwamEpisodeLabels.numbered(realPage, series)
        assertEquals(listOf(1, 2, 3, 6, 7, 10, 15), rows.map { it.number })
        assertEquals("الحلقة 7", rows[4].title)
        assertEquals("https://akwam.ss/episode/195", rows[4].key)
    }

    @Test
    fun aPageListedNewestFirstKeepsItsOwnNumbers() {
        val reversed = realPage.reversed()
        val rows = AkwamEpisodeLabels.numbered(reversed, series)
        assertEquals(listOf(1, 2, 3, 6, 7, 10, 15), rows.map { it.number })
        assertEquals("https://akwam.ss/episode/205", rows.last().key)
    }

    @Test
    fun aLinkThatNamesAnotherSeriesIsNotThisSeriesEpisode() {
        val withForeign = realPage + link(900, "حلقة 4 : مسلسل آخر تماما")
        val rows = AkwamEpisodeLabels.numbered(withForeign, series)
        assertEquals(7, rows.size)
        assertFalse(rows.any { it.key.endsWith("/900") })
    }

    @Test
    fun aPageWithNoNumberAnywhereIsStillShownAndSaysSo() {
        val unnumbered = listOf(
            PageLink("https://akwam.ss/episode/1", "شاهد"),
            PageLink("https://akwam.ss/episode/2", "شاهد")
        )
        val rows = AkwamEpisodeLabels.numbered(unnumbered, series)
        assertEquals(listOf(1, 2), rows.map { it.number })
    }

    @Test
    fun aFilmPageWithOnlyItsWatchLinkIsOneRow() {
        val film = listOf(PageLink("https://akwam.ss/watch/224/242/rambo-iii", "مشاهدة"))
        val rows = AkwamEpisodeLabels.numbered(film, "rambo-iii")
        assertEquals(1, rows.size)
        assertEquals(1, rows.first().number)
        assertEquals("مشاهدة", rows.first().title)
        assertEquals("https://akwam.ss/watch/224/242/rambo-iii", rows.first().key)
    }

    @Test
    fun theSameSeriesNameIsRecognisedThroughItsDecorations() {
        assertTrue(AkwamEpisodeLabels.namesSameSeries("حلقة 7 : مسلسل عائلة الأستاذ شلش", series))
        assertTrue(AkwamEpisodeLabels.namesSameSeries("الحلقة 2 : عائلة الاستاذ شلش", series))
        assertFalse(AkwamEpisodeLabels.namesSameSeries("حلقة 4 : مسلسل آخر تماما", series))
    }
}
