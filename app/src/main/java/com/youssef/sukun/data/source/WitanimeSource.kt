package com.youssef.sukun.data.source

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * witanime. The site sits behind a managed challenge, so the catalogue and the watch page
 * are only ever seen inside a real browser view. What leaves the browser is one frame: the
 * watch page mounts /watch/stream-gate/<token>, which redirects to an embed host, and that
 * host answers only to a request that carries this site as its referer. No cookie is used.
 */
object WitanimeSource : StreamSource {

    override val id: String = "witanime"
    override val label: String = "Witanime"
    override val browserOnly: Boolean = true
    /** The site the embed host accepts as the only referer. */
    val referer: String = "https://witanime.site/"
    override val homeUrl: String = "https://witanime.site/"

    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0.0.0 Mobile Safari/537.36"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    // A browser source has no catalogue of its own to list.
    override suspend fun catalogue(): List<SourceShow> = emptyList()

    override suspend fun episodes(show: SourceShow): List<SourceEpisode> = emptyList()

    override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? = null

    override fun searchUrl(query: String): String =
        "https://witanime.site/search?q=" + android.net.Uri.encode(query)

    override fun isStreamFrame(url: String): Boolean =
        url.contains("/watch/stream-gate/") ||
            (url.contains("/embed/") && url.contains("soraplay"))

    override suspend fun resolve(embedUrl: String): String? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(embedUrl)
            .header("Referer", referer)
            .header("User-Agent", UA)
            .get()
            .build()
        val body = runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.string()
            }
        }.getOrNull() ?: return@withContext null
        fileUrl(body)
    }

    /**
     * The embed page carries a JW Player config whose file field is a plain MP4; a sources
     * list holds the same address. The path token rotates per embed request, so this runs
     * on every play and nothing is cached.
     */
    private fun fileUrl(body: String): String? {
        val patterns = listOf(
            Regex("""["']?file["']?\s*:\s*["'](https?://[^"']+)["']"""),
            Regex("""["']?src["']?\s*:\s*["'](https?://[^"']+\.mp4[^"']*)["']""")
        )
        for (pattern in patterns) {
            val raw = pattern.find(body)?.groupValues?.get(1) ?: continue
            val url = raw.replace("\\/", "/").replace("\\u002F", "/").replace("\\u002f", "/")
            if (url.startsWith("http") && !url.contains("embed")) return url
        }
        return null
    }
}
