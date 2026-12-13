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

    override val homeUrl: String = ""
    override fun searchUrl(query: String): String = ""
    override fun isStreamFrame(url: String): Boolean = false
    override suspend fun resolve(embedUrl: String): String? = null

    private const val BASE = "https://anime4up.xyz"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0.0.0 Mobile Safari/537.36"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    /** The index is 752 KB, so it is read once and kept; the entry ids never change. */
    private var index: List<Entry>? = null
    private var indexAt = 0L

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
                SourceShow(
                    id = title,
                    title = title,
                    cover = group.first().poster,
                    episodes = group.size,
                    year = 0
                )
            }
            .sortedByDescending { it.episodes }
    }

    override suspend fun episodes(show: SourceShow): List<SourceEpisode> = withContext(Dispatchers.IO) {
        index()
            .filter { it.title == show.id }
            .sortedBy { it.episode }
            .map { SourceEpisode(number = it.episode, title = "الحلقة ${it.episode}", key = it.id) }
    }

    override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? =
        withContext(Dispatchers.IO) {
            val detail = get("$BASE/data/details/${episode.key}.json") ?: return@withContext null
            val json = runCatching { JSONObject(detail) }.getOrNull() ?: return@withContext null
            val servers = mutableListOf<JSONObject>()
            val episodes = json.optJSONArray("episodes")
            if (episodes != null) {
                for (index in 0 until episodes.length()) {
                    val item = episodes.optJSONObject(index) ?: continue
                    item.optJSONArray("watch_servers")?.let { list ->
                        for (position in 0 until list.length()) {
                            list.optJSONObject(position)?.let { servers.add(it) }
                        }
                    }
                }
            }
            json.optJSONArray("watch_servers")?.let { list ->
                for (position in 0 until list.length()) {
                    list.optJSONObject(position)?.let { servers.add(it) }
                }
            }
            // MEGA first in the source's own list, and useless to us: skip it by name.
            for (mirror in servers) {
                val host = mirror.optString("host")
                if (host.contains("mega")) continue
                val embed = mirror.optString("embed_url")
                if (embed.isEmpty()) continue
                val playlist = playlistFrom(embed) ?: continue
                return@withContext SourceStream(playlist, hls = true, quality = masterQuality(playlist))
            }
            null
        }

    private fun index(): List<Entry> {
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

    /** The index titles carry the episode number and the site's own tail. */
    private fun cleanTitle(raw: String): String = raw
        .replace(Regex("""الحلقة\s*\d+"""), "")
        .replace("مترجمة", "")
        .replace("اون لاين", "")
        .replace("أون لاين", "")
        .replace(Regex("""\s+"""), " ")
        .trim()

    private fun playlistFrom(embedUrl: String): String? {
        val body = get(embedUrl) ?: return null
        val match = Regex("""(https?://[^"'\s\\]+\.m3u8[^"'\s\\]*)""").find(body) ?: return null
        return match.groupValues[1].replace("\\/", "/")
    }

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

    /** Drops the cached catalogue so the next read sees anything new. */
    fun invalidate() {
        index = null
        indexAt = 0L
    }

    private fun get(url: String): String? = runCatching {
        client.newCall(
            Request.Builder().url(url).header("User-Agent", UA).get().build()
        ).execute().use { response ->
            if (!response.isSuccessful) null else response.body?.string()
        }
    }.getOrNull()
}
