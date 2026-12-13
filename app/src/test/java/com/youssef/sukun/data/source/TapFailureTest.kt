package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class TapFailureTest {

    @Test
    fun aChallengeSaysSoInsteadOfSayingNothing() {
        assertEquals(TapFailure.CHALLENGED, TapFailure.describe("challenged", hadRow = true))
    }

    @Test
    fun anEpisodeNoSourceListedIsADifferentSentenceFromAChallenge() {
        assertEquals(TapFailure.NO_SOURCE, TapFailure.describe(null, hadRow = false))
        assertNotEquals(TapFailure.CHALLENGED, TapFailure.describe(null, hadRow = false))
    }

    @Test
    fun aPageThatLoadedWithoutAPlayerIsItsOwnSentence() {
        assertEquals(TapFailure.NO_PLAYER, TapFailure.afterRead(null, hadRow = true))
        assertEquals(TapFailure.NO_PLAYER, TapFailure.describe(null, hadRow = true))
    }

    @Test
    fun aPlayerThatChangedItsShapeSaysSo() {
        assertEquals(TapFailure.CHANGED, TapFailure.describe("changed", hadRow = true))
    }

    @Test
    fun everyDeclineHasItsOwnWords() {
        assertEquals(TapFailure.TIMEOUT, TapFailure.describe("timeout", true))
        assertEquals(TapFailure.EMPTY, TapFailure.describe("empty", true))
        assertEquals(TapFailure.NETWORK, TapFailure.describe("failed", true))
    }
}
