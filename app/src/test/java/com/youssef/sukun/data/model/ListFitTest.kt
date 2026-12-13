package com.youssef.sukun.data.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListFitTest {

    @Test
    fun oneEpisodeCanNeverBecomeEleven() {
        assertFalse(ListFit.accepts(1, 11))
        assertTrue(ListFit.accepts(1, 1))
    }

    @Test
    fun elevenCanNeverBecomeOne() {
        assertFalse(ListFit.accepts(11, 1))
        assertTrue(ListFit.accepts(11, 11))
    }

    @Test
    fun aSourceThatLagsAnAiringShowIsStillAccepted() {
        assertTrue(ListFit.accepts(12, 11))
        assertTrue(ListFit.accepts(12, 10))
        assertFalse(ListFit.accepts(12, 9))
        assertTrue(ListFit.accepts(148, 147))
    }

    @Test
    fun aSpecialOrASplitCourOnTheSamePageIsNotThrownAway() {
        assertTrue(ListFit.accepts(12, 13))
        assertTrue(ListFit.accepts(12, 14))
        assertTrue(ListFit.accepts(24, 26))
        assertTrue(ListFit.accepts(1, 3))
        assertFalse(ListFit.accepts(1, 5))
    }

    @Test
    fun anUnknownCountAcceptsAnythingAndAnEmptyListAcceptsNothing() {
        assertTrue(ListFit.accepts(null, 11))
        assertTrue(ListFit.accepts(0, 11))
        assertFalse(ListFit.accepts(11, 0))
    }
}
