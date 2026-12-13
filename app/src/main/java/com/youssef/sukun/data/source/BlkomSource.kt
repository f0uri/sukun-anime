package com.youssef.sukun.data.source

import android.net.Uri
import com.youssef.sukun.data.net.BrowserFetch
import com.youssef.sukun.data.net.Clearance
import com.youssef.sukun.data.net.NetLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * blkom.com, the source that carried every back-catalogue episode of the coverage sample.
 *
 * The route, measured end to end on 20 episodes:
 *
 *  1. `/search?query=<title>` lists the shows it has. The candidates are scored by the same
 *     identity rule the rest of the app matches on ([Streams.pick]): the base name has to be
 *     the same and the season has to be the same. First result wins was the bug that put the
 *     1999 Hunter x Hunter under the 2011 one, so it is not used here.
 *  2. `/anime/<slug>` carries one watch link per episode, and the number is in the address.
 *     blkom numbers episodes absolutely (Bleach 350, One Piece 1180), so a row's number is
 *     never a row's position.
 *  3. `/watch/<slug>/<n>` is the one page behind the challenge. It mounts a single player
 *     frame, `bkvideo.site/embedvideo/<id>?s=<base64>`, and the `s` parameter is required:
 *     without it the embed answers 404.
 *  4. That embed page holds one `<source>` per quality for the same file. The best quality
 *     goes to the player as a plain MP4; ranged requests answer 206 and the address is
 *     reusable, so it is not a one-shot link.
 *
 * The site answers a plain client with a challenge, so every read is tried over plain HTTP
 * carrying the clearance the browser earned, and read in the browser when that is refused.
 * The browser is an extraction step: no page of the site is ever shown to him.
 */
object BlkomSource : StreamSource {

    override val id: String = "blkom"
    override val label: String = "Blkom"

    /** It has no catalogue to list, so it finds the show by name itself. */
    override val browserOnly: Boolean = true

    private const val HOST = "https://blkom.com"

    override val homeUrl: String = HOST

    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0.0.0 Mobile Safari/537.36"

    /** The label the site puts on its own "details" link, which is not a title. */
    private const val DETAILS_LABEL = "تفاصيل الأنمي"

    /** A page's rows and slug are kept for this long; a tap within it costs one page load. */
    private const val CACHE_MS = 15 * 60 * 1000L

    /**
     * Why the last read did not answer, in one word. A challenged page is named as itself:
     * it is not an empty page, and the show page says so in its own words.
     */
    @Volatile
    override var lastDecline: String? = null

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** The show page's rows, by slug. */
    private val rowsBySlug = HashMap<String, List<SourceEpisode>>()
    private val rowsAt = HashMap<String, Long>()

    /** The slug a name resolved to, so a second tap does not search again. */
    private val slugByTitle = HashMap<String, String>()

    /**
     * When the clearance step last failed. While it is recent this source is not asked at all:
     * two browser round trips per tap to reach the same refusal is the worst thing a chain can
     * do to a tap's time, and his log shows exactly that before every failed blkom attempt.
     */
    @Volatile
    private var clearanceFailedAt = 0L

    private const val CLEARANCE_RETRY_MS = 10 * 60 * 1000L

    override fun canServe(): Boolean =
        clearanceFailedAt == 0L || System.currentTimeMillis() - clearanceFailedAt > CLEARANCE_RETRY_MS

    override suspend fun catalogue(): List<SourceShow> = emptyList()

