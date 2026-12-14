package com.youssef.sukun.data.source

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The episode list each show already resolved, kept between opens.
 *
 * Resolving a list means loading a page in the browser, which is slow, and the same show is
 * opened again and again. A list that was resolved once is shown straight away, and the
 * hourly refresh is what tops it up, so the list is stable between refreshes instead of
 * being resolved again on every open.
 *
 * The rows are the source's own: each one keeps the address it was resolved with, so a tap
 * still plays exactly the row that was tapped.
 */
object EpisodeListCache {

    /** One show's resolved list, with what is needed to play a row without asking again. */
    class Entry(
        val showKey: String,
        val sourceId: String,
        val showId: String,
        val showTitle: String,
        val titles: List<String>,
        val rows: List<SourceEpisode>,
        val at: Long
    )

    /** The shows kept: enough for the ones he actually opens, and bounded on disk. */
    private const val LIMIT = 150

    /**
     * The shape of a stored list. Bumped when a stored list can no longer be trusted.
     *
     * 2: before this, a show whose witanime search page named no result was stored under the
     * first show link on that page, which was usually Frieren. Those entries are still on his
     * phone and fixing the lookup would not have touched them, so they are dropped on read.
     */
    private const val VERSION = 2

    private var loaded = false
    private val entries = LinkedHashMap<String, Entry>()

    private fun file(context: Context): File = File(context.filesDir, "episode-lists.json")

    @Synchronized
    fun get(context: Context, showKey: String): Entry? {
        load(context)
        return entries[showKey]
    }

    @Synchronized
    fun all(context: Context): List<Entry> {
        load(context)
        return entries.values.toList()
    }

    /**
     * Whether a list that just arrived may replace the one already held: only when it is at
     * least as complete. A single short capture must never become the truth for a show.
     */
    fun wins(held: Int, arriving: Int): Boolean = arriving >= held

    /**
     * Whether an arriving list may replace the one held, which is not only about size.
     *
     * Two different questions, kept apart on purpose:
     *
     *  - A held list whose own title agrees with none of the names the entry was searched with
     *    is provably another show's. Frieren's 28 rows were kept for every show they were
     *    misfiled under, and no correct list of two rows could displace them, so that one is
     *    not a fuller list, it is the wrong one, and anything may replace it.
     *  - Otherwise the held list is this show's, and only a list of the same show that is at
     *    least as complete may replace it. When the arriving list cannot be proven to be this
     *    show either, the list he already has stays: a stale list he can open is better than a
     *    rebuild that hangs, and a short capture must never become the truth for a show.
     */
    fun wins(held: Entry, arriving: Entry): Boolean {
        val heldIsThisShow = held.titles.isEmpty() || held.titles.any { agrees(it, held.showTitle) }
        if (!heldIsThisShow) return true
        if (arriving.rows.size < held.rows.size) return false
        if (held.showTitle.equals(arriving.showTitle, ignoreCase = true)) return true
        return held.titles.any { agrees(it, arriving.showTitle) }
    }

    @Synchronized
    fun put(context: Context, entry: Entry) {
        load(context)
        val held = entries[entry.showKey]
        if (held != null && !wins(held, entry)) {
            // A list only wins when it is at least as complete as the one already held. A
            // short capture must never overwrite a fuller one, or a single bad read becomes
            // the truth for that show until something longer comes along.
            com.youssef.sukun.data.net.NetLog.note(
                "lists " + entry.showKey + ": kept " + held.rows.size +
                    " rows, ignored " + entry.rows.size
            )
            return
        }
        entries.remove(entry.showKey)
        entries[entry.showKey] = entry
        while (entries.size > LIMIT) {
            val oldest = entries.keys.firstOrNull() ?: break
            entries.remove(oldest)
        }
        save(context)
    }

    @Synchronized
    fun clear(context: Context) {
        entries.clear()
        loaded = true
        runCatching { file(context).delete() }
    }

    private fun load(context: Context) {
        if (loaded) return
        loaded = true
        runCatching {
            val raw = file(context).takeIf { it.exists() }?.readText() ?: return
            val array = JSONArray(raw)
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                // A list written by an older build is not trusted: it may be another show's.
                if (item.optInt("v", 1) < VERSION) continue
                val key = item.optString("k")
                if (key.isEmpty()) continue
                val titles = item.optJSONArray("t")?.let { list ->
                    (0 until list.length()).mapNotNull { list.optString(it).takeIf { s -> s.isNotEmpty() } }
                }.orEmpty()
                val rows = item.optJSONArray("r")?.let { list ->
                    (0 until list.length()).mapNotNull { position ->
                        val row = list.optJSONObject(position) ?: return@mapNotNull null
                        val rowKey = row.optString("key")
                        if (rowKey.isEmpty()) return@mapNotNull null
                        SourceEpisode(
                            number = row.optInt("n", position + 1),
                            title = row.optString("ti"),
                            key = rowKey
                        )
                    }
                }.orEmpty()
                if (rows.isEmpty()) continue
                // The one check that makes a format bump unnecessary next time: an entry keeps
                // the names it was searched with, so a list whose show title matches none of
                // those names is provably another show's, and only that one is dropped.
                val showTitle = item.optString("st")
                if (titles.isNotEmpty() && showTitle.isNotEmpty() &&
                    !titles.any { agrees(it, showTitle) }
                ) {
                    com.youssef.sukun.data.net.NetLog.note(
                        "lists " + key + ": dropped, it was filed under " + showTitle.take(40)
                    )
                    continue
                }
                entries[key] = Entry(
                    showKey = key,
                    sourceId = item.optString("s"),
                    showId = item.optString("si"),
                    showTitle = item.optString("st"),
                    titles = titles,
                    rows = rows,
                    at = item.optLong("at", 0L)
                )
            }
        }
    }

    /** Whether a stored show title is one of the names that list was searched with. */
    private fun agrees(title: String, showTitle: String): Boolean {
        val one = Catalogue.normalised(title)
        val other = Catalogue.normalised(showTitle)
        if (one.length < 3 || other.length < 3) return true
        if (one.contains(other) || other.contains(one)) return true
        // Two names in different scripts cannot be compared, and treating that as a misfiling
        // dropped good lists: an Arabic source title filed against English AniList names is the
        // ordinary case on this catalogue, and losing the entry costs a full cold walk. The
        // misfiling this check exists for - a foreign row inside one script - is still caught.
        val latin = Regex("[A-Za-z]")
        return latin.containsMatchIn(one) != latin.containsMatchIn(other)
    }

    private fun save(context: Context) {
        runCatching {
            val array = JSONArray()
            entries.values.forEach { entry ->
                array.put(
                    JSONObject().apply {
                        put("v", VERSION)
                        put("k", entry.showKey)
                        put("s", entry.sourceId)
                        put("si", entry.showId)
                        put("st", entry.showTitle)
                        put("at", entry.at)
                        put("t", JSONArray(entry.titles))
                        put(
                            "r",
                            JSONArray().apply {
                                entry.rows.forEach { row ->
                                    put(
                                        JSONObject().apply {
                                            put("n", row.number)
                                            put("ti", row.title)
                                            put("key", row.key)
                                        }
                                    )
                                }
                            }
                        )
                    }
                )
            }
            file(context).writeText(array.toString())
        }
    }
}
