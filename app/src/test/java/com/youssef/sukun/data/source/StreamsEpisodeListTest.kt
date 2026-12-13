package com.youssef.sukun.data.source

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The episode rows must come from the same walk that plays them: the first source in the
 * chain that knows the title and answers with episodes. If this drifts, the details screen
 * lists rows that cannot play, which is the bug he reported from the other side.
 */
class StreamsEpisodeListTest {

    private fun show(title: String) =
        SourceShow(id = title, title = title, cover = "", episodes = 1, year = 0)

    private class FakeSource(
        sourceId: String,
        private val shows: List<SourceShow>,
        private val episodes: List<SourceEpisode> = emptyList(),
        private val blowsUp: Boolean = false
    ) : StreamSource {
        override val id: String = sourceId
        override val label: String = sourceId
        override val browserOnly: Boolean = false
        override val homeUrl: String = "https://example.test/"
        override suspend fun catalogue(): List<SourceShow> {
            if (blowsUp) throw IllegalStateException("boom")
            return shows
        }
        override suspend fun episodes(show: SourceShow): List<SourceEpisode> = episodes
        override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? = null
        override fun searchUrl(query: String): String = homeUrl
        override fun isStreamFrame(url: String): Boolean = false
        override suspend fun resolve(embedUrl: String): String? = null
    }

    private fun rows(count: Int) = (1..count).map {
        SourceEpisode(number = it, title = "الحلقة $it", key = "https://example.test/ep/$it")
    }

    @Test
    fun theFirstSourceWithEpisodesWins() = runBlocking {
        val listing = Streams.episodeList(
            title = "Hoppers",
            chain = listOf(
                FakeSource("empty", listOf(show("Hoppers")), episodes = emptyList()),
                // The walk is a race now, so only one source may answer with rows here: two
                // would make the assertion depend on which one finished first.
                FakeSource("has-them", listOf(show("Hoppers")), episodes = rows(5))
            )
        )
        assertEquals("has-them", listing?.sourceId)
        assertEquals(5, listing?.episodes?.size)
        assertEquals(listOf(1, 2, 3, 4, 5), listing?.episodes?.map { it.number })
    }

    @Test
    fun aSourceThatThrowsDoesNotStopTheWalk() = runBlocking {
        val listing = Streams.episodeList(
            title = "Hoppers",
            chain = listOf(
                FakeSource("broken", emptyList(), blowsUp = true),
                FakeSource("has-them", listOf(show("Hoppers")), episodes = rows(2))
            )
        )
        assertEquals("has-them", listing?.sourceId)
    }

    @Test
    fun aChainWithNoEpisodesReturnsNothingRatherThanAnEmptyList() = runBlocking {
        val listing = Streams.episodeList(
            title = "Nothing Here",
            chain = listOf(
                FakeSource("empty", listOf(show("Something Else")), episodes = rows(3)),
                FakeSource("also-empty", listOf(show("Nothing Here")), episodes = emptyList())
            )
        )
        assertNull(listing)
    }

    @Test
    fun rowsAreSortedByEpisodeNumber() = runBlocking {
        val scrambled = listOf(
            SourceEpisode(number = 3, title = "الحلقة 3", key = "c"),
            SourceEpisode(number = 1, title = "الحلقة 1", key = "a"),
            SourceEpisode(number = 2, title = "الحلقة 2", key = "b")
        )
        val listing = Streams.episodeList(
            title = "Hoppers",
            chain = listOf(FakeSource("has-them", listOf(show("Hoppers")), episodes = scrambled))
        )
        assertEquals(listOf(1, 2, 3), listing?.episodes?.map { it.number })
    }

    @Test
    fun anyNameWeHoldForTheShowCanMatchTheSource() = runBlocking {
        // AniList calls it "Attack on Titan"; the Arabic source lists the Arabic name.
        val listing = Streams.episodeList(
            titles = listOf("Attack on Titan", "هجوم العمالقة"),
            chain = listOf(
                FakeSource(
                    "arabic-only",
                    listOf(show("انمي هجوم العمالقة مترجمة")),
                    episodes = rows(25)
                )
            )
        )
        assertEquals("arabic-only", listing?.sourceId)
        assertEquals(25, listing?.episodes?.size)
    }

