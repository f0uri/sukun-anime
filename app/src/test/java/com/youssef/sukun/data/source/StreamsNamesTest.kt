package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The names a chain is asked with.
 *
 * A row came from a source's own catalogue, so its title is a name that source already agreed
 * with. When the AniList entry behind the screen is the wrong one, its names belong to that
 * wrong entry and no catalogue matches them - which is exactly how Frieren's twenty-eight rows
 * were refused by three sources that all carry the show.
 */
class StreamsNamesTest {

    @Test
    fun theRowsOwnTitleComesFirst() {
        val names = Streams.namesFor(
            "Sousou no Frieren",
            listOf("Sousou no Frieren: Marumaru no Mahou", "Frieren: Beyond Journey's End")
        )

        assertEquals("Sousou no Frieren", names.first())
        assertEquals(3, names.size)
    }

    @Test
    fun aNameAlreadyHeldIsNotAskedTwice() {
        val names = Streams.namesFor(
            "Sousou no Frieren",
            listOf("sousou no frieren", "Sousou no Frieren", "Frieren")
        )

        assertEquals(listOf("Sousou no Frieren", "Frieren"), names)
    }

    @Test
    fun aRowThatBelongsToAnotherShowDoesNotLeadTheSearch() {
        // This is the Frieren bug: a row from a misfiled listing put "Sousou no Frieren" first
        // for every show, and the chain then played Frieren's episode.
        val names = Streams.namesFor(
            "Sousou no Frieren",
            listOf("Outlaw Star", "Seihou Bukyou Outlaw Star")
        )

        assertEquals(listOf("Outlaw Star", "Seihou Bukyou Outlaw Star"), names)
    }

    @Test
    fun aBlankOrMissingRowTitleChangesNothing() {
        val titles = listOf("Sousou no Frieren", "Frieren")

        assertEquals(titles, Streams.namesFor(null, titles))
        assertEquals(titles, Streams.namesFor("   ", titles))
    }
}
