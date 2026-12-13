package com.youssef.sukun.data.source.spec

import kotlinx.coroutines.delay

/**
 * Prefetching the first screen's cards, as an executable specification.
 *
 * PRODUCTION DOES NOT IMPLEMENT THIS YET on `feat/base-title`: nothing reads or writes
 * `next_check_at`, and nothing prefetches. This object exists so the rules can be tested
 * before they are built, and so the implementation has cases to satisfy. It is test-only;
 * it ships in nothing. When the real type lands, point [PrefetchSpecTest] at it and delete
 * this file.
 *
 * Why it is gated at all: prefetching on open without a stored due time is six requests in
 * the void on every launch, which is the hammering he asked to avoid. With a due time the
 * worst case is six shows that are already due, and a show that answered recently is not
 * asked again.
 *
 * The intervals are the architecture study's, taken from how Aniyomi schedules a library
 * update: a show that is airing and had an episode in the last seven days is checked every
 * six hours, a finished show every seven days, and a show whose state is unknown every day.
 */
object PrefetchSpec {

    const val MAX_CARDS = 6
    const val HOUR = 60L * 60L * 1000L
    const val SIX_HOURS = 6L * HOUR
    const val DAY = 24L * HOUR
    const val SEVEN_DAYS = 7L * DAY

    data class Card(val anilistId: Int, val title: String, val nextCheckAt: Long)

    /**
     * When a show is worth asking about again.
     *
     * [airing] is null when we do not know, which is the common case for a card that came
     * from a source's catalogue rather than from AniList.
     */
    fun nextCheckAt(now: Long, airing: Boolean?, lastEpisodeAt: Long?): Long = when {
        airing == true && lastEpisodeAt != null && now - lastEpisodeAt <= SEVEN_DAYS ->
            now + SIX_HOURS
        airing == true -> now + DAY
        airing == false -> now + SEVEN_DAYS
        else -> now + DAY
    }

    /** The cards worth asking about now, in the order they are on screen, capped. */
    fun due(cards: List<Card>, now: Long, max: Int = MAX_CARDS): List<Card> =
        cards.filter { it.nextCheckAt <= now }.take(max)

    /**
     * Fetches the due cards in order, one at a time with [gapMs] between them, and stops the
     * moment [tapped] says the person is using the app.
     *
     * Three rules in one loop, because they are one behaviour: sequential (never a burst),
     * capped (never the whole screen), and it yields to a tap (a prefetch must never be
     * between him and the screen he is trying to open).
     */
    suspend fun prefetch(
        cards: List<Card>,
        now: Long,
        tapped: () -> Boolean,
        gapMs: Long = 400L,
        load: suspend (Card) -> Unit
    ): Int {
        var loaded = 0
        for (card in due(cards, now)) {
            if (tapped()) return loaded
            load(card)
            loaded++
            delay(gapMs)
            if (tapped()) return loaded
        }
        return loaded
    }
}
