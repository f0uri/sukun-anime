package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * blkom's pages, as they were read from the live site.
 *
 * Every string here is a slice of a real page: a search result, an episode link, the player
 * frame, and the four `<source>` tags of one file. The two that matter most are the ones that
 * have cost us before: the search must not take the first result (the 1999 Hunter x Hunter
 * comes before the 2011 one), and an episode number must be read from the address, never from
 * a row's position.
 */
class BlkomParseTest {

    private val search = """
        <div class="content-inner">
          <div class="poster">
            <a href="https://blkom.com/anime/hunter-x-hunter">
              <img class="lazy" data-original="/uploads/61501/Hunter-x-Hunter-poster-11.jpg"
                   alt="Hunter x Hunter poster" src="/uploads/61501/Hunter-x-Hunter-poster-11.jpg">
            </a>
          </div>
          <div class="info">
            <div class="name"><a href="https://blkom.com/anime/hunter-x-hunter">Hunter x Hunter</a></div>
            <div class="overlay">
              <div class="genres">
                <a href="https://blkom.com/anime-list?genres=action"> أكشن </a> -
                <a href="https://blkom.com/anime-list?genres=shounen"> شونين </a>
              </div>
            </div>
          </div>
        </div>
        <div class="content-inner">
          <div class="info">
            <div class="name"><a href="https://blkom.com/anime/hunter-x-hunter-2011">Hunter x Hunter (2011)</a></div>
          </div>
        </div>
        <a href="https://blkom.com/anime/hunter-x-hunter">تفاصيل الأنمي</a>
    """.trimIndent()

    private val showPage = """
        <div class="nano-content episodes-links">
          <a href="https://blkom.com/watch/hunter-x-hunter/1">
            <span>الحلقة</span><span class="separator">:</span><span>1</span>
          </a>
          <a href="https://blkom.com/watch/hunter-x-hunter/2">
            <span>الحلقة</span><span class="separator">:</span><span>2</span>
          </a>
          <a href="https://blkom.com/watch/hunter-x-hunter/62">
            <span>الحلقة</span><span class="separator">:</span><span>62</span>
          </a>
          <a href="https://blkom.com/watch/gintama/187">الحلقة 187</a>
          <a href="https://blkom.com/watch/ao-ashi-season-2/8">الحلقة 8</a>
        </div>
    """.trimIndent()

    private val watchPage = """
        <div class="video embed-responsive embed-responsive-16by9 orange-red">
          <i class="fa fa-spinner fa-3x fa-spin text-white"></i>
          <iframe class="video" width="1920" height="1080"
            src="https://bkvideo.site/embedvideo/6429e23024241?s=eyJ0b2tlbiI6IjY3ZDhhMGNkIiwiZXhwaXJlcyI6MTc5NzIwNDAwNX0"
            frameborder="0" scrolling="no" allowfullscreen></iframe>
        </div>
        <iframe id="comment_body_ifr" class="tox-edit-area__iframe"></iframe>
    """.trimIndent()

    private val embedPage = """
        <video id="video" controls preload="none" poster="https://videos.bkvideo.site/videos/160/x/snapshot.jpg">
          <source src="https://videos.bkvideo.site/videos/160/6abd5c7dd80ea/360p.mp4?expires=1797232859&amp;token=vC6wgzOhX8iNKbiRtW71kA&amp;noip=yes" type="video/mp4" label="360p" res="360">
          <source src="https://videos.bkvideo.site/videos/160/6abd5c7dd80ea/480p.mp4?expires=1797232859&amp;token=DQbKJQBhOO4iuoo&amp;noip=yes" type="video/mp4" label="480p" res="480">
          <source src="https://videos.bkvideo.site/videos/160/6abd5c7dd80ea/720p.mp4?expires=1797232859&amp;token=W0kSa_Y4T_4tczY0qpa_0g&amp;noip=yes" type="video/mp4" label="720p" res="720">
          <source src="https://videos.bkvideo.site/videos/160/6abd5c7dd80ea/1080p.mp4?expires=1797232859&amp;token=E_ks_nZgyPgTDQqa_uxz0Q&amp;noip=yes" type="video/mp4" label="1080p" res="1080">
        </video>
    """.trimIndent()

