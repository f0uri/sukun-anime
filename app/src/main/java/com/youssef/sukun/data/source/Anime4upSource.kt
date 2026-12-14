package com.youssef.sukun.data.source

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.youssef.sukun.data.net.Fetch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * anime4up.xyz. Its pages are rendered in the browser, so the JSON behind them is what the
 * app reads. The search index lists one entry per episode, so the catalogue groups those by
 * title and the episode's own id is what fetches its mirrors.
 *
 * MEGA is skipped: its key lives in the URL fragment and there is no plain media address
 * behind it. vidmoly is the mirror that answers with a playlist, and the playlist host is
 * parsed out of the embed page every time because its token expires in twelve hours.
 */
object Anime4upSource : StreamSource {

    override val id: String = "anime4up"
    override val label: String = "Anime4Up"
    override val browserOnly: Boolean = false

    /** Why the last tap did not produce a stream, in one word, or null when it did. */
    @Volatile
    override var lastDecline: String? = null

    override val homeUrl: String = ""
    override fun searchUrl(query: String): String = ""
    override fun isStreamFrame(url: String): Boolean = false
    override suspend fun resolve(embedUrl: String): String? = null

    private const val BASE = "https://anime4up.xyz"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0.0.0 Mobile Safari/537.36"

    private val client = OkHttpClient.Builder().dns(com.youssef.sukun.data.net.DohDns)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    /** The index is 752 KB, so it is read once and kept; the entry ids never change. */
    private var index: List<Entry>? = null
    private var indexAt = 0L

    /** One detail fetch per show per session: the list is what the rows are drawn from. */
    private val episodeCache = HashMap<String, List<SourceEpisode>>()

    private class Entry(
        val id: String,
        val title: String,
        val poster: String,
        val episode: Int
    )

    override suspend fun catalogue(): List<SourceShow> = withContext(Dispatchers.IO) {
        val entries = index()
        entries
            .groupBy { it.title }
            .map { (title, group) ->
                // The id is the newest episode's own post id: its detail page carries the
                // show's whole episode list, which is where the rows come from.
                SourceShow(
                    id = group.first().id,
                    title = title,
                    cover = group.first().poster,
                    episodes = group.size,
                    year = 0
                )
            }
            .sortedByDescending { it.episodes }
    }

    /**
     * A show's episodes.
     *
     * The search index is a feed of the newest post of each show, one entry per title, so
     * reading episodes out of it gave every show a single episode. The episode post's own
     * detail carries the whole list: the newest episode with the number, the title and the
     * id of each earlier one. That list is what this returns, each row keyed by the
     * episode's own id, which is what its mirrors are fetched with.
     */
    override suspend fun episodes(show: SourceShow): List<SourceEpisode> = withContext(Dispatchers.IO) {
        episodeCache[show.id]?.let { return@withContext it }
        val entry = index().firstOrNull { it.id == show.id }
        val detail = entry?.let { get("$BASE/data/details/${it.id}.json") }
        val listed = detail?.let { parseEpisodes(it) }
        val rows = listed ?: entry?.let {
            listOf(SourceEpisode(number = it.episode, title = "الحلقة ${it.episode}", key = it.id))
        } ?: emptyList()
        if (rows.isNotEmpty()) episodeCache[show.id] = rows
        rows
    }

    /** One newest-episode post: what the home screen's latest rail shows and plays. */
    data class LatestEpisode(
        val title: String,
        val episode: Int,
        val poster: String,
        val postId: String
    )

    /**
     * The newest episode posts, in the order the site publishes them.
     *
     * The index is the site's own feed of newest episodes, one post per episode with the
     * post's own number, which is exactly what "latest episodes" means here. Nothing is
     * sorted by us: the feed's order is the publication order.
     */
    suspend fun latest(limit: Int = 12): List<LatestEpisode> = withContext(Dispatchers.IO) {
        index()
            .mapNotNull { entry ->
                if (entry.episode <= 0) null
                else LatestEpisode(entry.title, entry.episode, entry.poster, entry.id)
            }
            .take(limit)
    }

    /** The detail page's own episode list. Null when it carries none this app can use. */
    internal fun parseEpisodes(detail: String): List<SourceEpisode>? {
        val json = runCatching { JSONObject(detail) }.getOrNull() ?: return null
        val array = json.optJSONArray("episodes") ?: return null
        val rows = ArrayList<SourceEpisode>(array.length())
        for (position in 0 until array.length()) {
            val item = array.optJSONObject(position) ?: continue
            val key = item.optString("id")
            if (key.isEmpty()) continue
            val number = item.optInt("number", 0)
            if (number <= 0) continue
            rows.add(SourceEpisode(number = number, title = "الحلقة $number", key = key))
        }
        return rows.ifEmpty { null }
    }

