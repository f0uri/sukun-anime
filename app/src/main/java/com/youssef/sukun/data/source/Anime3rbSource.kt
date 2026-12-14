package com.youssef.sukun.data.source

import com.youssef.sukun.data.net.BrowserFetch
import com.youssef.sukun.data.net.Clearance
import com.youssef.sukun.data.net.DohDns
import com.youssef.sukun.data.net.Fetch
import com.youssef.sukun.data.net.NetLog
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * anime3rb.com, the Arabic catalogue with a machine-readable API.
 *
 * Its API is behind the same kind of challenge witanime has, so the JSON is read in the browser
 * and a challenge is reported as one. The stream side is open: the player page on
 * video.vid3rb.com answers a plain client with no cookies and no referer, and it carries the
 * mp4 addresses, so only the catalogue costs a browser pass.
 *
 * What this source adds is not another list: every search hit carries the site's own
 * alternative names, which is the thing our matcher has never had.
 */
object Anime3rbSource : StreamSource {

    override val id: String = "anime3rb"
    override val label: String = "Anime3rb"

    /**
     * The catalogue is challenged for a plain client, so it is read in the browser view. The
     * stream host is not, and it is read with a plain request.
     */
    override val browserOnly: Boolean = true

    override val homeUrl: String = "https://anime3rb.com/"

    override fun searchUrl(query: String): String = BASE + "/search?q=" + encode(query)

    @Volatile
    override var lastDecline: String? = null

    private const val BASE = "https://anime3rb.com"
    private const val PLAYER_HOST = "https://video.vid3rb.com"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0.0.0 Mobile Safari/537.36"

    /** The open host, read plainly: it answers without cookies, referer or a browser. */
    private val client = OkHttpClient.Builder().dns(DohDns)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private fun encode(value: String): String =
        runCatching { java.net.URLEncoder.encode(value, "UTF-8") }.getOrDefault(value)

    private fun declineOf(answer: Clearance.Outcome?): String? = when (answer) {
        null -> "failed"
        is Clearance.Outcome.Loaded -> null
        is Clearance.Outcome.Challenged -> "challenged"
        Clearance.Outcome.Empty -> "empty"
        Clearance.Outcome.TimedOut -> "timeout"
        is Clearance.Outcome.Failed -> "failed"
    }

    /**
     * One JSON read from the API, in the browser because the API is challenged.
     *
     * The body is logged when it is not JSON: an API that changes shape must say so in
     * Diagnostics rather than look like a source with no shows.
     */
    private suspend fun api(path: String): String? {
        val context = Sources.context ?: run {
            lastDecline = "failed"
            return null
        }
        val url = BASE + path
        val answer = runCatching {
            BrowserFetch.outcome(
                context,
                url,
                "(function(){try{return document.body?document.body.innerText:''}catch(e){return ''}})()",
                25_000L
            )
        }.getOrNull()
        val decline = declineOf(answer)
        lastDecline = decline
        if (decline != null) {
            NetLog.note("anime3rb: " + decline + " for " + path)
            return null
        }
        val body = (answer as? Clearance.Outcome.Loaded)?.body
        if (body.isNullOrBlank()) {
            lastDecline = "empty"
            return null
        }
        if (!body.trimStart().startsWith("{")) {
            NetLog.note("anime3rb: not JSON at " + path + ": " + body.take(120).replace('\n', ' '))
            lastDecline = "failed"
            return null
        }
        lastDecline = null
        return body
    }

    /** One search hit: the site's name, its own alternative names, and how to open it. */
    internal data class Hit(
        val slug: String,
        val name: String,
        val alternativeNames: List<String>,
        val episodes: Int
    )

    /**
     * No catalogue is listed: the API is searched per title, which is what [showFor] does.
     *
     * A full catalogue would mean 6,476 titles behind a challenge, and the browse screen does
     * not need this source to fill a grid.
     */
    override suspend fun catalogue(): List<SourceShow> = emptyList()

