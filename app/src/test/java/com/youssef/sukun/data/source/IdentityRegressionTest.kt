package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The five identity cases this app got wrong, pinned one by one.
 *
 * Every one of them cost him a real screen: a show that listed another show's episodes, a show
 * that listed nothing while a source carried eight episodes, and two titles that were read as
 * a season marker for a name that was not there. These are the regression suite for identity,
 * so a change to the normaliser has to face all five rather than the two that motivated it.
 */
class IdentityRegressionTest {

    /** One: the show that became Frieren for everything. */
    @Test
    fun aForeignRowTitleIsNotANameOfThisShow() {
        assertTrue(
            "a Frieren row was accepted as a name of Outlaw Star",
            !Streams.agreesWith("Sousou no Frieren", listOf("Outlaw Star"))
        )
        assertEquals("outlaw star", Streams.identity("Outlaw Star").base)
    }

    /** Two: the Horegusuri show, which listed nothing while anime4up carried eight episodes. */
    @Test
    fun aDecoratedAnime4upEntryHasTheSameIdentityAsTheAniListTitle() {
        val decorated =
            "انمي Doumo, Suki na Hito ni Horegusuri wo Irai sareta Majo desu الحلقة 8 مترجمة اون لاين"
        val fromAniList = "Doumo, Suki na Hito ni Horegusuri wo Irai Sareta Majo desu"

        assertEquals(
            Streams.identity(fromAniList),
            Streams.identity(decorated)
        )
    }

    /** Three: 牧神记5, which used to normalise to "5" and read as season five of nothing. */
    @Test
    fun aCjkTitleKeepsItsNameAndIsNotReadAsASeason() {
        val id = Streams.identity("牧神记5")

        assertEquals("牧神记5", id.base)
        assertEquals(0, id.season)
    }

    /** Four: Mushoku Tensei II, where "ii" used to be a base word. */
    @Test
    fun aTrailingRomanNumeralIsASeasonAndNotABaseWord() {
        val id = Streams.identity("Mushoku Tensei II")

        assertEquals("mushoku tensei", id.base)
        assertEquals(2, id.season)
    }

    /**
     * The two Arabic spellings of one word are one word.
     *
     * Catalogue.normalised already unified ta-marbuta and alef-maqsura; identity did not, so the
     * two rules disagreed and a source title written "مدرسه" could not match "مدرسة". This is
     * the one behavioural change the collapse makes, and it can only add matches.
     */
    @Test
    fun theTwoArabicSpellingsOfOneWordHaveOneIdentity() {
        assertEquals(Streams.identity("مدرسة"), Streams.identity("مدرسه"))
        assertEquals(Streams.identity("على"), Streams.identity("علي"))
    }

    /** Five: an English title still matches the shorter name a source uses. */
    @Test
    fun anEnglishTitleMatchesTheSourcesShorterName() {
        assertTrue(
            "Frieren did not match Frieren: Beyond Journey's End",
            Streams.agreesWith("Frieren", listOf("Frieren: Beyond Journey's End"))
        )
    }
}
