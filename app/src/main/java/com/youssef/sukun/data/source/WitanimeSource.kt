package com.youssef.sukun.data.source

import com.youssef.sukun.data.net.BrowserFetch
import com.youssef.sukun.data.net.Clearance
import com.youssef.sukun.data.net.NetLog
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

    /** The site's own search page, and one show link out of it. */
    private const val SHOW_JS =
        "(function(){var a=document.querySelector(\"a[href*='/anime/']\");" +
            "return a? a.getAttribute('href')+'|'+a.textContent.trim():''})()"

    /** Every watch link on a show page, as a JSON array of addresses. */
    private const val EPISODES_JS =
        "(function(){var o=[];document.querySelectorAll(\"a[href*='/watch/']\")" +
            ".forEach(function(a){o.push(a.href)});return JSON.stringify(o)})()"

    /** The frame an episode page mounts: the gate, or the embed it points at. */
    private const val FRAME_JS =
        "(function(){var f=document.querySelector('iframe');" +
            "return f? f.src : ''})()"

    private val WATCH_NUMBER = Regex("""/watch/[^/]+/(\d+)""")

    private val SHOW_LINK = Regex("""href="[^"]*?/anime/([^"?#]+)"""")

    private val WATCH_HREF = Regex("""href="([^"]*/watch/[^"]*)"""")



    /** The host this build loads, so Diagnostics says which one instead of assuming. */
    private const val HOST = "https://witanime.site"

    /**
     * Why the last read did not answer, in one word for Diagnostics and for the line the
     * show page shows. A challenge is named as itself: it is not an empty page.
     */
    @Volatile
    override var lastDecline: String? = null

    private fun declineOf(answer: Clearance.Outcome?): String? = when (answer) {
        null -> "failed"
        is Clearance.Outcome.Loaded -> null
        is Clearance.Outcome.Challenged -> "challenged"
        Clearance.Outcome.Empty -> "empty"
        Clearance.Outcome.TimedOut -> "timeout"
        is Clearance.Outcome.Failed -> "failed"
    }

    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0.0.0 Mobile Safari/537.36"

    /**
     * The site's own page, over plain HTTP, carrying the clearance the browser earned.
     *
     * Cloudflare's clearance is bound to the address and the user agent that earned it, so
     * the WebView only has to earn it once per host; after that every page is an ordinary
     * request. The UA here is the same one the WebView sends, which is what makes that true.
     */
    private suspend fun page(context: android.content.Context, url: String): String? {
        var body = get(url)
        if (body == null || looksChallenged(body)) {
            earnClearance(context)
            body = get(url)
        }
        return body?.takeIf { !looksChallenged(it) }
    }

    private fun get(url: String): String? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Referer", referer)
            .header("Cookie", BrowserFetch.cookies(url))
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) null else response.body?.string()
        }
    }.getOrNull()

    /** One solve per host: the clearance covers /, /anime/ and /watch/ alike. */
    private suspend fun earnClearance(context: android.content.Context) {
        runCatching {
            BrowserFetch.outcome(context, HOST + "/", "(function(){return document.title})()", 30_000L)
        }
        NetLog.note(
            "witanime: clearance " +
                if (BrowserFetch.cookies(HOST).contains("cf_clearance")) "earned" else "missing"
        )
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    // A browser source has no catalogue of its own to list.
    override suspend fun catalogue(): List<SourceShow> = emptyList()

    /**
     * The show, found through the site's own search, read in the offscreen browser.
     *
     * He asked for no screen he watches the site in: this is an extraction step. The page
     * is loaded, one show link is read out of it, and the view is destroyed before anything
     * is drawn.
     */
    override suspend fun showFor(titles: List<String>): SourceShow? = withContext(Dispatchers.IO) {
        val context = Sources.context ?: return@withContext null
        NetLog.note("witanime: host " + HOST)
        for (title in titles) {
            if (title.isBlank()) continue
            val url = searchUrl(title)
            // Plain HTTP with the clearance first: it is the same page the browser would
            // render, without rendering it. The browser stays as the fallback.
            val plain = parseShowLink(runCatching { page(context, url) }.getOrNull())
            if (plain != null) {
                lastDecline = null
                NetLog.note("witanime: found " + plain + " (http)")
                return@withContext SourceShow(
                    id = plain,
                    title = title,
                    cover = "",
                    episodes = 0,
                    year = 0
                )
            }
            val answer = runCatching { BrowserFetch.outcome(context, url, SHOW_JS, 25_000L) }.getOrNull()
            lastDecline = declineOf(answer)
            val raw = (answer as? Clearance.Outcome.Loaded)?.body
            if (raw.isNullOrBlank()) continue
            val slug = raw.substringBefore('|').trim()
            if (slug.isEmpty()) continue
            val shown = raw.substringAfter('|', "").trim()
            NetLog.note("witanime: found " + slug)
            return@withContext SourceShow(
                id = slug,
                title = shown.ifEmpty { title },
                cover = "",
                episodes = 0,
                year = 0
            )
        }
        NetLog.note("witanime: no show found for the names given")
        null
    }

    /**
     * A completed show's whole run, from its own page.
     *
     * The page carries one watch link per episode and the number is in the address, so the
     * list is the site's own and the number is never a row's position.
     */
    override suspend fun episodes(show: SourceShow): List<SourceEpisode> = withContext(Dispatchers.IO) {
        val context = Sources.context ?: return@withContext emptyList()
        val url = if (show.id.startsWith("http")) show.id else HOST + "/anime/" + show.id
        val fromHttp = parseWatchLinksHtml(runCatching { page(context, url) }.getOrNull())
        if (fromHttp.isNotEmpty()) {
            lastDecline = null
            NetLog.note("witanime: " + fromHttp.size + " rows (http)")
            return@withContext fromHttp
        }
        val answer = runCatching {
            BrowserFetch.outcome(context, url, EPISODES_JS, 25_000L)
        }.getOrNull()
        lastDecline = declineOf(answer)
        val rows = parseWatchLinks((answer as? Clearance.Outcome.Loaded)?.body)
        NetLog.note(
            "witanime: " + when {
                rows.isNotEmpty() -> rows.size.toString() + " rows"
                lastDecline != null -> lastDecline!!
                else -> "no list"
            }
        )
        rows
    }

    /** The first show link in a search page: the site's own slug for the show. */
    internal fun parseShowLink(html: String?): String? {
        if (html.isNullOrBlank()) return null
        val match = SHOW_LINK.find(html) ?: return null
        return match.groupValues[1].trim('/').takeIf { it.isNotEmpty() }
    }

    /**
     * What a challenge page looks like over plain HTTP. It is never a page to parse: the
     * clearance has to be earned again and the request repeated.
     */
    internal fun looksChallenged(body: String): Boolean =
        body.contains("Just a moment", ignoreCase = true) ||
            body.contains("Checking your browser", ignoreCase = true) ||
            body.contains("challenge-platform", ignoreCase = true) ||
            body.contains("cf-challenge", ignoreCase = true)

    /** Every watch link in a show page, each numbered by its own address. */
    internal fun parseWatchLinksHtml(html: String?): List<SourceEpisode> {
        if (html.isNullOrBlank()) return emptyList()
        val rows = LinkedHashMap<Int, SourceEpisode>()
        for (match in WATCH_HREF.findAll(html)) {
            val href = match.groupValues[1]
            if (!href.contains("/watch/")) continue
            val number = WATCH_NUMBER.find(href)?.groupValues?.get(1)?.toIntOrNull() ?: continue
            rows.putIfAbsent(number, SourceEpisode(number, "الحلقة $number", href))
        }
        return rows.values.sortedBy { it.number }
    }

    /** The watch links of a show page, each numbered by its own address. */
    internal fun parseWatchLinks(raw: String?): List<SourceEpisode> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = runCatching { org.json.JSONArray(raw) }.getOrNull() ?: return emptyList()
        val rows = LinkedHashMap<Int, SourceEpisode>()
        for (index in 0 until array.length()) {
            val href = array.optString(index)
            if (!href.contains("/watch/")) continue
            val number = WATCH_NUMBER.find(href)?.groupValues?.get(1)?.toIntOrNull() ?: continue
            rows.putIfAbsent(number, SourceEpisode(number, "الحلقة $number", href))
        }
        return rows.values.sortedBy { it.number }
    }

    /**
     * The stream, from the episode's own page: the frame it mounts is the gate, and the
     * gate answers the embed host only with this site as its referer.
     */
    override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? =
        withContext(Dispatchers.IO) {
            val context = Sources.context ?: return@withContext null
            val answer = runCatching {
                BrowserFetch.outcome(context, episode.key, FRAME_JS, 30_000L)
            }.getOrNull()
            lastDecline = declineOf(answer)
            val frame = (answer as? Clearance.Outcome.Loaded)?.body?.trim()
            if (frame.isNullOrBlank()) {
                NetLog.note("witanime: the episode page mounted no frame")
                return@withContext null
            }
            val file = resolve(frame)
            if (file.isNullOrBlank()) {
                NetLog.note("witanime: the frame gave no file")
                return@withContext null
            }
            SourceStream(file, hls = file.contains(".m3u8"), quality = "")
        }

    /**
     * The site's own search route. It is /search?q=, not the WordPress-shaped /?s= this used
     * to ask: the old address answered the home page, so the search never found a show and
     * witanime declined every title without ever being asked properly.
     */
    override fun searchUrl(query: String): String =
        HOST + "/search?q=" + android.net.Uri.encode(query)

    override fun isStreamFrame(url: String): Boolean =
        url.contains("/watch/stream-gate/") ||
            (url.contains("/embed/") && url.contains("soraplay"))

    override suspend fun resolve(embedUrl: String): String? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(embedUrl)
            .header("Referer", referer)
            .header("User-Agent", UA)
            // The browser earned the clearance; the plain client spends it, so a solve
            // happens once per host instead of once per request.
            .header("Cookie", BrowserFetch.cookies(embedUrl))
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
