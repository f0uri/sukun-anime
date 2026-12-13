package com.youssef.sukun.data.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClearanceTest {

    @Test
    fun aClearanceIsFoundInsideAWholeCookieHeader() {
        val header = "cf_clearance=abc123; other=1; path=/"
        assertEquals("abc123", Clearance.value(header))
        assertEquals(null, Clearance.value("other=1"))
        assertEquals(null, Clearance.value(null))
        assertEquals(null, Clearance.value("cf_clearance=; other=1"))
    }

    @Test
    fun clearanceCountsOnlyWhenTheValueIsNew() {
        assertTrue(Clearance.earned(null, "cf_clearance=new"))
        assertTrue(Clearance.earned("cf_clearance=old", "cf_clearance=new"))
        // The same value again is not a solve: the page merely finished loading.
        assertFalse(Clearance.earned("cf_clearance=same", "cf_clearance=same"))
        assertFalse(Clearance.earned(null, null))
        assertFalse(Clearance.earned("cf_clearance=old", ""))
    }

    @Test
    fun onlyCloudflaresOwnHeaderIsAChallenge() {
        assertTrue(Clearance.isChallenge(mapOf("cf-mitigated" to "challenge")))
        assertTrue(Clearance.isChallenge(mapOf("CF-Mitigated" to "CHALLENGE")))
        assertFalse(Clearance.isChallenge(mapOf("server" to "cloudflare")))
        assertFalse(Clearance.isChallenge(emptyMap()))
    }

    @Test
    fun aChallengeIsNeverAnEmptyList() {
        val challenged: Clearance.Outcome = Clearance.Outcome.Challenged("witanime.site")
        assertFalse(challenged is Clearance.Outcome.Loaded)
        assertFalse(challenged === Clearance.Outcome.Empty)
    }
}
