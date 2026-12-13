package com.youssef.sukun.data.net

/**
 * The last network operations, kept in memory so a failure can be read instead of guessed
 * at. Nothing is uploaded anywhere; the list is shown in Settings and can be copied.
 */
object NetLog {

    data class Entry(
        val url: String,
        val method: String,
        val status: Int,
        val elapsedMs: Long,
        val bytes: Long,
        val error: String,
        val client: String,
        val at: Long
    )

    private const val LIMIT = 30
    private val entries = ArrayDeque<Entry>()

    fun record(entry: Entry) {
        synchronized(entries) {
            entries.addFirst(entry)
            while (entries.size > LIMIT) entries.removeLast()
        }
    }

    fun snapshot(): List<Entry> = synchronized(entries) { entries.toList() }

    fun asText(): String = snapshot().joinToString("\n") { entry ->
        buildString {
            append(entry.method).append(' ').append(entry.url)
            append(" -> ").append(if (entry.status == 0) "-" else entry.status.toString())
            append(" in ").append(entry.elapsedMs).append(" ms")
            append(", ").append(entry.bytes).append(" B")
            append(", ").append(entry.client)
            if (entry.error.isNotEmpty()) append(", ").append(entry.error)
        }
    }
}
