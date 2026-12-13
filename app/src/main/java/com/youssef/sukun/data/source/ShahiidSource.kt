package com.youssef.sukun.data.source

import com.youssef.sukun.data.net.BrowserFetch
import com.youssef.sukun.data.net.Fetch
import com.youssef.sukun.data.net.NetLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit

/**
 * shahiid-anime.net.
 *
 * It answers a plain mobile client with no challenge, so it is read directly and the
 * browser is only its fallback. Two facts about its shape decide the code:
 *
 * A show page carries no episode list at all. The episodes live in the site's own archive,
 * one post per episode at /episodes/<season-slug>-ep-NN/, so the list is built by walking
 * that archive and keeping the posts whose slug belongs to this show's season. The number
 * is the NN in the slug and never the position of a row: a post without a number is skipped
 * rather than guessed at.
 *
 * An episode page carries its servers as bare ids, and the player is injected by script.
 * The one address that is in the page itself is the iframe it loads, so the player is read
 * in the browser with its JavaScript running, and the media address is taken from the page
 * that iframe turns out to be.
 */
object ShahiidSource : StreamSource {

    override val id: String = "shahiid"
    override val label: String = "شاهد انمي"
    override val browserOnly: Boolean = false

    override val homeUrl: String = BASE
    override fun searchUrl(query: String): String = "$BASE/?s=" + android.net.Uri.encode(query)
    override fun isStreamFrame(url: String): Boolean = false
    override suspend fun resolve(embedUrl: String): String? = null

    private const val BASE = "https://shahiid-anime.net"

    /**
     * How far into the episode archive a scan goes. The archive is deep (page 40 still
     * answers with episodes), so an older show is reachable, just further down.
     */
    private const val ARCHIVE_PAGES = 40

    /** How far into the show listing a scan goes. The listing is short: it 404s by page 8. */
    private const val CATALOGUE_PAGES = 40

    private val client = OkHttpClient.Builder().dns(com.youssef.sukun.data.net.DohDns)
        .callTimeout(20, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private var catalogueCache: List<SourceShow>? = null
    private var catalogueAt = 0L

    override suspend fun catalogue(): List<SourceShow> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        catalogueCache?.let { if (now - catalogueAt < 10 * 60 * 1000) return@withContext it }
        val shows = ArrayList<SourceShow>()
        for (page in 1..CATALOGUE_PAGES) {
            val url = if (page == 1) "$BASE/anime/" else "$BASE/anime/page/$page/"
            val body = get(url) ?: break
            val parsed = parseShows(body)
            // Past the last page the site answers 404 and this stops; an empty page stops it
            // too, so the walk can never run away.
            if (parsed.isEmpty()) break
            shows.addAll(parsed)
        }
        val distinct = shows.distinctBy { it.id }
        if (distinct.isNotEmpty()) {
            catalogueCache = distinct
            catalogueAt = now
        }
        NetLog.note("shahiid: catalogue " + distinct.size)
        distinct
    }

    override suspend fun episodes(show: SourceShow): List<SourceEpisode> = withContext(Dispatchers.IO) {
        val prefix = show.id + "-ep-"
        val expected = show.episodes.takeIf { it > 0 } ?: Int.MAX_VALUE
        val rows = LinkedHashMap<Int, SourceEpisode>()
        for (page in 1..ARCHIVE_PAGES) {
            val url = if (page == 1) "$BASE/episodes/" else "$BASE/episodes/page/$page/"
            val body = get(url) ?: break
            var seenHere = 0
            for ((slug, href) in parseEpisodeLinks(body)) {
                if (!slug.startsWith(prefix)) continue
                seenHere++
                val number = EPISODE_NUMBER.find(slug)?.groupValues?.get(1)?.toIntOrNull() ?: continue
                rows.putIfAbsent(number, SourceEpisode(number, "الحلقة $number", href))
            }
            if (rows.size >= expected) break
            // Past the newest pages the archive stops carrying this season; no point walking
            // the whole site for it.
            if (seenHere == 0 && page > 1) break
        }
        val list = rows.values.sortedBy { it.number }
        NetLog.note("shahiid: " + (if (list.isEmpty()) "no list" else list.size.toString() + " rows"))
        list
    }

    override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? =
        withContext(Dispatchers.IO) {
            val page = get(episode.key) ?: browserHtml(episode.key) ?: return@withContext null
            val frames = FRAME.findAll(page)
                .map { it.groupValues[1] }
                .map { if (it.startsWith("//")) "https:$it" else it }
                .distinct()
                .toList()
            for (frame in frames) {
                // The player inside the frame is scripted, so it is read with its
                // JavaScript running rather than from its markup.
                val body = browserHtml(frame) ?: continue
                val media = MEDIA.find(body)?.groupValues?.get(1)?.replace("\\/", "/") ?: continue
                val host = runCatching { java.net.URI(media).host }.getOrNull().orEmpty()
                NetLog.note("shahiid: play via " + host)
                return@withContext SourceStream(media, hls = media.contains(".m3u8"), quality = "")
            }
            NetLog.note("shahiid: play failed")
            null
        }

    /** The site's own poster blocks: a slug, a cover and the title under it. */
    internal fun parseShows(body: String): List<SourceShow> {
        val document = runCatching { Jsoup.parse(body, BASE) }.getOrNull() ?: return emptyList()
        val shows = ArrayList<SourceShow>()
        for (block in document.select("div.one-poster")) {
            val link = block.selectFirst("h2 a[href*='/anime/']")
                ?: block.selectFirst("a[href*='/anime/']")
                ?: continue
            val href = link.absUrl("href")
            val slug = href.substringAfter("/anime/").trimEnd('/')
            if (slug.isEmpty() || slug.contains("page")) continue
            val title = link.text().ifBlank { block.selectFirst("img")?.attr("alt").orEmpty() }
            if (title.isBlank()) continue
            val cover = block.selectFirst("img")?.absUrl("src").orEmpty()
            shows.add(SourceShow(id = slug, title = title, cover = cover, episodes = 0, year = 0))
        }
        return shows
    }

    /** Every episode post on an archive page: its slug and its address. */
    internal fun parseEpisodeLinks(body: String): List<Pair<String, String>> {
        val document = runCatching { Jsoup.parse(body, BASE) }.getOrNull() ?: return emptyList()
        return document.select("a[href*='/episodes/']")
            .mapNotNull { anchor ->
                val href = anchor.absUrl("href")
                if (href.isEmpty()) return@mapNotNull null
                val slug = href.substringAfter("/episodes/").trimEnd('/')
                if (slug.isEmpty() || slug.startsWith("page")) return@mapNotNull null
                slug to href
            }
            .distinctBy { it.second }
    }

    private suspend fun get(url: String): String? = Fetch.text(client, url, "shahiid")

    private suspend fun browserHtml(url: String): String? {
        val context = Sources.context ?: return null
        return runCatching { BrowserFetch.text(context, url, 25_000L) }.getOrNull()
    }

    private val EPISODE_NUMBER = Regex("""-ep-(\d+)""")
    private val FRAME = Regex("""<iframe[^>]+src=["']([^"']+)["']""")
    private val MEDIA = Regex("""(https?://[^"'\s\\]+\.(?:m3u8|mp4)[^"'\s\\]*)""")
}