    @Test
    fun theSearchPageGivesTheShowsOwnTitlesAndNotItsDecorations() {
        val candidates = BlkomSource.parseSearch(search)

        assertEquals(2, candidates.size)
        assertEquals("hunter-x-hunter", candidates[0].id)
        assertEquals("Hunter x Hunter", candidates[0].title)
        assertEquals("hunter-x-hunter-2011", candidates[1].id)
        assertEquals("Hunter x Hunter (2011)", candidates[1].title)
        assertTrue(
            "the details link is not a title",
            candidates.none { it.title == "تفاصيل الأنمي" }
        )
    }

    @Test
    fun theTwoHunterShowsAreNeverConfusedForEachOther() {
        val candidates = BlkomSource.parseSearch(search)

        val original = Streams.pick(candidates, listOf("Hunter x Hunter"))
        val remake = Streams.pick(candidates, listOf("Hunter x Hunter (2011)"))

        assertEquals("hunter-x-hunter", original?.id)
        assertEquals("hunter-x-hunter-2011", remake?.id)
    }

    @Test
    fun theSearchReadInTheBrowserIsParsedTheSameWay() {
        val payload = """
            [["https://blkom.com/anime/one-piece","One Piece"],
             ["https://blkom.com/anime/one-piece-film-red","One Piece Film: Red"]]
        """.trimIndent()

        val candidates = BlkomSource.parseSearch(payload)

        assertEquals(2, candidates.size)
        assertEquals("one-piece", candidates[0].id)
        assertEquals("One Piece Film: Red", candidates[1].title)
    }

    @Test
    fun onlyThisShowsEpisodesBecomeRowsAndTheNumberComesFromTheAddress() {
        val rows = BlkomSource.parseRows(showPage, "hunter-x-hunter")

        assertEquals(listOf(1, 2, 62), rows.map { it.number })
        assertEquals("62", rows.last().key)
        assertTrue(
            "another show's episodes were listed here",
            rows.none { it.key.contains("gintama") }
        )
    }

    @Test
    fun thePlayerFrameIsTakenWithItsTokenBecauseWithoutItTheEmbedAnswers404() {
        val embed = BlkomSource.parseEmbed(watchPage)

        assertEquals(
            "https://bkvideo.site/embedvideo/6429e23024241?s=eyJ0b2tlbiI6IjY3ZDhhMGNkIiwiZXhwaXJlcyI6MTc5NzIwNDAwNX0",
            embed
        )
        assertNull(BlkomSource.parseEmbed("<iframe id=\"comment_body_ifr\"></iframe>"))
    }

    @Test
    fun theBestQualityOfOneFileIsTheAddressThePlayerGets() {
        val sources = BlkomSource.parseSources(embedPage)

        assertEquals(4, sources.size)
        val best = sources.maxByOrNull { it.first }
        assertEquals(1080, best?.first)
        assertEquals(
            "https://videos.bkvideo.site/videos/160/6abd5c7dd80ea/1080p.mp4" +
                "?expires=1797232859&token=E_ks_nZgyPgTDQqa_uxz0Q&noip=yes",
            best?.second
        )
    }

    @Test
    fun aPlayerPageThatListsNoSourceIsNotAPlayableAddress() {
        assertTrue(BlkomSource.parseSources("<video id=\"video\"></video>").isEmpty())
        assertTrue(BlkomSource.parseSources(null).isEmpty())
    }

    @Test
    fun aChallengePageIsNeverReadAsAList() {
        assertTrue(
            BlkomSource.looksChallenged(
                "<html><head><title>Just a moment...</title></head></html>"
            )
        )
        assertTrue(!BlkomSource.looksChallenged(search))
    }
}
