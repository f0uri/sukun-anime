package com.youssef.sukun.data.source

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * anime4up.xyz. Its pages are rendered in the browser, so the JSON behind them is what the
 * app reads. Each episode lists mirrors; MEGA is skipped because its key lives in the URL
 * fragment and there is no plain media address behind it. The first mirror that yields a
 * playlist is used, and the playlist host is parsed out of the embed page every time
 * because its token expires.
 */
object Anime4upSource : StreamSource {

    override val id: String = "anime4up"
    override val label: String = "Anime4Up"
    override val browserOnly: Boolean = false

    // A source that lists its own catalogue has no browser side.
    override val homeUrl: String = ""
    override fun searchUrl(query: String): String = ""
    override fun isStreamFrame(url: String): Boolean = false
    override suspend fun resolve(embedUrl: String): String? = null


    private const val BASE = "https://anime4up.xyz"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    override suspend fun catalogue(): List<SourceShow> = withContext(Dispatchers.IO) {
        val body = get("$BASE/data/search_index.json") ?: return@withContext emptyList()
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext emptyList()
        val items = json.optJSONArray("items") ?: return@withContext emptyList()
        val seen = HashSet<String>()
        val shows = ArrayList<SourceShow>(items.length())
        for (index in 0 until items.length()) {
            val item = items.optJSONObject(index) ?: continue
            val slug = item.optString("slug")
            if (slug.isEmpty() || !seen.add(slug)) continue
            shows.add(
                SourceShow(
                    id = slug,
                    title = item.optString("title"),
                    cover = absolute(item.optString("poster")),
                    episodes = 0,
                    year = 0
                )
            )
        }
        shows
    }

    override suspend fun episodes(show: SourceShow): List<SourceEpisode> = withContext(Dispatchers.IO) {
        val body = get("$BASE/data/details/${show.id}.json") ?: return@withContext emptyList()
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext emptyList()
        val array = json.optJSONArray("episodes") ?: return@withContext emptyList()
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val number = item.optInt("number", index + 1)
            SourceEpisode(
                number = number,
                title = item.optString("label").ifEmpty { "الحلقة $number" },
                key = item.optString("slug").ifEmpty { number.toString() }
            )
        }
    }

    /**
     * The mirrors of one episode. MEGA is skipped by design; the rest are tried in order and
     * the first playlist wins. A mirror that fails is simply the next one.
     */
    override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? =
        withContext(Dispatchers.IO) {
            val detail = get("$BASE/data/details/${show.id}.json") ?: return@withContext null
            val json = runCatching { JSONObject(detail) }.getOrNull() ?: return@withContext null
            val episodes = json.optJSONArray("episodes") ?: return@withContext null
            var servers: JSONArray? = null
            for (index in 0 until episodes.length()) {
                val item = episodes.optJSONObject(index) ?: continue
                if (item.optInt("number", -1) != episode.number) continue
                servers = item.optJSONArray("watch_servers")
                break
            }
            val mirrors = servers ?: return@withContext null
            for (index in 0 until mirrors.length()) {
                val mirror = mirrors.optJSONObject(index) ?: continue
                val host = mirror.optString("host")
                if (host.contains("mega")) continue
                val embed = mirror.optString("embed_url")
                if (embed.isEmpty()) continue
                val playlist = playlistFrom(embed) ?: continue
                return@withContext SourceStream(playlist, hls = true, quality = masterQuality(playlist))
            }
            null
        }

    /** The embed page carries a JW Player config; the playlist is its file field. */
    private fun playlistFrom(embedUrl: String): String? {
        val body = get(embedUrl) ?: return null
        val match = Regex("""(https?://[^"'\s\\]+\.m3u8[^"'\s\\]*)""").find(body) ?: return null
        return match.groupValues[1].replace("\\/", "/")
    }

    /**
     * The master playlist lists the variants the host really serves. The highest is the one
     * the player will show, so it is the only resolution worth naming.
     */
    private fun masterQuality(playlistUrl: String): String {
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

    private fun get(url: String): String? = runCatching {
        client.newCall(Request.Builder().url(url).get().build()).execute().use { response ->
            if (!response.isSuccessful) null else response.body?.string()
        }
    }.getOrNull()
}
