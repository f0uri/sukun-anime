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

    data class Entry(val url: String, val title: String, val year: Int, val cover: String = "")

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
                }
            )
        }
    }
}