    /**
     * The show, found through the site's own search and confirmed on its own page.
     *
     * The confirmation is the point: a candidate is only accepted when the show page carries
     * rows for it, so a search that answers with the wrong entry of a franchise is dropped
     * rather than handed on as the show.
     */
    override suspend fun showFor(titles: List<String>): SourceShow? = withContext(Dispatchers.IO) {
        val context = Sources.context ?: return@withContext null
        lastDecline = null
        // The site indexes Latin and Arabic titles. A Japanese name would cost a page load
        // and could only ever answer with nothing, so it is not asked.
        val asked = titles.filter { title ->
            title.isNotBlank() && title.any { it in 'a'..'z' || it in 'A'..'Z' || it in '\u0600'..'\u06FF' }
        }.take(3)
        for (title in asked) {
            slugByTitle[title]?.let { known ->
                if (!cachedRows(known).isNullOrEmpty()) {
                    NetLog.note("blkom: " + known + " (kept)")
                    return@withContext show(known, title)
                }
            }
            val payload = page(context, searchUrl(title), LINKS_JS)
            var pool = parseSearch(payload)
            if (pool.isEmpty()) {
                NetLog.note("blkom: no candidate for " + title + " (" + (lastDecline ?: "nothing") + ")")
                continue
            }
            // The identity rule first, then the show page has to carry rows. Three tries is
            // the whole of a franchise's worth of same-named entries.
            repeat(3) {
                val picked = Streams.pick(pool, titles) ?: return@repeat
                val rows = rowsFor(picked.id, context)
                if (rows.isNotEmpty()) {
                    slugByTitle[title] = picked.id
                    NetLog.note("blkom: " + picked.id + " with " + rows.size + " rows")
                    return@withContext show(picked.id, picked.title.ifBlank { title })
                }
                pool = pool.filter { it.id != picked.id }
            }
            NetLog.note("blkom: no show page carried rows for " + title)
        }
        null
    }

    /**
     * A show's whole run, from its own page. blkom numbers absolutely, so the number in the
     * address is the row's number and no mapping table exists anywhere in this source.
     */
    override suspend fun episodes(show: SourceShow): List<SourceEpisode> =
        withContext(Dispatchers.IO) {
            val context = Sources.context ?: return@withContext emptyList()
            val rows = rowsFor(show.id, context)
            NetLog.note(
                "blkom: " + when {
                    rows.isNotEmpty() -> rows.size.toString() + " rows"
                    lastDecline != null -> lastDecline!!
                    else -> "no rows"
                }
            )
            rows
        }

    /**
     * The watch page's one frame, then the file behind it.
     *
     * Every step has its own answer: a page that did not load is a network or challenge
     * state, a page that loaded without a frame is the player having changed shape, and a
     * frame without a `<source>` is the same shape change one step further in. None of them
     * is reported as "no episode".
     */
    override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? =
        withContext(Dispatchers.IO) {
            val context = Sources.context ?: return@withContext null
            val number = episode.number
            if (number <= 0 || show.id.isBlank()) return@withContext null
            val watch = HOST + "/watch/" + show.id + "/" + number
            val payload = page(context, watch, PLAYER_JS) ?: return@withContext null
            val embed = parseEmbed(payload)
            if (embed == null) {
                lastDecline = "changed"
                NetLog.note("blkom: the watch page carried no player frame")
                return@withContext null
            }
            val direct = plain(embed)
            val embedHtml = if (readable(direct.body)) direct.body else page(context, embed, LINKS_JS)
            val best = parseSources(embedHtml).maxByOrNull { it.first }
            if (best == null) {
                lastDecline = "changed"
                NetLog.note("blkom: the player page carried no file")
                return@withContext null
            }
            lastDecline = null
            NetLog.note("blkom: " + best.first + "p for episode " + number)
            SourceStream(
                best.second,
                hls = best.second.contains(".m3u8"),
                quality = if (best.first > 0) best.first.toString() + "p" else ""
            )
        }

    /** The site's own search route. It takes `query=`, not `q=`, and it is the one that works. */
    override fun searchUrl(query: String): String =
        HOST + "/search?query=" + Uri.encode(query)

    // The three scripts the browser fallback runs. Each answers the same shape a page's
    // markup would, so the parsers below do not care which path read the page.

    /** Every link on the page, as [href, text] pairs. */
    private const val LINKS_JS =
        "(function(){var o=[];document.querySelectorAll('a[href]').forEach(function(a){" +
            "var h=a.getAttribute('href')||'';" +
            "if(h.indexOf('/anime/')<0&&h.indexOf('/watch/')<0)return;" +
            "o.push([h,(a.textContent||'').replace(/\\s+/g,' ').trim().slice(0,120)])});" +
            "return JSON.stringify(o)})()"