    /**
     * The hits a search answers with.
     *
     * `alternative_names` is read whatever shape it arrives in - a list, a comma separated
     * string, or one name - because that field is the reason this source is here.
     */
    internal fun parseSearch(body: String?): List<Hit> {
        val json = runCatching { JSONObject(body.orEmpty()) }.getOrNull() ?: return emptyList()
        val data = json.optJSONArray("data") ?: json.optJSONArray("results") ?: return emptyList()
        val hits = ArrayList<Hit>(data.length())
        for (position in 0 until data.length()) {
            val item = data.optJSONObject(position) ?: continue
            val slug = item.optString("slug")
            val name = item.optString("name").ifEmpty { item.optString("title") }
            if (slug.isEmpty() || name.isEmpty()) continue
            hits.add(
                Hit(
                    slug = slug,
                    name = name,
                    alternativeNames = namesOf(item),
                    episodes = item.optInt("total_videos_count", item.optInt("episodes", 0))
                )
            )
        }
        return hits
    }

    private fun namesOf(item: JSONObject): List<String> {
        val out = ArrayList<String>()
        val array = item.optJSONArray("alternative_names")
        if (array != null) {
            for (position in 0 until array.length()) {
                val value = array.optString(position).trim()
                if (value.isNotEmpty()) out.add(value)
            }
            return out
        }
        val text = item.optString("alternative_names").trim()
        if (text.isNotEmpty()) {
            text.split(',', '|', '/').map { it.trim() }.filter { it.isNotEmpty() }.forEach { out.add(it) }
        }
        return out
    }

    /**
     * The show for these names, chosen by the site's own names and alternative names.
     *
     * A hit is only taken when one of its names is one of ours: the first hit on a search page
     * is how Frieren became the show for everything else.
     */
    override suspend fun showFor(titles: List<String>): SourceShow? {
        val wanted = titles.map { it.trim() }.filter { it.isNotEmpty() }
        if (wanted.isEmpty()) return null
        var best: Hit? = null
        var bestScore = -1
        for (title in wanted) {
            val body = api("/api/v1/search?q=" + encode(title)) ?: continue
            for (hit in parseSearch(body)) {
                val score = scoreOf(hit, wanted)
                if (score > bestScore) {
                    best = hit
                    bestScore = score
                }
            }
            if (bestScore >= 2) break
        }
        val chosen = best ?: return null
        if (bestScore <= 0) return null
        NetLog.note("anime3rb: " + chosen.slug + " scored " + bestScore + " for " + wanted.first().take(60))
        return SourceShow(
            id = chosen.slug,
            title = chosen.name,
            cover = "",
            episodes = chosen.episodes,
            year = 0,
            categories = chosen.alternativeNames
        )
    }

    /**
     * How well a hit answers our names: 2 when the site's own name is one of ours, 1 when one of
     * its alternative names is, 0 when none is. Never a fuzzy match on a different show.
     */
    internal fun scoreOf(hit: Hit, titles: List<String>): Int {
        for (title in titles) {
            if (sameName(title, hit.name)) return 2
        }
        for (alternative in hit.alternativeNames) {
            for (title in titles) {
                if (sameName(title, alternative)) return 1
            }
        }
        return 0
    }

    private fun sameName(one: String, other: String): Boolean {
        val a = Catalogue.normalised(one)
        val b = Catalogue.normalised(other)
        if (a.length < 3 || b.length < 3) return false
        return a == b || a.contains(b) || b.contains(a)
    }

    /** The episode rows of a title, each keyed by the page that carries its player address. */
    override suspend fun episodes(show: SourceShow): List<SourceEpisode> {
        val body = api("/api/v1/titles/" + encode(show.id)) ?: return emptyList()
        return parseEpisodes(body)
    }

