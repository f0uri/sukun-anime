package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WitanimeParseTest {

    @Test
    fun theShowIsChosenOutOfAPlainSearchPage() {
        val html = """
            <html><head><title>نتائج البحث</title></head><body>
            <a href="https://witanime.site/">الرئيسية</a>
            <a href="https://witanime.site/anime/black-clover-2nd-season">Black Clover</a>
            </body></html>
        """.trimIndent()
        val chosen = WitanimeSource.chooseShow(
            WitanimeSource.parseCandidates(html),
            listOf("Black Clover")
        )
        assertEquals("black-clover-2nd-season", chosen?.id)
    }

    @Test
    fun aPageThatNamesNoShowSaysSo() {
        assertEquals(
            null,
            WitanimeSource.chooseShow(
                WitanimeSource.parseCandidates("<a href=\"/\">home</a>"),
                listOf("Black Clover")
            )
        )
        assertEquals(null, WitanimeSource.chooseShow(WitanimeSource.parseCandidates(null), listOf("Black Clover")))
    }

    @Test
    fun everyWatchLinkIsNumberedByItsOwnAddress() {
        val html = """
            <a href="https://witanime.site/watch/show/2">الحلقة 2</a>
            <a href="https://witanime.site/watch/show/1">الحلقة 1</a>
            <a href="https://witanime.site/watch/show/1">again</a>
            <a href="https://witanime.site/anime/show">the show</a>
            <a href="https://witanime.site/watch/other-show/9">another show</a>
        """.trimIndent()
        val rows = WitanimeSource.parseWatchLinksHtml(html)
        assertEquals(listOf(1, 2, 9), rows.map { it.number })
        assertEquals("https://witanime.site/watch/show/1", rows[0].key)
    }

    @Test
    fun aChallengePageIsNeverAPageToParse() {
        assertTrue(WitanimeSource.looksChallenged("<title>Just a moment...</title>"))
        assertTrue(WitanimeSource.looksChallenged("<script src=\"/cdn-cgi/challenge-platform/x\"></script>"))
        assertTrue(!WitanimeSource.looksChallenged("<a href=\"/watch/show/1\">الحلقة 1</a>"))
    }

    @Test
    fun anEmptyOrMissingPageHasNoRows() {
        assertTrue(WitanimeSource.parseWatchLinksHtml(null).isEmpty())
        assertTrue(WitanimeSource.parseWatchLinksHtml("").isEmpty())
    }
}