    @Test
    fun anExactNameBeatsALongerTitleThatOnlyContainsIt() {
        // Both titles contain the name; the show itself is the one without the season.
        val picked = Streams.pick(
            catalogue = listOf(
                show("Naruto Shippuden"),
                show("Naruto"),
                show("Naruto the Movie")
            ),
            titles = listOf("Naruto")
        )
        assertEquals("Naruto", picked?.title)
    }

    @Test
    fun aSourceWithNothingSimilarIsNotMatchedAtAll() = runBlocking {
        val listing = Streams.episodeList(
            titles = listOf("Hoppers"),
            chain = listOf(
                FakeSource("other", listOf(show("Something Else")), episodes = rows(4))
            )
        )
        assertNull(listing)
    }

    @Test
    fun aSeasonNeverAnswersForAnotherSeason() = runBlocking {
        // "Bleach" is a prefix of "Bleach الموسم 3", and that prefix is what handed a
        // season-1 screen the season-3 run.
        val listing = Streams.episodeList(
            titles = listOf("Bleach"),
            chain = listOf(
                FakeSource("s3", listOf(show("انمي Bleach الموسم 3")), episodes = rows(14))
            )
        )
        assertNull(listing)
    }

    @Test
    fun aPartNeverAnswersForTheRunBeforeIt() = runBlocking {
        val listing = Streams.episodeList(
            titles = listOf("Yozakura-san Chi no Daisakusen"),
            chain = listOf(
                FakeSource(
                    "part2",
                    listOf(show("انمي Yozakura-san Chi no Daisakusen Part 2 الموسم 2")),
                    episodes = rows(21)
                )
            )
        )
        assertNull(listing)
    }

    @Test
    fun theSameSeasonDoesMatch() = runBlocking {
        val listing = Streams.episodeList(
            titles = listOf("Solo Leveling الموسم 2"),
            chain = listOf(
                FakeSource("s2", listOf(show("انمي Solo Leveling الموسم 2")), episodes = rows(13))
            )
        )
        assertEquals("s2", listing?.sourceId)
        assertEquals(13, listing?.episodes?.size)
    }

    @Test
    fun aLongerLatinTitleIsNotTheSameShow() = runBlocking {
        // A sequel is its own show, not a decorated version of this one.
        val listing = Streams.episodeList(
            titles = listOf("Naruto"),
            chain = listOf(
                FakeSource(
                    "boruto",
                    listOf(show("Boruto: Naruto Next Generations")),
                    episodes = rows(9)
                )
            )
        )
        assertNull(listing)
    }

    @Test
    fun anArabicLocalisationBesideTheLatinNameIsStillTheSameShow() = runBlocking {
        val listing = Streams.episodeList(
            titles = listOf("Detective Conan"),
            chain = listOf(
                FakeSource(
                    "arabic",
                    listOf(show("المحقق كونان Detective Conan")),
                    episodes = rows(4)
                )
            )
        )
        assertEquals("arabic", listing?.sourceId)
    }

    @Test
    fun theIdentityKeepsTheSeasonAndDropsTheDecorations() {
        assertEquals(Streams.Identity("solo leveling", 2), Streams.identity("انمي Solo Leveling الموسم 2 مترجمة اون لاين"))
        assertEquals(Streams.Identity("bleach", 3), Streams.identity("انمي Bleach الموسم 3 الحلقة 14 والأخيرة مترجمة اون لاين"))
        // An explicit first season is the same run as no marker at all.
        assertEquals(Streams.identity("Attack on Titan"), Streams.identity("Attack on Titan الموسم 1"))
        assertEquals(Streams.identity("Attack on Titan").season, 0)
    }

    @Test
    fun aBareTrailingNumberIsTheSeasonAniListMeans() {
        // AniList calls it "Boku no Hero Academia 2"; the source writes "الموسم 2".
        assertEquals(Streams.Identity("boku no hero academia", 2), Streams.identity("Boku no Hero Academia 2"))
        // A number that is part of the name is not a season.
        assertEquals(Streams.identity("Mob Psycho 100").season, 0)
        assertEquals(Streams.identity("Gundam 00").season, 0)
    }

    @Test
    fun aSequelNumberedByAniListMatchesTheSourcesSeason() = runBlocking {
        val listing = Streams.episodeList(
            titles = listOf("Boku no Hero Academia 2"),
            chain = listOf(
                FakeSource(
                    "season-two",
                    listOf(show("انمي Boku no Hero Academia الموسم 2")),
                    episodes = rows(25)
                )
            )
        )
        assertEquals("season-two", listing?.sourceId)
        assertEquals(25, listing?.episodes?.size)
    }
}
