package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rule that decides two entries are the same show, tested as a rule and not as one bug.
 *
 * Why this rule and not a score: no app that works merges by similarity. Aniyomi keys an
 * entry by (source, url) and Cloudstream by (provider, url), so a show is only ever "the
 * same" through a stored link; Kotatsu recovers a title on another source with exact
 * equality (`x.title == manga.title`). Tonight's decision follows them: strip the format
 * suffix from both sides, compare the base name, and require the season and the format to
 * agree. Nothing here uses a threshold, and nothing here may start to.
 *
 * The cases below are the real ones: the five shows he watches, and the four specials he
 * reported at 10:32pm.
 */
class ShowMatchRulesTest {

    private fun catalogueOf(vararg titles: String): List<SourceShow> = titles.map {
        SourceShow(id = it, title = it, cover = "", episodes = 0, year = 0)
    }

    // ---------------------------------------------------------------- the suffix

    @Test
    fun aFormatWordIsCutOffTheEndOfADecoratedTitle() {
        assertEquals("Yuri!!! on Ice", Streams.baseOf("Yuri!!! on Ice the Movie: Ice Adolescence"))
        assertEquals("Vivy: Fluorite Eye's Song", Streams.baseOf("Vivy: Fluorite Eye's Song Movie"))
    }

    @Test
    fun aNameWithNoFormatWordKeepsNoBase() {
        assertEquals("", Streams.baseOf("One Piece"))
        assertEquals("", Streams.baseOf("Sousou no Frieren"))
        assertEquals("", Streams.baseOf("Koyomi History"))
    }

    @Test
    fun theBaseIsSearchedBesideEveryNameWeHold() {
        val names = Streams.searchNames(
            listOf("Vivy -Fluorite Eye's Song- : PILOT MOVIE", "Vivy: Fluorite Eye's Song")
        )
        assertTrue(names.contains("Vivy: Fluorite Eye's Song"))
        assertTrue(names.size >= 3)
    }

    /**
     * The format boundary is crossed on purpose, and only by the base search.
     *
     * The entry's own name matches nothing, because no source carries a "PILOT MOVIE" entry.
     * The base name does match, so the rows are the base series' run. That is the honest near
     * miss the screen labels with `approximate`; it is not a silent substitution, and it is
     * the only thing that made his four specials list at all.
     */
    @Test
    fun aSpecialFindsItsBaseShowOnlyThroughTheBaseSearch() {
        val catalogue = catalogueOf("Vivy: Fluorite Eye's Song")
        val own = listOf("Vivy -Fluorite Eye's Song- : PILOT MOVIE")

        assertNull("the special's own name must not match a series", Streams.pick(catalogue, own))
        assertEquals(
            "Vivy: Fluorite Eye's Song",
            Streams.pick(catalogue, Streams.searchNames(own))?.title
        )
    }

    /**
     * A film's name is not the series' name, and a film entry is not the series either.
     *
     * `Violet Evergarden Movie` must never be the answer for `Violet Evergarden`: the extra
     * word is Latin, and an added Latin word means a different show. The film's own AniList
     * title does reach the series through the base search, which is the same honest near miss
     * as above and is why the row is labelled rather than silently played.
     */
    @Test
    fun aFilmIsNotTheSeries() {
        val catalogue = catalogueOf("Violet Evergarden", "Violet Evergarden Movie")

        assertEquals("Violet Evergarden", Streams.pick(catalogue, listOf("Violet Evergarden"))?.title)
        assertNull(
            "only the film is carried, so the series is not carried",
            Streams.pick(catalogueOf("Violet Evergarden Movie"), listOf("Violet Evergarden"))
        )
        assertEquals(
            "Violet Evergarden",
            Streams.pick(
                catalogueOf("Violet Evergarden"),
                Streams.searchNames(listOf("Violet Evergarden: Eternity and the Auto Memory Doll"))
            )?.title
        )
    }

    // ---------------------------------------------------------------- the season

