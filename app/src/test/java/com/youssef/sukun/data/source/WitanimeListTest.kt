package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A completed show's episode list, taken from its own page.
 *
 * The page carries one watch link per episode and the number is in the address, so the
 * number never comes from a row's position. This is the case that fails today: a finished
 * show has no posts in any newest-episodes feed.
 */
class WitanimeListTest {

    @Test
    fun theNumberComesFromTheAddressNotTheOrder() {
        // Taken from the real page, which lists the newest episode first.
        val raw = """
            ["https://witanime.site/watch/black-clover-2nd-season/11",
             "https://witanime.site/watch/black-clover-2nd-season/1",
             "https://witanime.site/watch/black-clover-2nd-season/2"]
        """.trimIndent()
        val rows = WitanimeSource.parseWatchLinks(raw)
        assertEquals(listOf(1, 2, 11), rows.map { it.number })
        assertEquals("https://witanime.site/watch/black-clover-2nd-season/1", rows.first().key)
    }

    @Test
    fun aLinkWithNoNumberIsSkippedRatherThanGuessed() {
        val raw = """
            ["https://witanime.site/watch/black-clover-2nd-season/3",
             "https://witanime.site/watch/black-clover-2nd-season/"]
        """.trimIndent()
        val rows = WitanimeSource.parseWatchLinks(raw)
        assertEquals(1, rows.size)
        assertEquals(3, rows.first().number)
    }

    @Test
    fun aPageWithNoWatchLinksIsAnEmptyList() {
        assertTrue(WitanimeSource.parseWatchLinks("[]").isEmpty())
        assertTrue(WitanimeSource.parseWatchLinks(null).isEmpty())
        assertTrue(WitanimeSource.parseWatchLinks("not json").isEmpty())
    }

    @Test
    fun aDuplicateNumberKeepsTheFirstAddress() {
        val raw = """
            ["https://witanime.site/watch/show/4",
             "https://witanime.site/watch/show/4-again/4"]
        """.trimIndent()
        val rows = WitanimeSource.parseWatchLinks(raw)
        assertEquals(1, rows.size)
        assertEquals("https://witanime.site/watch/show/4", rows.first().key)
    }
}
