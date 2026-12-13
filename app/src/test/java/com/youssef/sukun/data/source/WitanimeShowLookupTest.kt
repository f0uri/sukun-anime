package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Witanime's show lookup, which is how every show became Frieren.
 *
 * The search page carries the results and, beside them, links to popular shows. Taking the
 * first /anime/ link took a sidebar entry as the answer, so Outlaw Star, Case Closed and the
 * HUNTER x HUNTER pilot all resolved to sousou-no-frieren. These are the pages and the names
 * from that report.
 */
class WitanimeShowLookupTest {

    /** A search page with no result: one sidebar link, which is what used to be taken. */
    private val emptyResultPage = """
        <div class="sidebar">
          <a href="https://witanime.site/anime/sousou-no-frieren">
            <span>الموسم الأول</span> Sousou no Frieren
          </a>
        </div>
        <div class="search-results"><p>لا توجد نتائج</p></div>
    """.trimIndent()

    /** A search page with the result among other links. */
    private val resultPage = """
        <div class="sidebar">
          <a href="https://witanime.site/anime/sousou-no-frieren">Sousou no Frieren</a>
        </div>
        <div class="results">
          <a href="https://witanime.site/anime/outlaw-star">Outlaw Star</a>
          <a href="https://witanime.site/anime/one-piece">One Piece</a>
        </div>
    """.trimIndent()

    private val titles = listOf("Outlaw Star", "Seihou Bukyou Outlaw Star")

    @Test
    fun theFirstLinkOnThePageIsNotTheAnswer() {
        val candidates = WitanimeSource.parseCandidates(emptyResultPage)

        assertEquals(1, candidates.size)
        assertEquals("sousou-no-frieren", candidates.first().id)
        assertNull(
            "a sidebar link was accepted as Outlaw Star",
            WitanimeSource.chooseShow(candidates, titles)
        )
    }

    @Test
    fun theResultIsFoundAmongTheOtherLinks() {
        val chosen = WitanimeSource.chooseShow(WitanimeSource.parseCandidates(resultPage), titles)

        assertEquals("outlaw-star", chosen?.id)
    }

    @Test
    fun theBrowserAnswerIsParsedTheSameWay() {
        val payload = """[["https://witanime.site/anime/sousou-no-frieren","Sousou no Frieren"],
                        ["https://witanime.site/anime/case-closed","Case Closed"]]"""

        val chosen = WitanimeSource.chooseShow(
            WitanimeSource.parseCandidates(payload),
            listOf("Detective Conan", "Case Closed")
        )

        assertEquals("case-closed", chosen?.id)
    }

    @Test
    fun theThreeShowsThatBecameFrierenFindNothingOnAnEmptyPage() {
        val candidates = WitanimeSource.parseCandidates(emptyResultPage)

        assertNull(WitanimeSource.chooseShow(candidates, listOf("Outlaw Star")))
        assertNull(WitanimeSource.chooseShow(candidates, listOf("Detective Conan", "Case Closed")))
        assertNull(
            WitanimeSource.chooseShow(candidates, listOf("HUNTER×HUNTER Pilot-ban", "HUNTER×HUNTER パイロット版"))
        )
    }

    @Test
    fun aNameThatContainsTheSearchedOneIsStillAccepted() {
        // The site decorates its titles; a link that names the show is the show.
        val page = """<a href="https://witanime.site/anime/one-piece">One Piece مترجم</a>"""

        val chosen = WitanimeSource.chooseShow(WitanimeSource.parseCandidates(page), listOf("One Piece"))

        assertEquals("one-piece", chosen?.id)
    }
}
