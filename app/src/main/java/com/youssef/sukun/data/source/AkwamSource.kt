package com.youssef.sukun.data.source

import android.content.Context
import com.youssef.sukun.data.net.AkwamHttp
import com.youssef.sukun.data.net.NetLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * akwam.ss: films and series.
 *
 * The catalogue comes from the site's sitemap, not from its listing pages. The sitemap is
 * static XML and the result is cached on disk, so the films screen draws from the local
 * copy with no network at all and refreshes in the background. Only an episode's own page
 * is read live, at the moment he taps it.
 */
class AkwamSource(private val context: Context) : StreamSource {

    override val id: String = "akwam"
    override val label: String = "أكوام"
    override val browserOnly: Boolean = false

    override val homeUrl: String = BASE
    override fun searchUrl(query: String): String = "$BASE/search?q=" + android.net.Uri.encode(query)
    override fun isStreamFrame(url: String): Boolean = false
    override suspend fun resolve(embedUrl: String): String? = null

    /** A plain client with a normal user agent: no media trust store is involved here. */
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val cacheFile: File get() = File(context.filesDir, "akwam-catalogue.json")

    override suspend fun catalogue(): List<SourceShow> = withContext(Dispatchers.IO) {
        cached().ifEmpty { refresh() }
    }

    /** Reads the sitemaps and rewrites the local copy. Safe to call from the background. */
    suspend fun refresh(): List<SourceShow> = withContext(Dispatchers.IO) {
        val shows = ArrayList<SourceShow>()
        for (file in SITEMAPS) {
            val xml = text("$BASE/sitemap/$file") ?: continue
            Regex("<loc>([^<]+)</loc>").findAll(xml).forEach { match ->
                val url = match.groupValues[1].trim()
                val path = url.removePrefix(BASE)
                val isFilm = path.startsWith("/movie/")
                val isSeries = path.startsWith("/series/")
                if (!isFilm && !isSeries) return@forEach
                val slug = path.substringAfterLast('/').replace('-', ' ')
                if (slug.isBlank()) return@forEach
                shows.add(
                    SourceShow(
                        id = url,
                        title = slug,
                        cover = "",
                        // The sitemap only lists pages that exist, so each one has a page
                        // to open. An empty episode list is reported on the detail screen.
                        episodes = 1,
                        year = 0
                    )
                )
            }
        }
        val distinct = shows.distinctBy { it.id }
        save(distinct)
        distinct
    }

    override suspend fun episodes(show: SourceShow): List<SourceEpisode> = withContext(Dispatchers.IO) {
        val document = page(show.id) ?: return@withContext emptyList()
        val episodeLinks = document.select("a[href*='/episode/']")
            .map { it.absUrl("href") }
            .filter { it.isNotEmpty() }
            .distinct()
        if (episodeLinks.isNotEmpty()) {
            return@withContext episodeLinks.mapIndexed { index, link ->
                val number = Regex("""الحلقة-(\d+)""").find(link)?.groupValues?.get(1)?.toIntOrNull()
                    ?: (index + 1)
                SourceEpisode(number = number, title = "الحلقة $number", key = link)
            }.sortedBy { it.number }
        }
        val watch = document.select("a[href*='/watch/']").firstOrNull()?.absUrl("href")
            ?: return@withContext emptyList()
        listOf(SourceEpisode(number = 1, title = "مشاهدة", key = watch))
    }

    /**
     * The watch page lists every quality of the same file. The highest resolution wins; the
     * address itself is the only source of truth about which one that is.
     */
    override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? =
        withContext(Dispatchers.IO) {
            val document = page(episode.key) ?: return@withContext null
            val urls = Regex("""(https?://[^"'\s\\]+\.mp4[^"'\s\\]*)""")
                .findAll(document.html())
                .map { it.groupValues[1] }
                .distinct()
                .toList()
            if (urls.isEmpty()) return@withContext null
            val best = urls.map { it to resolutionOf(it) }.maxByOrNull { it.second }
                ?: return@withContext null
            SourceStream(best.first, hls = false, quality = if (best.second > 0) "${best.second}p" else "")
        }

    private fun resolutionOf(url: String): Int {
        val name = url.substringAfterLast('/')
        Regex("""(2160|1080|720|480|360)p""").find(name)?.let { return it.groupValues[1].toInt() }
        Regex("""(2160|1080|720|480|360)""").find(name)?.let { return it.groupValues[1].toInt() }
        return 0
    }

    private fun cached(): List<SourceShow> = runCatching {
        val raw = cacheFile.takeIf { it.exists() }?.readText() ?: return emptyList()
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val url = item.optString("url")
            if (url.isEmpty()) return@mapNotNull null
            SourceShow(
                id = url,
                title = item.optString("title"),
                cover = "",
                episodes = 1,
                year = item.optInt("year", 0)
            )
        }
    }.getOrDefault(emptyList())

    private fun save(shows: List<SourceShow>) {
        runCatching {
            val array = JSONArray()
            shows.forEach { show ->
                array.put(
                    JSONObject().apply {
                        put("url", show.id)
                        put("title", show.title)
                        put("year", show.year)
                    }
                )
            }
            cacheFile.writeText(array.toString())
        }
    }

    private fun page(url: String): Document? = runCatching {
        val body = text(url) ?: return null
        Jsoup.parse(body, url)
    }.getOrNull()

    /** One request, logged, so the Diagnostics list shows exactly what happened. */
    private fun text(url: String): String? {
        val started = System.currentTimeMillis()
        val request = Request.Builder().url(url).header("User-Agent", UA).get().build()
        var status = 0
        var bytes = 0L
        var error = ""
        val body = runCatching {
            client.newCall(request).execute().use { response ->
                status = response.code
                if (!response.isSuccessful) return@use null
                response.body?.string()?.also { bytes = it.length.toLong() }
            }
        }.onFailure { error = it.javaClass.simpleName + ": " + (it.message ?: "") }.getOrNull()
        NetLog.record(
            NetLog.Entry(
                url = url,
                method = "GET",
                status = status,
                elapsedMs = System.currentTimeMillis() - started,
                bytes = bytes,
                error = error,
                client = "akwam-plain",
                at = System.currentTimeMillis()
            )
        )
        return body
    }

    private companion object {
        const val BASE = "https://akwam.ss"
        const val UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/126.0.0.0 Mobile Safari/537.36"
        val SITEMAPS = listOf("movies-0.xml", "movies-1.xml", "series-0.xml")
    }
}
