package com.youssef.sukun.data.net

/**
 * The last network operations, kept in memory so a failure can be read instead of guessed
 * at. An operation is recorded the moment it starts, before anything is awaited, so a call
 * that never returns still shows up as pending with its elapsed time.
 */
object NetLog {

    data class Entry(
        val id: Long,
        val url: String,
        val method: String,
        val status: Int,
        val startedAt: Long,
        val finishedAt: Long,
        val bytes: Long,
        val error: String,
        val client: String
    ) {
        val pending: Boolean get() = finishedAt == 0L
        val elapsedMs: Long
            get() = (if (finishedAt == 0L) System.currentTimeMillis() else finishedAt) - startedAt
    }

    /**
     * How much of the recent past Diagnostics keeps.
     *
     * Thirty was too few: one tap walks four sources, and each one leaves several lines, so
     * the first source of the chain fell out of the buffer before anyone could read it. A
     * paste that is missing a source is worse than no paste, because it looks complete.
     */
    private const val LIMIT = 80
    private val entries = ArrayDeque<Entry>()
    private var nextId = 1L

    fun start(url: String, method: String, client: String): Long = synchronized(entries) {
        val id = nextId++
        entries.addFirst(
            Entry(
                id = id,
                url = url,
                method = method,
                status = 0,
                startedAt = System.currentTimeMillis(),
                finishedAt = 0L,
                bytes = 0L,
                error = "",
                client = client
            )
        )
        while (entries.size > LIMIT) entries.removeLast()
        id
    }

    fun finish(id: Long, status: Int, bytes: Long, error: String) {
        synchronized(entries) {
            val index = entries.indexOfFirst { it.id == id }
            if (index < 0) return
            val entry = entries.elementAt(index)
            entries[index] = entry.copy(
                status = status,
                bytes = bytes,
                error = error,
                finishedAt = System.currentTimeMillis()
            )
        }
    }

    fun snapshot(): List<Entry> = synchronized(entries) { entries.toList() }

    /** A line for Diagnostics that is not a request: what a browser pass saw, for instance. */
    fun note(text: String) {
        synchronized(entries) {
            entries.addFirst(
                Entry(
                    id = nextId++,
                    url = text,
                    method = "NOTE",
                    status = 0,
                    startedAt = System.currentTimeMillis(),
                    finishedAt = System.currentTimeMillis(),
                    bytes = 0L,
                    error = "",
                    client = "app"
                )
            )
            while (entries.size > LIMIT) entries.removeLast()
        }
    }

    fun asText(): String = snapshot().joinToString("\n") { entry ->
        buildString {
            append(entry.method).append(' ').append(entry.url)
            append(" -> ").append(if (entry.status == 0) "-" else entry.status.toString())
            append(" in ").append(entry.elapsedMs).append(" ms")
            if (entry.pending) append(" (pending)")
            append(", ").append(entry.bytes).append(" B")
            append(", ").append(entry.client)
            if (entry.error.isNotEmpty()) append(", ").append(entry.error)
        }
    }
}
