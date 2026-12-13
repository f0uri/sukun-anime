package com.youssef.sukun.data.source

import android.content.Context
import com.youssef.sukun.data.net.BrowserFetch
import com.youssef.sukun.data.net.Fetch
import com.youssef.sukun.data.net.NetLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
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

    /**
     * The site answers a plain client with a challenge. The browser passes it, and the
     * cookie it wins is what the plain client then sends, so both read the same site.
     */
    private val browserCookies = object : CookieJar {
        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val header = BrowserFetch.cookies(url.toString())
            if (header.isBlank()) return emptyList()
            return header.split(';').mapNotNull { part ->
                runCatching { Cookie.parse(url, part.trim()) }.getOrNull()
            }
        }

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            cookies.forEach { BrowserFetch.keepCookie(url.toString(), it.toString()) }
        }
    }

    /** A plain client with a normal user agent: no media trust store is involved here. */
    private val client = OkHttpClient.Builder().dns(com.youssef.sukun.data.net.DohDns)
        // A call that never returns would leave the screen waiting with no exception, so
        // the whole call has a ceiling of its own, not just each read.
        .callTimeout(20, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .cookieJar(browserCookies)
        .build()

    private val cacheFile: File get() = File(context.filesDir, "akwam-catalogue.json")

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    @Volatile private var refreshing = false
    @Volatile private var primed = false

    /**
     * Loads the site once in a real browser so it can set whatever it wants set, then
     * reports in Diagnostics what that pass actually produced.
     */
    private suspend fun prime() {
        if (primed) return
        primed = true
        val title = runCatching {
            BrowserFetch.read(context, "$BASE/movies?page=1", "document.title", 25_000L)
        }.getOrNull()
        val kept = BrowserFetch.cookies(BASE).isNotBlank()
        NetLog.note(
            "akwam browser pass: " +
                (if (title == null) "no page" else "page loaded") +
                ", cookies " + (if (kept) "kept" else "none")
        )
    }

    /**
     * The films screen opens with no network at all: the list comes from the copy on
     * disk, or from the snapshot shipped inside the APK on a first run. The sitemaps are
     * read afterwards, in the background, and replace that copy only when the whole
     * refresh succeeds. A screen that cannot open offline was the defect, not the timeout.
     */
    override suspend fun catalogue(): List<SourceShow> = withContext(Dispatchers.IO) {
        val local = cached().ifEmpty { snapshot() }
        if (local.isEmpty()) return@withContext refresh()
        refreshLater()
        local
    }

    /** One refresh at a time, off the screen's path. */
    private fun refreshLater() {
        synchronized(this) {
            if (refreshing) return
            refreshing = true
        }
        scope.launch {
            try {
                refresh()
            } finally {
                synchronized(this@AkwamSource) { refreshing = false }
            }
        }
    }

    /** Reads the sitemaps and rewrites the local copy. Safe to call from the background. */
    suspend fun refresh(): List<SourceShow> = withContext(Dispatchers.IO) {
        val deadline = System.currentTimeMillis() + REFRESH_BUDGET_MS
        val previous = (cached().ifEmpty { snapshot() }).associateBy { it.id }
        val shows = ArrayList<SourceShow>()
        var complete = true
        for (file in SITEMAPS) {
            // The budget is checked between requests; each request is bounded by the
            // client's own callTimeout, not by a timeout wrapped around a blocking call.
            if (System.currentTimeMillis() >= deadline) {
                complete = false
                break
            }
            var xml = text("$BASE/sitemap/$file")
            if (xml == null) {
                // The plain client was refused. Let the browser load the site once and
                // try the same request again with the cookies it won.
                prime()
                xml = text("$BASE/sitemap/$file")
            }
            if (xml == null) {
                complete = false
                break
            }
            AkwamCatalogue.parseSitemap(xml, BASE).forEach { entry ->
                // The sitemap carries no posters, so whatever the snapshot or the last
                // refresh already knows about this title is kept: a refresh must never
                // strip the covers off a working grid.
                val known = previous[entry.url]
                shows.add(
                    SourceShow(
                        id = entry.url,
                        title = known?.title ?: entry.title,
                        cover = known?.cover ?: entry.cover,
                        // The sitemap only lists pages that exist, so each one has a page
                        // to open. An empty episode list is reported on the detail screen.
                        // 0, not 1: a listing row does not know its episode count, and a card that
                // prints it must not read «حلقة واحدة» for a film.
                episodes = 0,
                        year = known?.year ?: entry.year
                    )
                )
            }
        }
        // A partial catalogue is worse than the copy already on disk.
        if (!complete || shows.isEmpty()) return@withContext cached()
        val distinct = shows.distinctBy { it.id }
        save(distinct)
        distinct
    }

    /**
     * One page of a listing, read live: akwam's own categories and search, with the poster
     * and quality the page shows. Used by the films chips and the film search.
     */
    suspend fun listing(path: String): List<SourceShow> = withContext(Dispatchers.IO) {
        val body = text("$BASE$path") ?: return@withContext emptyList()
        AkwamCatalogue.parseListing(body).map { entry ->
            SourceShow(
                id = entry.url,
                title = entry.title,
                cover = entry.cover,
                // 0, not 1: a listing row does not know its episode count, and a card that
                // prints it must not read «حلقة واحدة» for a film.
                episodes = 0,
                year = entry.year
            )
        }
    }

    suspend fun searchFilms(query: String): List<SourceShow> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val body = text(searchUrl(query)) ?: return@withContext emptyList()
        AkwamCatalogue.parseListing(body).map { entry ->
            SourceShow(
                id = entry.url,
                title = entry.title,
                cover = entry.cover,
                // 0, not 1: a listing row does not know its episode count, and a card that
                // prints it must not read «حلقة واحدة» for a film.
                episodes = 0,
                year = entry.year
            )
        }
    }

    /** A film's own page: the synopsis and the poster the detail screen shows. */
    suspend fun details(show: SourceShow): AkwamCatalogue.Details? = withContext(Dispatchers.IO) {
        val body = text(show.id) ?: return@withContext null
        val parsed = AkwamCatalogue.parseDetails(body)
        if (parsed.title.isEmpty() && parsed.synopsis.isEmpty()) return@withContext null
        parsed
    }

    override suspend fun episodes(show: SourceShow): List<SourceEpisode> = withContext(Dispatchers.IO) {
        // The film's or series' own page, read the way the phone's browser reads it.
        val fromBrowser = browserLinks(show.id)
        if (fromBrowser.isNotEmpty()) return@withContext AkwamEpisodeLabels.numbered(fromBrowser, show.title)
        val document = page(show.id)
        val fromPage = document?.select("a[href*='/episode/']")
            ?.mapNotNull { anchor ->
                val url = anchor.absUrl("href")
                if (url.isEmpty()) null else PageLink(url, anchor.text())
            }
            .orEmpty()
        if (fromPage.isNotEmpty()) return@withContext AkwamEpisodeLabels.numbered(fromPage, show.title)
        // Anchored to the site: "a[href*='/watch/']" also matches a youtube.com/watch trailer
        // on the same page, and taking that handed the player a YouTube page.
        val watch = document?.select("a[href*='/watch/']")
            ?.mapNotNull { it.absUrl("href") }
            ?.firstOrNull { it.startsWith(BASE) }
        if (!watch.isNullOrEmpty()) {
            return@withContext listOf(SourceEpisode(number = 1, title = "مشاهدة", key = watch))
        }
        // Both reads came back empty: the page carries no link this app can use.
        emptyList()
    }

    /** The page's own links, read inside the browser: address and the text shown for it. */
    private suspend fun browserLinks(url: String): List<PageLink> {
        val raw = runCatching { BrowserFetch.read(context, url, LINKS_JS, 25_000L) }.getOrNull()
            ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val all = (0 until array.length()).mapNotNull { index ->
            val entry = array.optString(index)
            if (entry.isEmpty()) return@mapNotNull null
            PageLink(entry.substringBefore('\t'), entry.substringAfter('\t', ""))
        }
        val episodes = all.filter { it.url.contains("/episode/") }.distinctBy { it.url }
        if (episodes.isNotEmpty()) return episodes
        return all.filter { it.url.contains("/watch/") }.distinctBy { it.url }.take(1)
    }

    /** The whole page as the browser sees it, for a watch page the plain client cannot open. */
    private suspend fun browserHtml(url: String): String? {
        prime()
        return runCatching {
            BrowserFetch.read(context, url, "document.documentElement.outerHTML", 30_000L)
        }.getOrNull()
    }

    /**
     * The watch page lists every quality of the same file. The highest resolution wins; the
     * address itself is the only source of truth about which one that is.
     */
    override suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? =
        withContext(Dispatchers.IO) {
            val html = browserHtml(episode.key) ?: page(episode.key)?.html()
                ?: return@withContext null
            val urls = Regex("""(https?://[^"'\s\\]+\.mp4[^"'\s\\]*)""")
                .findAll(html)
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
            // The full address is stored, because a cover may come from either host.
            val stored = item.optString("cover")
            val poster = item.optString("p")
            SourceShow(
                id = url,
                title = item.optString("title"),
                cover = if (stored.isNotEmpty()) stored
                else if (poster.isEmpty()) "" else AkwamCatalogue.POSTER_HOST + poster,
                // 0, not 1: a listing row does not know its episode count, and a card that
                // prints it must not read «حلقة واحدة» for a film.
                episodes = 0,
                year = item.optInt("year", 0)
            )
        }
    }.getOrDefault(emptyList())

    /** The catalogue shipped inside the APK, so the first run works with no network. */
    private fun snapshot(): List<SourceShow> = runCatching {
        val raw = context.assets.open(ASSET).bufferedReader().use { it.readText() }
        AkwamCatalogue.parseSnapshot(raw).map { entry ->
            SourceShow(
                id = entry.url,
                title = entry.title,
                cover = entry.cover,
                // 0, not 1: a listing row does not know its episode count, and a card that
                // prints it must not read «حلقة واحدة» for a film.
                episodes = 0,
                year = entry.year,
                categories = entry.categories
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
                        // The whole address: a cover can come from TMDB or from akwam.
                        if (show.cover.isNotEmpty()) put("cover", show.cover)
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

    /**
     * One request, logged at the moment it starts and closed when it ends, so a call that
     * stalls stays visible as pending in Diagnostics instead of vanishing.
     */
    /**
     * One request through the plain client. The status and, when the site refuses us, the
     * head of what it sent back are recorded in Diagnostics.
     */
    private fun text(url: String): String? = Fetch.text(client, url, "akwam-plain")

    private companion object {
        const val BASE = "https://akwam.ss"
        const val UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/126.0.0.0 Mobile Safari/537.36"
        val SITEMAPS = listOf("movies-0.xml", "movies-1.xml", "series-0.xml")
        /** Snapshot shipped in the APK: 17,040 entries, films and series. */
        const val ASSET = "akwam-catalogue.json"
        /** A background refresh, so it may take longer than the screen would allow. */
        const val REFRESH_BUDGET_MS = 60_000L
        /** The episode and watch links the page itself carries. */
        const val LINKS_JS =
            "(function(){var o=[];document.querySelectorAll(\"a[href*='/episode/'],a[href*='/watch/']\")" +
                ".forEach(function(a){o.push(a.href+String.fromCharCode(9)+" +
                "(a.textContent||'').replace(/\\s+/g,' ').trim())});return JSON.stringify(o);})()"
    }
}

/** One link the page itself carries: its address and the text the page shows for it. */
internal class PageLink(val url: String, val text: String)

/**
 * How an akwam page's links become episode rows.
 *
 * It lives outside the source so the rules can be tested without a Context: the number and
 * the label come from the text the page shows, and a link that names another series is not
 * this series' episode.
 */
internal object AkwamEpisodeLabels {

    /**
     * The rows, numbered and labelled by the page's own text.
     *
     * akwam's episode links are bare ids (/episode/188), with no number in the address, so
     * counting the rows was the only way to number them before. That labels a run by where
     * each row happens to sit on the page, and one missing link or a page listed newest
     * first makes every label wrong. The page shows the number beside the link: "حلقة 7 :
     * مسلسل ...", and that is what a row is called now.
     *
     * The same text names the series, so a link that does not name this series is another
     * entry's and is left out. If the page gives no number at all the run is still shown,
     * numbered by position, and Diagnostics says so, because an unnumbered run he can watch
     * beats an empty screen.
     */
    fun numbered(links: List<PageLink>, showTitle: String): List<SourceEpisode> {
        val watchOnly = links.filter { it.url.contains("/watch/") }
        if (watchOnly.isNotEmpty() && links.none { it.url.contains("/episode/") }) {
            return listOf(SourceEpisode(number = 1, title = "مشاهدة", key = watchOnly.first().url))
        }
        val mine = links.filter { namesSameSeries(it.text, showTitle) }.ifEmpty { links }
        val rows = mine.mapNotNull { link ->
            val number = NUMBER_IN_TEXT.find(link.text)?.groupValues?.get(1)?.toIntOrNull()
                ?: NUMBER_IN_URL.find(link.url)?.groupValues?.get(1)?.toIntOrNull()
            if (number == null) null else SourceEpisode(number, "الحلقة $number", link.url)
        }.distinctBy { it.number }.sortedBy { it.number }
        if (rows.isNotEmpty()) return rows
        NetLog.note("akwam: the page carries no episode number, numbering by position")
        return mine.mapIndexed { index, link ->
            SourceEpisode(number = index + 1, title = "الحلقة ${index + 1}", key = link.url)
        }
    }

    /** The page's own text names the series; a link that does not is another entry's. */
    fun namesSameSeries(text: String, showTitle: String): Boolean {
        val shown = nameOnly(text.substringAfter(':', text))
        val wanted = nameOnly(showTitle)
        if (shown.isEmpty() || wanted.isEmpty()) return false
        return shown == wanted || shown.contains(wanted) || wanted.contains(shown)
    }

    private fun nameOnly(raw: String): String = raw
        .replace("مسلسل", " ")
        .replace("فيلم", " ")
        .lowercase()
        // The same name is written with and without the hamza, and with ة or ه.
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        .replace('ة', 'ه').replace('ى', 'ي').replace('\u0640', ' ')
        .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
        .trim()

    /** The number the page shows beside an episode link: "حلقة 7". */
    private val NUMBER_IN_TEXT = Regex("""(?:ال)?حلقة\s*(\d+)""")

    /** The number in the address, for the older links that carry one. */
    private val NUMBER_IN_URL = Regex("""الحلقة-(\d+)""")
}