    @Test
    fun aSequelIsADifferentRun() {
        val catalogue = catalogueOf("Sousou no Frieren 2nd Season", "Sousou no Frieren")
        assertEquals("Sousou no Frieren", Streams.pick(catalogue, listOf("Sousou no Frieren"))?.title)

        val onlySequel = catalogueOf("Sousou no Frieren 2nd Season")
        assertNull(
            "season 1 must not be served season 2's rows",
            Streams.pick(onlySequel, listOf("Sousou no Frieren"))
        )
        assertEquals(
            "Sousou no Frieren 2nd Season",
            Streams.pick(onlySequel, listOf("Sousou no Frieren 2nd Season"))?.title
        )
    }

    // ---------------------------------------------------------------- the real catalogue

    @Test
    fun onePieceIsNotAnyOfItsFilmsOrSpecials() {
        // The titles snoanime's catalogue carries tonight, beside the series itself.
        val catalogue = catalogueOf(
            "One Piece: Heroines",
            "One Piece: Gyojin Tou-hen",
            "One Piece Film: Red",
            "One Piece Special Episode: Barto`s Secret Room",
            "One Piece"
        )
        assertEquals("One Piece", Streams.pick(catalogue, listOf("One Piece"))?.title)
    }

    @Test
    fun theVioletEvergardenFamilyStaysApart() {
        val catalogue = catalogueOf(
            "Violet Evergarden",
            "Violet Evergarden Gaiden: Eien to Jidou Shuki Ningyou",
            "Violet Evergarden Movie",
            "Violet Evergarden Special"
        )
        assertEquals("Violet Evergarden", Streams.pick(catalogue, listOf("Violet Evergarden"))?.title)
    }

    /**
     * The identity rule is exact, so one romanised letter is the difference between the show
     * and no show. AniList writes "Reijou", every Arabic source writes "Reijo", and neither
     * name matches the other. The show still lists because the screen also searches the card's
     * own title (AnimeDetailsViewModel.titlesFor); an AniList-only path loses it.
     */
    @Test
    fun aRomanisedVowelIsTheDifferenceBetweenTheShowAndNothing() {
        val catalogue = catalogueOf("Yowaki MAX Reijo Nano ni, Ratsuwan Konyakusha-sama no Kake ni Notte Shimatta")
        assertNull(
            Streams.pick(
                catalogue,
                listOf("Yowaki MAX Reijou Nano ni, Ratsuwan Konyakusha-sama no Kake ni Notte Shimatta")
            )
        )
        assertEquals(
            "Yowaki MAX Reijo Nano ni, Ratsuwan Konyakusha-sama no Kake ni Notte Shimatta",
            Streams.pick(
                catalogue,
                listOf("Yowaki MAX Reijo Nano ni, Ratsuwan Konyakusha-sama no Kake ni Notte Shimatta")
            )?.title
        )
    }

    /**
     * "Pilot-ban" is a format suffix like the others.
     *
     * The harness recorded this gap against 1.22.0 - his 11:56pm log had HUNTER×HUNTER
     * Pilot-ban searched by its full name only, so every source answered nothing for a show
     * they carry under the base name. The suffix is in the list now, and this asserts the
     * closed behaviour rather than the gap. See docs/verification-1.22.0.md.
     */
    @Test
    fun aPilotBanSuffixIsSearchedByItsBaseName() {
        assertEquals("HUNTER×HUNTER", Streams.baseOf("HUNTER×HUNTER Pilot-ban"))
        assertEquals(
            "HUNTER×HUNTER",
            Streams.pick(
                catalogueOf("HUNTER×HUNTER"),
                Streams.searchNames(listOf("HUNTER×HUNTER Pilot-ban"))
            )?.title
        )
    }

    // ---------------------------------------------------------------- the row that leads

    @Test
    fun aRowThatNamesAnotherShowCannotLeadTheSearch() {
        val show = listOf("One Piece")
        assertFalse(Streams.agreesWith("Sousou no Frieren", show))
        assertTrue(Streams.agreesWith("One Piece", show))

        // The foreign row is dropped, so it cannot be the name the sources are asked with.
        val names = Streams.namesFor("Sousou no Frieren", show)
        assertEquals(listOf("One Piece"), names)
    }

    @Test
    fun aRowThatSharesANameWithTheShowLeadsIt() {
        val names = Streams.namesFor("One Piece", listOf("One Piece", "ون بيس"))
        assertEquals("One Piece", names.first())
    }
}
