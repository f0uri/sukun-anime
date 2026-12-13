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

    @Synchronized
    fun put(context: Context, entry: Entry) {
        load(context)
        val held = entries[entry.showKey]
        if (held != null && !wins(held.rows.size, entry.rows.size)) {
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

    private fun save(context: Context) {
        runCatching {
            val array = JSONArray()
            entries.values.forEach { entry ->
                array.put(
                    JSONObject().apply {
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
