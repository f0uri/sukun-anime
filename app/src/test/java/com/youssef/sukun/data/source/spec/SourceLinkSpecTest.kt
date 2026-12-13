package com.youssef.sukun.data.source.spec

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two rules of the persistent show-to-source link, tested before it is built.
 *
 * See [SourceLinkSpec] for why this is a specification and not a verification of shipped
 * code: on `feat/base-title` there is no table to test yet.
 */
class SourceLinkSpecTest {

    private fun link(
        title: String,
        confidence: SourceLinkSpec.Confidence,
        source: String = "snoanime",
        showId: String = "1"
    ) = SourceLinkSpec.Link(
        anilistId = 21,
        sourceId = source,
        sourceShowId = showId,
        sourceTitle = title,
        matchedQuery = title,
        confidence = confidence,
        verifiedAt = 1_000L,
        nextCheckAt = 2_000L,
        episodeCount = 28
    )

    @Test
    fun aConfirmedRowIsNotDisplacedByAHeuristicOne() {
        val confirmed = link("One Piece", SourceLinkSpec.Confidence.CONFIRMED, showId = "532")
        val guess = link("One Piece Film: Red", SourceLinkSpec.Confidence.HEURISTIC, showId = "11192")

        assertFalse(SourceLinkSpec.mayReplace(confirmed, guess))
    }

    @Test
    fun aHeuristicRowIsDisplacedByAConfirmedOne() {
        val guess = link("One Piece Film: Red", SourceLinkSpec.Confidence.HEURISTIC, showId = "11192")
        val confirmed = link("One Piece", SourceLinkSpec.Confidence.CONFIRMED, showId = "532")

        assertTrue(SourceLinkSpec.mayReplace(guess, confirmed))
    }

    @Test
    fun aConfirmedRowIsReplacedByAnotherConfirmedOne() {
        // A re-verification is allowed to correct a confirmed row: the source may have moved
        // the show, and refusing that would pin the app to a dead id forever.
        val confirmed = link("One Piece", SourceLinkSpec.Confidence.CONFIRMED, showId = "532")
        val moved = link("One Piece", SourceLinkSpec.Confidence.CONFIRMED, showId = "9001")

        assertTrue(SourceLinkSpec.mayReplace(confirmed, moved))
    }

    @Test
    fun theFirstRowIsAlwaysKept() {
        assertTrue(
            SourceLinkSpec.mayReplace(null, link("One Piece", SourceLinkSpec.Confidence.HEURISTIC))
        )
    }

    @Test
    fun aStoredRowThatNamesTheShowMayLeadIt() {
        val row = link("One Piece", SourceLinkSpec.Confidence.CONFIRMED)
        assertTrue(SourceLinkSpec.mayLead(row, listOf("One Piece", "ون بيس")))
    }

    @Test
    fun aStoredRowThatNamesNoneOfTheShowsNamesMayNotLeadIt() {
        // This is the Frieren bug's shape: a row stored under one show, read back for another.
        val row = link("Sousou no Frieren", SourceLinkSpec.Confidence.CONFIRMED)
        assertFalse(SourceLinkSpec.mayLead(row, listOf("One Piece", "ون بيس")))
    }

    @Test
    fun anArabicNameBesideTheLatinOneStillAgrees() {
        val row = link("ون بيس One Piece", SourceLinkSpec.Confidence.CONFIRMED)
        assertTrue(SourceLinkSpec.mayLead(row, listOf("One Piece")))
    }

    @Test
    fun aSequelsStoredRowDoesNotLeadTheFirstSeason() {
        // The name contains the show's name, and that is not enough: the season is part of the
        // identity, and a row that leads on the name alone serves the sequel's rows.
        val sequel = link("Sousou no Frieren 2nd Season", SourceLinkSpec.Confidence.CONFIRMED)
        assertFalse(SourceLinkSpec.mayLead(sequel, listOf("Sousou no Frieren")))
        assertTrue(SourceLinkSpec.mayLead(sequel, listOf("Sousou no Frieren 2nd Season")))
    }
}
