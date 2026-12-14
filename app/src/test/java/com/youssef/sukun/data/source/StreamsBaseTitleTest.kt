package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The names a search is allowed to use for a decorated title.
 *
 * His 10:32pm report was four specials and films - Vivy's PILOT MOVIE, Yuri on Ice's ICE
 * ADOLESCENCE, Koyomi History, HUNTER x HUNTER Pilot-ban - and every source answered "nothing
 * for this title". The base shows are carried: snoanime has "Vivy: Fluorite Eye's Song",
 * "Yuri!!! on Ice" and "Koyomimonogatari". So the base is searched too, and the screen says
 * when the rows are the base's rather than the entry's.
 */
class StreamsBaseTitleTest {

    @Test
    fun aPilotMovieIsSearchedByItsBaseName() {
        assertEquals(
            "Vivy -Fluorite Eye's Song",
            Streams.baseOf("Vivy -Fluorite Eye's Song- : PILOT MOVIE")
        )
    }

    @Test
    fun aPilotBanSuffixIsCutOffTheBaseName() {
        // His 11:56pm log: "HUNTER×HUNTER Pilot-ban" was searched by its full name only, so
        // every source answered nothing for a show they carry under its base name.
        assertEquals("HUNTER×HUNTER", Streams.baseOf("HUNTER×HUNTER Pilot-ban"))
    }

    @Test
    fun aFilmSuffixIsCutOffTheBaseName() {
        assertEquals("Yuri!!! on Ice", Streams.baseOf("Yuri!!! on Ice the Movie: Ice Adolescence"))
        assertEquals("Vivy: Fluorite Eye's Song", Streams.baseOf("Vivy: Fluorite Eye's Song Movie"))
    }

    @Test
    fun aNameWithNothingToCutKeepsItself() {
        assertEquals("", Streams.baseOf("Koyomi History"))
        assertEquals("", Streams.baseOf("One Piece"))
    }

    @Test
    fun theSearchKeepsEveryNameWeHoldAndAddsTheBase() {
        val names = Streams.searchNames(
            listOf("Vivy -Fluorite Eye's Song- : PILOT MOVIE", "Vivy: Fluorite Eye's Song")
        )

        assertTrue(names.contains("Vivy -Fluorite Eye's Song- : PILOT MOVIE"))
        assertTrue(names.contains("Vivy: Fluorite Eye's Song"))
        assertTrue(names.contains("Vivy -Fluorite Eye's Song"))
    }
}