    internal fun parseEpisodes(body: String?): List<SourceEpisode> {
        val json = runCatching { JSONObject(body.orEmpty()) }.getOrNull() ?: return emptyList()
        val data = json.optJSONObject("data") ?: return emptyList()
        val episodes = data.optJSONArray("episodes") ?: return emptyList()
        val rows = ArrayList<SourceEpisode>(episodes.length())
        for (position in 0 until episodes.length()) {
            val item = episodes.optJSONObject(position) ?: continue
            val number = item.optInt("number", 0)
            val page = item.optString("web_url")
            if (number <= 0 || page.isEmpty()) continue
            val label = item.optString("label").ifEmpty { "الحلقة " + number }
            rows.add(SourceEpisode(number = number, title = label, key = page))
        }
        return rows.sortedBy { it.number }
    }

    /**
     * The player address of one episode, read from the episode page every time.
     *
     * It is signed and expires, so it is never stored: a cached address is a 410 the next day.
     */
    override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? {
        val context = Sources.context ?: return null
        val answer = runCatching {
            BrowserFetch.outcome(
                context,
                episode.key,
                "(function(){try{return document.documentElement.innerHTML}catch(e){return ''}})()",
                25_000L
            )
        }.getOrNull()
        val decline = declineOf(answer)
        if (decline != null) {
            lastDecline = decline
            NetLog.note("anime3rb: " + decline + " on the episode page")
            return null
        }
        val html = (answer as? Clearance.Outcome.Loaded)?.body
        val playerUrl = parsePlayerUrl(html)
        if (playerUrl.isNullOrBlank()) {
            lastDecline = "changed"
            NetLog.note("anime3rb: no player address on the episode page")
            return null
        }
        val player = Fetch.text(client, playerUrl, "anime3rb player")
        val chosen = bestSource(player)
        if (chosen == null) {
            lastDecline = "changed"
            NetLog.note("anime3rb: the player page carried no usable source")
            return null
        }
        lastDecline = null
        return SourceStream(url = chosen.first, hls = false, quality = chosen.second)
    }

    /**
     * The player address inside the episode page.
     *
     * It sits in the Livewire snapshot as escaped JSON, so the page is unescaped first and the
     * key read from it; a plain address is the fallback, because either way it is the same URL.
     */
    internal fun parsePlayerUrl(html: String?): String? {
        if (html.isNullOrBlank()) return null
        val unescaped = html
            .replace("&quot;", "\"")
            .replace("&#34;", "\"")
            .replace("&amp;", "&")
            .replace("\\/", "/")
        Regex(""""video_url"\s*:\s*"([^"]+)"""").find(unescaped)?.groupValues?.get(1)
            ?.takeIf { it.startsWith("http") }
            ?.let { return it }
        return Regex("""(https://video\.vid3rb\.com/player/[^\s"'\\<>]+)""")
            .find(unescaped)?.groupValues?.get(1)
    }

    /**
     * The best playable address on a player page: the highest quality whose `src` is not empty.
     *
     * The 1080p Premium entry ships an empty `src`, which is why an empty one is skipped rather
     * than trusted for being first.
     */
    internal fun bestSource(playerHtml: String?): Pair<String, String>? {
        if (playerHtml.isNullOrBlank()) return null
        val match = Regex("""var\s+video_sources\s*=\s*(\[.*?])""", RegexOption.DOT_MATCHES_ALL)
            .find(playerHtml) ?: return null
        val array = runCatching { JSONArray(match.groupValues[1]) }.getOrNull() ?: return null
        var best: Pair<String, String>? = null
        var bestQuality = -1
        for (position in 0 until array.length()) {
            val item = array.optJSONObject(position) ?: continue
            val src = item.optString("src").trim()
            if (src.isEmpty() || !src.startsWith("http")) continue
            val label = item.optString("label").ifEmpty { item.optString("quality") }
            val quality = Regex("""(\d{3,4})""").find(label)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            if (quality > bestQuality) {
                bestQuality = quality
                best = src to label
            }
        }
        return best
    }
}