    /** The player frame's address, or the first embed address in the page's own source. */
    private const val PLAYER_JS =
        "(function(){var f=document.querySelector('iframe.video')" +
            "||document.querySelector(\"iframe[src*='embedvideo']\");" +
            "if(f)return f.getAttribute('src')||f.src||'';" +
            "var h=document.documentElement.innerHTML;" +
            "var m=h.match(/https?:\\/\\/[a-z0-9.\\-]*bkvideo\\.[a-z.]+\\/embedvideo\\/[^\"'\\s\\\\<>]+/);" +
            "return m?m[0]:''})()"

    // Reading a page.

    private data class Page(val status: Int, val body: String?)

    /** One plain GET carrying the clearance the browser earned, and its real status. */
    private fun plain(url: String): Page = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Cookie", BrowserFetch.cookies(url))
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            Page(response.code, if (response.isSuccessful) response.body?.string() else null)
        }
    }.getOrElse { Page(0, null) }

    private fun readable(body: String?): Boolean = !body.isNullOrBlank() && !looksChallenged(body)

    /**
     * A page of the site, by whichever route answers: plain HTTP with the clearance, then the
     * browser. A 404 is not a failure to read: it is the site saying the page is not there,
     * which the caller reports as its own state rather than as a challenge.
     */
    private suspend fun page(
        context: android.content.Context,
        url: String,
        script: String
    ): String? {
        val first = plain(url)
        if (first.status == 404) {
            NetLog.note("blkom: 404 " + url)
            lastDecline = null
            return null
        }
        if (readable(first.body)) return first.body
        earnClearance(context)
        val second = plain(url)
        if (second.status == 404) {
            lastDecline = null
            return null
        }
        if (readable(second.body)) return second.body
        val answer = runCatching {
            BrowserFetch.outcome(context, url, script, 25_000L, reloadOnChallenge = true)
        }.getOrNull()
        val body = (answer as? Clearance.Outcome.Loaded)?.body
        if (!body.isNullOrBlank() && !looksChallenged(body)) {
            lastDecline = null
            NetLog.note("blkom: read in the browser")
            return body
        }
        // A challenge page read as a page is the worst answer of all: it parses as an empty
        // list and looks like a source that has nothing. It is named for what it is instead.
        if (!body.isNullOrBlank()) {
            lastDecline = "challenged"
            NetLog.note("blkom: the browser is still on the challenge page")
            return null
        }
        lastDecline = declineOf(answer)
        NetLog.note("blkom: " + (lastDecline ?: "nothing") + " for " + url)
        return null
    }

    /** The clearance is per host and survives the request, so it is earned once. */
    private suspend fun earnClearance(context: android.content.Context) {
        if (BrowserFetch.cookies(HOST).contains(Clearance.COOKIE)) return
        // The clearance is the one page of this site that must be a real browser, and it is
        // the step that failed for him while witanime's own clearance worked in the same
        // build. It gets the longest window, one reload, and its outcome is reported with the
        // reason it ended as it did instead of a bare "missing".
        val answer = runCatching {
            BrowserFetch.outcome(
                context,
                HOST + "/",
                "(function(){return document.title})()",
                45_000L,
                reloadOnChallenge = true
            )
        }.getOrNull()
        val earned = BrowserFetch.cookies(HOST).contains(Clearance.COOKIE)
        clearanceFailedAt = if (earned) 0L else System.currentTimeMillis()
        NetLog.note(
            "blkom: clearance " + (if (earned) "earned" else "missing") + " (" + when (answer) {
                null -> "no answer"
                is Clearance.Outcome.Loaded -> "page loaded"
                is Clearance.Outcome.Challenged -> "still challenged"
                Clearance.Outcome.Empty -> "empty page"
                Clearance.Outcome.TimedOut -> "timed out"
                is Clearance.Outcome.Failed -> "failed: " + answer.reason
            } + ")"
        )
    }

    private fun declineOf(answer: Clearance.Outcome?): String = when (answer) {
        null -> "failed"
        is Clearance.Outcome.Loaded -> "empty"
        is Clearance.Outcome.Challenged -> "challenged"
        Clearance.Outcome.Empty -> "empty"
        Clearance.Outcome.TimedOut -> "timeout"
        is Clearance.Outcome.Failed -> "failed"
    }

    private fun cachedRows(slug: String): List<SourceEpisode>? {
        val rows = rowsBySlug[slug] ?: return null
        val at = rowsAt[slug] ?: return null
        return if (System.currentTimeMillis() - at < CACHE_MS) rows else null
    }

    private suspend fun rowsFor(slug: String, context: android.content.Context): List<SourceEpisode> {
        cachedRows(slug)?.let { return it }
        val payload = page(context, HOST + "/anime/" + slug, LINKS_JS)
        val parsed = parseRows(payload, slug)
        if (parsed.isNotEmpty()) {
            rowsBySlug[slug] = parsed
            rowsAt[slug] = System.currentTimeMillis()
        }
        return parsed
    }

    /** Drops what was kept, so a show page read again sees what the site publishes now. */
    fun invalidate() {
        rowsBySlug.clear()
        rowsAt.clear()
        slugByTitle.clear()
    }

    // Parsing. Each parser takes either a page's markup or the browser's own answer, which
    // is a JSON array of links; both are the same facts in a different shape.

    private fun show(slug: String, title: String): SourceShow =
        SourceShow(id = slug, title = title, cover = "", episodes = 0, year = 0)

    /** The shows a search page offers: their slug and the title the site prints for them. */
    internal fun parseSearch(payload: String?): List<SourceShow> {
        if (payload.isNullOrBlank()) return emptyList()
        val found = LinkedHashMap<String, String>()
        if (payload.trimStart().startsWith("[")) {
            val array = runCatching { org.json.JSONArray(payload.trim()) }.getOrNull()
                ?: return emptyList()
            for (index in 0 until array.length()) {
                val item = array.optJSONArray(index) ?: continue
                val slug = animeSlug(item.optString(0)) ?: continue
                val title = item.optString(1).trim()
                if (title.isEmpty() || title == DETAILS_LABEL) continue
                found.putIfAbsent(slug, title)
            }
        } else {
            for (match in ANCHOR.findAll(payload)) {
                val slug = animeSlug(match.groupValues[1]) ?: continue
                val title = stripTags(match.groupValues[2]).trim()
                if (title.isEmpty() || title == DETAILS_LABEL) continue
                found.putIfAbsent(slug, title)
            }
        }
        return found.map { SourceShow(it.key, it.value, "", 0, 0) }
    }

    /**
     * The episode rows of one show page. Only links to this slug count: a show page carries
     * its own episodes, and beside them the episodes of other shows it recommends.
     */
    internal fun parseRows(payload: String?, slug: String): List<SourceEpisode> {
        if (payload.isNullOrBlank() || slug.isEmpty()) return emptyList()
        val rows = LinkedHashMap<Int, SourceEpisode>()
        if (payload.trimStart().startsWith("[")) {
            val array = runCatching { org.json.JSONArray(payload.trim()) }.getOrNull()
                ?: return emptyList()
            for (index in 0 until array.length()) {
                val item = array.optJSONArray(index) ?: continue
                addRow(rows, slug, item.optString(0))
            }
        } else {
            for (match in HREF_ATTR.findAll(payload)) addRow(rows, slug, match.groupValues[1])
        }
        return rows.values.sortedBy { it.number }
    }

    private fun addRow(into: MutableMap<Int, SourceEpisode>, slug: String, href: String) {
        val number = watchNumber(href, slug) ?: return
        into.putIfAbsent(number, SourceEpisode(number, "الحلقة $number", number.toString()))
    }

    /** The episode number inside a watch address of this slug, or null for another show's. */
    private fun watchNumber(href: String, slug: String): Int? {
        val path = href.substringAfter("/watch/", "")
        if (path.isEmpty()) return null
        val parts = path.substringBefore('?').substringBefore('#')
            .split('/')
            .filter { it.isNotEmpty() }
        if (parts.size < 2 || parts[0] != slug) return null
        return parts[1].toIntOrNull()?.takeIf { it > 0 }
    }

    /** The show's slug inside an /anime/ address, or null when the address is something else. */
    private fun animeSlug(href: String): String? {
        if (!href.contains("/anime/")) return null
        val slug = href.substringAfter("/anime/").substringBefore('/').substringBefore('?')
            .substringBefore('#')
            .trim()
        return slug.takeIf { it.isNotEmpty() }
    }

    /** The player frame the watch page mounts, with its `s` parameter kept. */
    internal fun parseEmbed(payload: String?): String? {
        if (payload.isNullOrBlank()) return null
        return EMBED_URL.find(payload)?.value?.let { unescape(it) }?.takeIf { it.isNotEmpty() }
    }

    /** The qualities the player page offers, as resolution and address. */
    internal fun parseSources(payload: String?): List<Pair<Int, String>> {
        if (payload.isNullOrBlank()) return emptyList()
        val found = LinkedHashMap<String, Int>()
        for (tag in SOURCE_TAG.findAll(payload)) {
            val url = SRC_ATTR.find(tag.value)?.groupValues?.get(1)?.let { unescape(it) }
            if (url.isNullOrBlank() || !url.startsWith("http")) continue
            val resolution = RES_ATTR.find(tag.value)?.groupValues?.get(1)?.toIntOrNull()
                ?: LABEL_ATTR.find(tag.value)?.groupValues?.get(1)?.toIntOrNull()
                ?: qualityOf(url)
                ?: 0
            found[url] = resolution
        }
        if (found.isNotEmpty()) return found.map { it.value to it.key }
        // A player that lists its files only inside a script: the addresses are still enough.
        for (match in VIDEO_URL.findAll(payload)) {
            val url = unescape(match.value)
            found[url] = qualityOf(url) ?: 0
        }
        return found.map { it.value to it.key }
    }

    /** The height in a `1080p.mp4` style address. */
    private fun qualityOf(url: String): Int? = QUALITY_IN_URL.find(url)?.groupValues?.get(1)?.toIntOrNull()

    /** `&amp;` in markup is `&` in an address, and the token has to survive unchanged. */
    private fun unescape(value: String): String = value
        .replace("&amp;", "&")
        .replace("&#38;", "&")
        .replace("\\/", "/")

    private fun stripTags(value: String): String =
        value.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()

    /** What a challenge page looks like over plain HTTP. It is never a page to parse. */
    internal fun looksChallenged(body: String): Boolean =
        body.contains("Just a moment", ignoreCase = true) ||
            body.contains("Checking your browser", ignoreCase = true) ||
            body.contains("challenge-platform", ignoreCase = true) ||
            body.contains("cf-challenge", ignoreCase = true)

    private val ANCHOR = Regex("""<a\b[^>]*href\s*=\s*"([^"]*)"[^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    private val HREF_ATTR = Regex("""href\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)

    private val EMBED_URL = Regex(
        """https?://[a-z0-9.\-]*bkvideo\.[a-z.]+/embedvideo/[^"'\s\\<>]+""",
        RegexOption.IGNORE_CASE
    )

    private val SOURCE_TAG = Regex("""<source\b[^>]*>""", RegexOption.IGNORE_CASE)

    private val SRC_ATTR = Regex("""src\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    private val RES_ATTR = Regex("""\bres\s*=\s*["']?(\d+)""", RegexOption.IGNORE_CASE)

    private val LABEL_ATTR = Regex("""\blabel\s*=\s*["']?(\d{3,4})p""", RegexOption.IGNORE_CASE)

    private val QUALITY_IN_URL = Regex("""/(\d{3,4})p\.mp4""", RegexOption.IGNORE_CASE)

    private val VIDEO_URL = Regex(
        """https?://[a-z0-9.\-]*bkvideo\.[a-z.]+/videos/[^"'\s\\<>]+\.mp4[^"'\s\\<>]*""",
        RegexOption.IGNORE_CASE
    )
}
