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
 * snoanime.net. Plain HTTP: no browser, no referer, no cookie. Its proxy answers the whole
 * catalogue in one response and one episode's address at a time, and the address it hands
 * back is the only one to use: older titles live on a different path than new ones.
 */
object SnoanimeSource : StreamSource {

    override val id: String = "snoanime"
    override val label: String = "SnoAnime"
    override val browserOnly: Boolean = false

    // A source that lists its own catalogue has no browser side.
    override val homeUrl: String = ""
    override fun searchUrl(query: String): String = ""
    override fun isStreamFrame(url: String): Boolean = false
    override suspend fun resolve(embedUrl: String): String? = null


    private const val BASE = "https://snoanime.net"
    private const val API = "$BASE/api/anime_proxy.php"

    private val client = OkHttpClient.Builder().dns(com.youssef.sukun.data.net.DohDns)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private var list: List<SourceShow>? = null
    private var listAt = 0L

    override suspend fun catalogue(): List<SourceShow> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        list?.let { if (now - listAt < 10 * 60 * 1000) return@withContext it }
        val body = get("$API?action=list") ?: return@withContext list.orEmpty()
        val array = runCatching { JSONArray(body) }.getOrNull() ?: return@withContext emptyList()
        val parsed = (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("id")
            if (id.isEmpty()) return@mapNotNull null
            SourceShow(
                id = id,
                title = item.optString("title"),
                cover = absolute(item.optString("cover")),
                // Not the source's own count: it reports 0 for shows whose files serve fine
                // (Jujutsu Kaisen S2 and Attack on Titan Final Season Part 3 both served 206),
                // so a number from here would be a guess dressed as a fact. Rows come from the
                // episode sources call.
                episodes = 0,
                year = item.optInt("year", 0)
            )
        }
        list = parsed
        listAt = now
        parsed
    }

    override suspend fun episodes(show: SourceShow): List<SourceEpisode> = withContext(Dispatchers.IO) {
        val body = get("$API?action=detail&id=${show.id}&vr=2") ?: return@withContext emptyList()
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext emptyList()
        val array = json.optJSONArray("episodes") ?: return@withContext emptyList()
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val number = item.optInt("num", index + 1)
            SourceEpisode(
                number = number,
                title = item.optString("title").ifEmpty { "الحلقة $number" },
                key = item.optString("epKey").ifEmpty { number.toString() }
            )
        }
    }

    override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? =
        withContext(Dispatchers.IO) {
            val body = get("$API?action=episode_sources&id=${show.id}&ep=${episode.key}&vr=2")
                ?: return@withContext null
            // A missing episode answers with a bare [] and a 200, not an object.
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
            val sources = json.optJSONArray("sources") ?: return@withContext null
            var best: String? = null
            var bestQuality = ""
            var fallback: String? = null
            var fallbackQuality = ""
            for (index in 0 until sources.length()) {
                val item = sources.optJSONObject(index) ?: continue
                val url = item.optString("url")
                if (url.isEmpty()) continue
                val quality = item.optString("quality")
                when (quality.uppercase()) {
                    "HD" -> {
                        best = url
                        bestQuality = quality
                    }
                    else -> {
                        fallback = url
                        fallbackQuality = quality
                    }
                }
            }
            val url = best ?: fallback ?: json.optString("download").takeIf { it.isNotEmpty() }
            val quality = if (best != null) bestQuality else fallbackQuality
            url?.let { SourceStream(it, hls = it.contains(".m3u8"), quality = quality) }
        }

    private fun absolute(path: String): String = when {
        path.isEmpty() -> ""
        path.startsWith("http") -> path
        else -> BASE + path
    }

    /** Drops the cached catalogue so the next read sees anything new. */
    fun invalidate() {
        list = null
        listAt = 0L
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
        val plain = Fetch.text(client, url, "snoanime")
        if (!plain.isNullOrBlank()) return plain
        val context = Sources.context
        // A WebView resolves names with the system resolver, so on a network that blocks this
        // host by name the browser read cannot succeed and would spend 25 seconds proving it.
        val host = runCatching { android.net.Uri.parse(url).host.orEmpty() }.getOrDefault("")
        val browserCanWork = context != null && com.youssef.sukun.data.net.DohDns.systemKnows(host)
        if (context != null && !browserCanWork) {
            com.youssef.sukun.data.net.NetLog.note(
                "snoanime: the browser is skipped, the system resolver has no address for " + host
            )
        }
        if (context != null && browserCanWork) {
            val fromBrowser = runCatching {
                com.youssef.sukun.data.net.BrowserFetch.text(context, url, 25_000L)
            }.getOrNull()
            if (!fromBrowser.isNullOrBlank()) {
                com.youssef.sukun.data.net.NetLog.note(
                    "snoanime browser read: " + fromBrowser.length + " chars"
                )
                return fromBrowser
            }
            com.youssef.sukun.data.net.NetLog.note("snoanime browser read: nothing")
        }
        return null
    }
}