    override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? =
        withContext(Dispatchers.IO) {
            // The details endpoint is the SHOW's: data/details/<showId>.json carries every
            // episode with its own watch_servers. Asking it with an episode id answers 404,
            // which is why every anime4up tap used to fail even though the page has a player.
            val detail = get("$BASE/data/details/${show.id}.json") ?: return@withContext null
            val servers = serversFor(detail, episode.key, episode.number)
            // Then mp4upload, the one host that reliably hands over a direct file, ordered
            // ahead of the rest. Some of its pages say the video was removed; that is its own
            // answer, not a failure to hide, so it is logged and the loop moves on.
            for (mirror in servers) {
                val host = mirror.optString("host")
                if (host.contains("mega", ignoreCase = true)) continue
                if (!host.contains("mp4upload", ignoreCase = true)) continue
                val embed = mirror.optString("embed_url")
                if (embed.isEmpty()) continue
                val body = get(embed) ?: continue
                if (body.contains("removed", ignoreCase = true) ||
                    body.contains("deleted", ignoreCase = true)
                ) {
                    com.youssef.sukun.data.net.NetLog.note("anime4up mp4upload: file removed")
                    continue
                }
                val file = Regex("""https?://[^"'\s]+\.(?:mp4|m3u8)[^"'\s]*""")
                    .find(body)?.value?.replace("\\/", "/")
                if (!file.isNullOrBlank()) {
                    return@withContext SourceStream(
                        file,
                        hls = file.contains(".m3u8"),
                        quality = ""
                    )
                }
            }
            // Then the rest of the source's own servers.
            for (mirror in servers) {
                val host = mirror.optString("host")
                if (host.contains("mega", ignoreCase = true)) continue
                if (host.contains("mp4upload", ignoreCase = true)) continue
                val embed = mirror.optString("embed_url")
                if (embed.isEmpty()) continue
                val playlist = playlistFrom(embed) ?: continue
                return@withContext SourceStream(playlist, hls = true, quality = masterQuality(playlist))
            }
            // megamax last: it is the fastest path and for some episodes the only server listed at
            // all, but its streams carry no Arabic subtitles (verified: a single 1080p variant,
            // no EXT-X-MEDIA subtitle rendition, and no Arabic text in the frames), which for
            // his audience is a broken episode. The subtitled sources are asked first.
            var megamaxOffered = false
            var megamaxFailed = false
            for (mirror in servers) {
                val host = mirror.optString("host")
                if (!host.contains("mega", ignoreCase = true)) continue
                val embed = mirror.optString("embed_url")
                if (embed.isEmpty()) continue
                megamaxOffered = true
                when (val answer = com.youssef.sukun.data.net.MegamaxResolver.resolve(embed)) {
                    is com.youssef.sukun.data.net.MegamaxResolver.Result.Play ->
                        return@withContext SourceStream(answer.url, hls = true, quality = answer.quality)
                    is com.youssef.sukun.data.net.MegamaxResolver.Result.NoStream ->
                        // The file exists but has only external mirrors: move on quietly.
                        com.youssef.sukun.data.net.NetLog.note("anime4up megamax: no native stream")
                    com.youssef.sukun.data.net.MegamaxResolver.Result.Changed -> {
                        // The player family redeployed. This is the one worth a warning, and
                        // the one the screen can name.
                        megamaxFailed = true
                        lastDecline = "changed"
                        com.youssef.sukun.data.net.NetLog.note("anime4up megamax: family changed")
                    }
                    is com.youssef.sukun.data.net.MegamaxResolver.Result.Failed -> {
                        megamaxFailed = true
                        lastDecline = "failed"
                        com.youssef.sukun.data.net.NetLog.note("anime4up megamax: failed")
                    }
                }
            }
            // Two different states, and they must not read the same: a page that lists no
            // megamax server at all is simply a page for another source, while a megamax that
            // would not resolve is the family changing under us.
            if (!megamaxOffered) {
                com.youssef.sukun.data.net.NetLog.note("anime4up: no megamax server on this page")
            } else if (!megamaxFailed) {
                com.youssef.sukun.data.net.NetLog.note("anime4up: megamax offered, no stream")
            }
            null
        }

