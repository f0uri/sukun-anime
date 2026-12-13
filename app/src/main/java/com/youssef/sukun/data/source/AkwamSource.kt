package com.youssef.sukun.data.source

import android.content.Context
import com.youssef.sukun.data.net.AkwamHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/**
 * akwam.ss: films and series. Its pages are plain HTML, so no browser is involved. The watch
 * page carries the MP4 addresses directly, and those addresses are signed and change on
 * every load, so the page is read at play time and nothing is cached.
 */
class AkwamSource(private val context: Context) : StreamSource {

    override val id: String = "akwam"
    override val label: String = "أكوام"
    override val browserOnly: Boolean = false

    override val homeUrl: String = BASE
    override fun searchUrl(query: String): String = "$BASE/search?q=" + android.net.Uri.encode(query)
    override fun isStreamFrame(url: String): Boolean = false
    override suspend fun resolve(embedUrl: String): String? = null

    override suspend fun catalogue(): List<SourceShow> = withContext(Dispatchers.IO) {
        (section("/movies?page=1", "/movie/") + section("/series?page=1", "/series/"))
            .distinctBy { it.id }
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

    override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? =
        withContext(Dispatchers.IO) {
            val document = page(episode.key) ?: return@withContext null
            val urls = Regex("""(https?://[^"'\s\\]+\.mp4[^"'\s\\]*)""")
                .findAll(document.html())
                .map { it.groupValues[1] }
                .distinct()
                .toList()
            if (urls.isEmpty()) return@withContext null
            val best = urls.map { it to resolutionOf(it) }.maxByOrNull { it.second }!!
            SourceStream(best.first, hls = false, quality = if (best.second > 0) "${best.second}p" else "")
        }

    private fun resolutionOf(url: String): Int {
        val name = url.substringAfterLast('/')
        Regex("""(2160|1080|720|480|360)p""").find(name)?.let { return it.groupValues[1].toInt() }
        Regex("""(2160|1080|720|480|360)""").find(name)?.let { return it.groupValues[1].toInt() }
        return 0
    }

    private fun section(path: String, marker: String): List<SourceShow> {
        val document = page("$BASE$path") ?: return emptyList()
        return document.select("a[href*='$marker']")
            .mapNotNull { anchor ->
                val href = anchor.absUrl("href")
                if (href.isEmpty()) return@mapNotNull null
                val box = anchor.parents().firstOrNull { it.hasClass("entry-box") } ?: anchor
                val title = box.selectFirst("h3")?.text()
                    ?: anchor.attr("title").ifEmpty { anchor.text() }
                if (title.isEmpty()) return@mapNotNull null
                val cover = box.selectFirst("img")?.let { image ->
                    image.absUrl("data-src").ifEmpty { image.absUrl("src") }
                }.orEmpty()
                SourceShow(id = href, title = title, cover = cover, episodes = 0, year = 0)
            }
            .distinctBy { it.id }
            .take(60)
    }

    private fun page(url: String): Document? = runCatching {
        val request = Request.Builder().url(url).header("User-Agent", UA).get().build()
        AkwamHttp.client(context).newCall(request).execute().use { response ->
            if (!response.isSuccessful) null else Jsoup.parse(response.body?.string().orEmpty(), url)
        }
    }.getOrNull()

    private companion object {
        const val BASE = "https://akwam.ss"
        const val UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/126.0.0.0 Mobile Safari/537.36"
    }
}
