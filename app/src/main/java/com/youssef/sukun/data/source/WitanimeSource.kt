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
    /** The site's own address, sent as the referer on its page reads. */
    private val referer: String = "https://witanime.site/"
    override val homeUrl: String = "https://witanime.site/"

    /**
     * Every show link on the search page, as [href, text] pairs.
     *
     * One link was the bug: on a search page with no result, the first /anime/ link
     * is a sidebar or popular-show link, and taking it made Frieren the show for
     * Outlaw Star, Case Closed and the HUNTER x HUNTER pilot. Scored now.
     */
    private const val SHOW_JS =
        "(function(){var o=[];document.querySelectorAll(\"a[href*='/anime/']\").forEach(function(a){" +
            "o.push([a.getAttribute('href')||'',(a.textContent||'').replace(/\\s+/g,' ').trim().slice(0,120)])});" +
            "return JSON.stringify(o)})()"

    /** Every watch link on a show page, as a JSON array of addresses. */
    private const val EPISODES_JS =
        "(function(){var o=[];document.querySelectorAll(\"a[href*='/watch/']\")" +
            ".forEach(function(a){o.push(a.href)});return JSON.stringify(o)})()"

    private val WATCH_NUMBER = Regex("""/watch/[^/]+/(\d+)""")

    private val SHOW_LINK_ANCHOR = Regex(
        """<a\b[^>]*href="([^"]*?/anime/[^"]*)"[^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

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

    private val client = OkHttpClient.Builder().dns(com.youssef.sukun.data.net.DohDns)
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
            val fromHttp = chooseShow(parseCandidates(runCatching { page(context, url) }.getOrNull()), titles)
            if (fromHttp != null) {
                lastDecline = null
                NetLog.note("witanime: found " + fromHttp.id + " for " + title + " (http)")
                return@withContext fromHttp
            }
            val answer = runCatching { BrowserFetch.outcome(context, url, SHOW_JS, 25_000L) }.getOrNull()
            lastDecline = declineOf(answer)
            val raw = (answer as? Clearance.Outcome.Loaded)?.body
            if (raw.isNullOrBlank()) continue
            val fromBrowser = chooseShow(parseCandidates(raw), titles)
            if (fromBrowser == null) {
                NetLog.note("witanime: no link on the search page names " + title)
                continue
            }
            NetLog.note("witanime: found " + fromBrowser.id + " for " + title)
            return@withContext fromBrowser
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

    /**
     * Every show a search page links to, with the title the link prints.
     *
     * A search page carries its results and, beside them, links to popular shows. Taking the
     * first link took a sidebar entry as the answer, which is how every show became Frieren.
     */
    internal fun parseCandidates(payload: String?): List<SourceShow> {
        if (payload.isNullOrBlank()) return emptyList()
        val found = LinkedHashMap<String, String>()
        if (payload.trimStart().startsWith("[")) {
            val array = runCatching { org.json.JSONArray(payload.trim()) }.getOrNull()
                ?: return emptyList()
            for (index in 0 until array.length()) {
                val item = array.optJSONArray(index) ?: continue
                val slug = showSlug(item.optString(0)) ?: continue
                found.putIfAbsent(slug, item.optString(1).trim())
            }
        } else {
            for (match in SHOW_LINK_ANCHOR.findAll(payload)) {
                val slug = showSlug(match.groupValues[1]) ?: continue
                val title = match.groupValues[2].replace(Regex("<[^>]*>"), " ")
                    .replace(Regex("\\s+"), " ").trim()
                found.putIfAbsent(slug, title)
            }
        }
        return found.map { SourceShow(it.key, it.value, "", 0, 0) }
    }

    private fun showSlug(href: String): String? {
        if (!href.contains("/anime/")) return null
        val slug = href.substringAfter("/anime/").substringBefore('/').substringBefore('?')
            .substringBefore('#').trim()
        return slug.takeIf { it.isNotEmpty() }
    }

    /**
     * Which candidate is this show: the identity rule first, then a name that literally
     * contains the searched one. A link that names neither is not the show, and no show is
     * better than another show.
     */
    internal fun chooseShow(candidates: List<SourceShow>, titles: List<String>): SourceShow? {
        if (candidates.isEmpty()) return null
        Streams.pick(candidates, titles)?.let { return it }
        val wanted = titles.map { Catalogue.normalised(it) }.filter { it.length > 3 }
        if (wanted.isEmpty()) return null
        return candidates
            .filter { candidate ->
                val here = Catalogue.normalised(candidate.title)
                here.isNotEmpty() && wanted.any { it.contains(here) || here.contains(it) }
            }
            .minByOrNull { it.title.length }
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

    /** The site's own search route: /search?q=, not the old WordPress-shaped /?s=. */
    override fun searchUrl(query: String): String =
        HOST + "/search?q=" + android.net.Uri.encode(query)

    /**
     * witanime never plays.
     *
     * Its watch page mounts a player only after a click on «انقر للتشغيل», the frame it mounts
     * is a single-use stream-gate, and what that gate opens for the episodes we tested is a
     * MEGA embed or a one-shot 4shared link bound to the client that asked. None of that can be
     * handed to our player, so this source lists and does not stream, by his decision.
     */
    override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? = null
}