    /**
     * The watch servers of one episode inside a show's details, matched by the episode's own id
     * and then, if that changed upstream, by its number.
     */
    internal fun serversFor(detail: String, episodeKey: String, number: Int): List<JSONObject> {
        val json = runCatching { JSONObject(detail) }.getOrNull() ?: return emptyList()
        val episodes = json.optJSONArray("episodes") ?: return emptyList()
        var match: JSONObject? = null
        for (index in 0 until episodes.length()) {
            val item = episodes.optJSONObject(index) ?: continue
            if (item.optString("id") == episodeKey) {
                match = item
                break
            }
            if (match == null && number > 0 && item.optInt("number", 0) == number) match = item
        }
        val found = match ?: return emptyList()
        val list = found.optJSONArray("watch_servers") ?: return emptyList()
        val servers = ArrayList<JSONObject>(list.length())
        for (position in 0 until list.length()) {
            list.optJSONObject(position)?.let { servers.add(it) }
        }
        return servers
    }

    private suspend fun index(): List<Entry> {
        val now = System.currentTimeMillis()
        index?.let { if (now - indexAt < 10 * 60 * 1000) return it }
        val body = get("$BASE/data/search_index.json") ?: return index.orEmpty()
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return index.orEmpty()
        val items: JSONArray = json.optJSONArray("items") ?: return index.orEmpty()
        val entries = ArrayList<Entry>(items.length())
        for (position in 0 until items.length()) {
            val item = items.optJSONObject(position) ?: continue
            val id = item.optString("id")
            if (id.isEmpty()) continue
            val title = cleanTitle(item.optString("title"))
            if (title.isEmpty()) continue
            entries.add(
                Entry(
                    id = id,
                    title = title,
                    poster = absolute(item.optString("poster")),
                    episode = item.optInt("episode", 0)
                )
            )
        }
        index = entries
        indexAt = now
        return entries
    }

    /**
     * The index titles carry the episode number, the site's own tail and a leading "انمي".
     *
     * The word says nothing: every title here is an anime. It is stripped so a rail card
     * spends its two lines on the name he is looking for instead of on that word.
     */
    private fun cleanTitle(raw: String): String {
        val stripped = raw
            .replace(Regex("""الحلقة\s*\d+"""), "")
            .replace("مترجمة", "")
            .replace("اون لاين", "")
            .replace("أون لاين", "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return stripped
            .removePrefix("انمي ")
            .removePrefix("أنمي ")
            .removePrefix("انمي")
            .removePrefix("أنمي")
            .trim()
    }

    private suspend fun playlistFrom(embedUrl: String): String? {
        val body = get(embedUrl) ?: return null
        val match = Regex("""(https?://[^"'\s\\]+\.m3u8[^"'\s\\]*)""").find(body) ?: return null
        return match.groupValues[1].replace("\\/", "/")
    }

    private suspend fun masterQuality(playlistUrl: String): String {
        val body = get(playlistUrl) ?: return ""
        val best = Regex("""RESOLUTION=\d+x(\d+)""").findAll(body)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .maxOrNull() ?: return ""
        return "${best}p"
    }

    private fun absolute(path: String): String = when {
        path.isEmpty() -> ""
        path.startsWith("http") -> path
        else -> BASE + "/" + path.removePrefix("./")
    }

    /** Drops the cached catalogue so the next read sees anything new. */
    fun invalidate() {
        index = null
        indexAt = 0L
        episodeCache.clear()
    }

    /**
     * One read: the plain client first, the browser only if that comes back empty.
     *
     * This is a JSON endpoint, not a page: it answers a plain GET in well under a second
     * (anime4up's index is 761 KB in 0.8 s) while a browser read pays a whole page load on top.
     * Reading it in the browser first is what put a source's answer past the walk's ceiling and
     * left the screen empty. The browser stays as the fallback, because his network refuses a
     * plain client on some hosts, and Diagnostics records which of the two answered.
     */
    private suspend fun get(url: String): String? {
        val plain = Fetch.text(client, url, "anime4up")
        if (!plain.isNullOrBlank()) return plain
        val context = Sources.context
        // A WebView resolves names with the system resolver, so on a network that blocks this
        // host by name the browser read cannot succeed and would spend 25 seconds proving it.
        val host = runCatching { android.net.Uri.parse(url).host.orEmpty() }.getOrDefault("")
        val browserCanWork = context != null && com.youssef.sukun.data.net.DohDns.systemKnows(host)
        if (context != null && !browserCanWork) {
            com.youssef.sukun.data.net.NetLog.note(
                "anime4up: the browser is skipped, the system resolver has no address for " + host
            )
        }
        if (context != null && browserCanWork) {
            val fromBrowser = runCatching {
                com.youssef.sukun.data.net.BrowserFetch.text(context, url, 25_000L)
            }.getOrNull()
            if (!fromBrowser.isNullOrBlank()) {
                com.youssef.sukun.data.net.NetLog.note(
                    "anime4up browser read: " + fromBrowser.length + " chars"
                )
                return fromBrowser
            }
            com.youssef.sukun.data.net.NetLog.note("anime4up browser read: nothing")
        }
        return null
    }
}
