package com.youssef.sukun.data.refresh

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.youssef.sukun.data.net.NetLog
import com.youssef.sukun.data.source.AkwamSource
import com.youssef.sukun.data.source.EpisodeListCache
import com.youssef.sukun.data.source.Sources
import com.youssef.sukun.data.source.Streams
import java.util.concurrent.TimeUnit

/**
 * Once an hour: the site's own page indexes again, and the episode lists that are already
 * known topped up.
 *
 * A list he has already seen is kept, so a show is not resolved again on every open; this is
 * what makes it new. The top-up is bounded per run, oldest first, because resolving a list
 * means loading a page in the browser and a hundred of those is not an hour's work, it is a
 * battery complaint. Each run takes the ones that have waited longest, so everything cycles.
 */
class HourlyRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        Sources.attach(context)

        // New posts on the anime side: the next read sees whatever was published.
        Sources.refresh()

        // New films and series: the site's own page index, rewritten on disk when the whole
        // refresh succeeds.
        val films = runCatching { AkwamSource(context).refresh() }.getOrNull()
        NetLog.note("hourly: films in the catalogue " + (films?.size ?: 0))

        val cached = EpisodeListCache.all(context).sortedBy { it.at }
        var topped = 0
        for (entry in cached.take(TOP_UP_PER_RUN)) {
            val found = runCatching { Streams.episodeList(entry.titles, entry.rows.size) }
                .getOrNull() ?: continue
            if (found.episodes.isEmpty()) continue
            // Never write a base-show list as if it were the entry's own: that is how a five-row
            // approximate list replaced a correct twenty-eight-row one, once an hour.
            if (found.approximate) continue
            EpisodeListCache.put(
                context,
                EpisodeListCache.Entry(
                    showKey = entry.showKey,
                    sourceId = found.sourceId,
                    showId = found.show.id,
                    showTitle = found.show.title,
                    titles = entry.titles,
                    rows = found.episodes,
                    at = System.currentTimeMillis()
                )
            )
            topped++
        }
        NetLog.note("hourly: lists topped up " + topped + " of " + cached.size)
        return Result.success()
    }

    private companion object {
        const val TOP_UP_PER_RUN = 8
    }
}

object HourlyRefresh {

    private const val WORK = "sukun-hourly-refresh"

    /** One job, replaced rather than stacked, so the app can call this on every start. */
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<HourlyRefreshWorker>(1, TimeUnit.HOURS).build()
        runCatching {
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
