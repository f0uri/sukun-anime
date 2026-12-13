package com.youssef.sukun.ui.watch

import com.youssef.sukun.data.source.Catalogue
import com.youssef.sukun.data.source.SourceShow
import com.youssef.sukun.data.source.StreamSource
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The films screen's load, taken out of the composable so it can be run in a test.
 *
 * The rule it exists to keep: the screen always leaves the loading state with a message.
 * A source that throws, a source that answers with nothing, and a source that never answers
 * all end the same way, and the watchdog is what covers the last one. Before this, the
 * screen could sit on «جارٍ التحميل» forever.
 */
object CatalogueLoad {

    const val WATCHDOG_MS = 20_000L
    const val FAILED = "تعذر التحميل"
    const val NOTHING = "لا يوجد شيء هنا"

    data class Outcome(
        val entries: List<Pair<StreamSource, SourceShow>>,
        val message: String?
    )

    suspend fun run(
        sources: List<StreamSource>,
        watchdogMs: Long = WATCHDOG_MS
    ): Outcome {
        val loaded = ArrayList<Pair<StreamSource, SourceShow>>()
        var failed = false
        var timedOut = false
        coroutineScope {
            val work = launch {
                for (source in sources) {
                    if (source.browserOnly) continue
                    // A source call cannot throw past this point, and each one is bounded
                    // by its own client timeouts.
                    val shows = runCatching { source.catalogue() }.getOrNull()
                    if (shows == null) {
                        failed = true
                        continue
                    }
                    shows.filter { it.episodes > 0 }.forEach { loaded.add(source to it) }
                }
            }
            val watchdog = launch {
                delay(watchdogMs)
                if (work.isActive) {
                    timedOut = true
                    work.cancel()
                }
            }
            work.join()
            watchdog.cancel()
        }
        if (timedOut) return Outcome(emptyList(), FAILED)
        val entries = Catalogue.merge(loaded)
        val message = when {
            entries.isNotEmpty() -> null
            failed -> FAILED
            else -> NOTHING
        }
        return Outcome(entries, message)
    }
}
