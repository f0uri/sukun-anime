package com.youssef.sukun.data.source.spec

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The prefetch gate and the prefetch loop, tested before they are built.
 *
 * See [PrefetchSpec] for why this is a specification and not a verification of shipped code.
 */
class PrefetchSpecTest {

    private val now = 1_000_000_000L

    @Test
    fun aShowAiringWithARecentEpisodeIsCheckedAgainInSixHours() {
        val lastEpisode = now - 2 * PrefetchSpec.DAY
        assertEquals(
            now + PrefetchSpec.SIX_HOURS,
            PrefetchSpec.nextCheckAt(now, airing = true, lastEpisodeAt = lastEpisode)
        )
    }

    @Test
    fun anAiringShowWhoseLastEpisodeIsOldIsCheckedAgainInADay() {
        val lastEpisode = now - 30 * PrefetchSpec.DAY
        assertEquals(
            now + PrefetchSpec.DAY,
            PrefetchSpec.nextCheckAt(now, airing = true, lastEpisodeAt = lastEpisode)
        )
        assertEquals(
            now + PrefetchSpec.DAY,
            PrefetchSpec.nextCheckAt(now, airing = true, lastEpisodeAt = null)
        )
    }

    @Test
    fun aFinishedShowIsCheckedAgainInSevenDays() {
        assertEquals(
            now + PrefetchSpec.SEVEN_DAYS,
            PrefetchSpec.nextCheckAt(now, airing = false, lastEpisodeAt = now - 400 * PrefetchSpec.DAY)
        )
    }

    @Test
    fun aShowWhoseStateIsUnknownIsCheckedAgainInADay() {
        assertEquals(
            now + PrefetchSpec.DAY,
            PrefetchSpec.nextCheckAt(now, airing = null, lastEpisodeAt = null)
        )
    }

    @Test
    fun onlyTheCardsThatAreDueAreFetched() {
        val cards = listOf(
            PrefetchSpec.Card(1, "due", now - 1),
            PrefetchSpec.Card(2, "not yet", now + PrefetchSpec.HOUR),
            PrefetchSpec.Card(3, "due", now)
        )
        assertEquals(listOf(1, 3), PrefetchSpec.due(cards, now).map { it.anilistId })
    }

    @Test
    fun atMostSixCardsPerOpen() {
        val cards = (1..20).map { PrefetchSpec.Card(it, "card $it", now - 1) }
        assertEquals(PrefetchSpec.MAX_CARDS, PrefetchSpec.due(cards, now).size)
    }

    @Test
    fun aPrefetchYieldsTheMomentHeTaps() = runBlocking {
        var tapped = false
        var loaded = 0
        val cards = (1..6).map { PrefetchSpec.Card(it, "card $it", now - 1) }

        val started = System.currentTimeMillis()
        val done = PrefetchSpec.prefetch(
            cards = cards,
            now = now,
            tapped = { tapped },
            gapMs = 300L,
            load = { loaded++; if (loaded == 1) tapped = true }
        )
        val took = System.currentTimeMillis() - started

        assertEquals("a prefetch kept going after the tap", 1, done)
        assertTrue("the prefetch did not stop at the tap: " + took + " ms", took < 900L)
    }

    @Test
    fun aPrefetchIsSequentialWithAGap() = runBlocking {
        val order = ArrayList<Int>()
        val cards = (1..3).map { PrefetchSpec.Card(it, "card $it", now - 1) }

        PrefetchSpec.prefetch(
            cards = cards,
            now = now,
            tapped = { false },
            gapMs = 50L,
            load = { order.add(it.anilistId) }
        )

        assertEquals(listOf(1, 2, 3), order)
    }
}
