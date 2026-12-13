package com.youssef.sukun.data.repository

import com.youssef.sukun.data.db.AnimeEntity

/**
 * The one rule that keeps upcoming anime out of the app.
 *
 * Every list the app shows comes from AniList, and AniList happily returns titles that have
 * not aired yet. They used to reach the grid and wear a «قريبا» badge. Filtering a Room
 * query did nothing, because the grid never read from Room. This is the single place the
 * rule lives now, and [AnimeListFilterTest] fails loudly if it ever stops holding.
 */
object AnimeListFilter {

    const val NOT_YET_RELEASED = "NOT_YET_RELEASED"

    fun releasedOnly(items: List<AnimeEntity>): List<AnimeEntity> =
        items.filter { it.status != NOT_YET_RELEASED }
}
