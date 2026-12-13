package com.youssef.sukun.data.source

import org.json.JSONArray

/**
 * Reading akwam's catalogue, with no network and no Android in it, so it can be tested.
 *
 * The site publishes sitemaps: plain XML, one <loc> per page that exists. The snapshot that
 * ships inside the APK is the same list in a compact JSON form. Both are parsed here, and a
 * malformed entry is skipped rather than allowed to throw away the whole catalogue.
 */
object AkwamCatalogue {

    data class Entry(
        val url: String,
        val title: String,
        val year: Int,
        val cover: String = "",
        val quality: String = "",
        val categories: List<String> = emptyList()
    )

    /** Every akwam poster lives on one host, so the snapshot stores only the path. */
    const val POSTER_HOST = "https://img-akwam.dl365s.com"
    /** TMDB posters are stored as the path TMDB itself returns, at the grid's width. */
    const val TMDB_HOST = "https://image.tmdb.org/t/p/w500"

    private val LOC = Regex("<loc>([^<]+)</loc>")

    /** Titles are the last path segment with dashes as spaces, exactly as the grid shows them. */
    fun parseSitemap(xml: String, base: String): List<Entry> {
        val entries = ArrayList<Entry>()
        LOC.findAll(xml).forEach { match ->
            val url = match.groupValues[1].trim()
            if (url.isEmpty()) return@forEach
            val path = if (url.startsWith(base)) url.removePrefix(base) else url
            val isFilm = path.startsWith("/movie/")
            val isSeries = path.startsWith("/series/")
            if (!isFilm && !isSeries) return@forEach
            val slug = path.substringAfterLast('/').replace('-', ' ').trim()
            if (slug.isEmpty()) return@forEach
            entries.add(Entry(url = url, title = slug, year = 0))
        }
        return entries
    }

    /**
     * The snapshot: `[{"u": url, "t": title, "p": poster path, "y": year}]`. A bad row is
     * dropped. The poster is stored as a path because the host is the same for every one.
     */
    fun parseSnapshot(json: String): List<Entry> {
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val url = item.optString("u")
            if (url.isEmpty()) return@mapNotNull null
            val title = item.optString("t").ifEmpty { url.substringAfterLast('/').replace('-', ' ') }
            if (title.isEmpty()) return@mapNotNull null
            val poster = item.optString("p")
            val tmdb = item.optString("m")
            val categoryArray = item.optJSONArray("c")
            val categories = if (categoryArray == null) emptyList() else
                (0 until categoryArray.length()).mapNotNull { i ->
                    categoryArray.optString(i).takeIf { it.isNotEmpty() }
                }
            Entry(
                url = url,
                title = title,
                year = item.optInt("y", 0),
                // TMDB's poster wins, then akwam's own cover, then nothing and the
                // gradient shows. A cover that already exists is never replaced by a gap.
                cover = when {
                    tmdb.isNotEmpty() -> TMDB_HOST + tmdb
                    poster.isNotEmpty() -> POSTER_HOST + poster
                    else -> ""
                },
                categories = categories
            )
        }
    }

    private val BOX = Regex("""<div class="entry-box.*?(?=<div class="entry-box|$)""", RegexOption.DOT_MATCHES_ALL)
    private val BOX_LINK = Regex("""href="(https://akwam\.ss/(?:movie|series)/[^"]+)"""")
    private val BOX_POSTER = Regex("""data-src="(https://img-akwam\.dl365s\.com[^"]+)"""")
    private val BOX_ALT = Regex("""alt="([^"]*)"""")
    private val BOX_QUALITY = Regex("""<span class="label quality">([^<]*)</span>""")
    private val OG_IMAGE = Regex("""property="og:image"\s+content="([^"]*)"""")
    private val OG_DESCRIPTION = Regex("""property="og:description"\s+content="([^"]*)"""")
    private val H1 = Regex("""<h1[^>]*>(.*?)</h1>""", RegexOption.DOT_MATCHES_ALL)

    /**
     * One page of akwam's listings, read from the page itself. Same shape as the sitemap
     * entries, plus the poster and the quality badge the listing shows.
     */
    fun parseListing(html: String): List<Entry> {
        val entries = ArrayList<Entry>()
        BOX.findAll(html).forEach { box ->
            val block = box.value
            val link = BOX_LINK.find(block)?.groupValues?.get(1) ?: return@forEach
            // The site ships a placeholder for lazy loading; it is not a cover.
            val poster = BOX_POSTER.find(block)?.groupValues?.get(1).orEmpty()
                .takeIf { !it.contains("placeholder") }.orEmpty()
            val alt = BOX_ALT.find(block)?.groupValues?.get(1).orEmpty()
            val title = alt.ifEmpty { link.substringAfterLast('/').replace('-', ' ') }.trim()
            if (title.isEmpty()) return@forEach
            entries.add(
                Entry(
                    url = link,
                    title = title,
                    year = 0,
                    cover = if (poster.isEmpty()) "" else poster,
                    quality = BOX_QUALITY.find(block)?.groupValues?.get(1)?.trim().orEmpty()
                )
            )
        }
        return entries.distinctBy { it.url }
    }

    /** A film's own page: the poster, the title, the synopsis and the quality badge. */
    data class Details(val title: String, val cover: String, val synopsis: String, val quality: String)

    fun parseDetails(html: String): Details = Details(
        title = H1.find(html)?.groupValues?.get(1)?.let { strip(it) }.orEmpty(),
        cover = OG_IMAGE.find(html)?.groupValues?.get(1).orEmpty(),
        synopsis = OG_DESCRIPTION.find(html)?.groupValues?.get(1)?.let { strip(it) }.orEmpty(),
        quality = ""
    )

    private fun strip(raw: String): String = raw
        .replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .trim()
}
