package com.youssef.sukun

import android.app.Application
import android.content.Context
import com.youssef.sukun.util.LocaleHelper
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.ImageLoader
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath

class AnimeRadarApplication : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LocaleHelper.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()

        // Every source reads its pages in the browser from now on.
        com.youssef.sukun.data.source.Sources.attach(this)

        // Says in Diagnostics whether this build carries a resolver address or not.
        com.youssef.sukun.data.net.ResolverConfig.log()

        // Once an hour: new posts, new films, and the episode lists already known topped up.
        com.youssef.sukun.data.refresh.HourlyRefresh.schedule(this)

        // A crash leaves its trace in the app's own storage instead of vanishing.
        com.youssef.sukun.util.CrashLog.install(this)

        // Preload the tap click sound so the first tap already plays it
        com.youssef.sukun.util.ClickSound.init(this)

        // Initialize Coil with OkHttp (no logging interceptor: it logged full
        // response bodies even in release builds, and logging-interceptor is
        // debugImplementation-only so it must not be referenced here)
        val okHttpClient = OkHttpClient.Builder().dns(com.youssef.sukun.data.net.DohDns).build()

        SingletonImageLoader.setSafe {
            ImageLoader.Builder(it)
                .components {
                    add(OkHttpNetworkFetcherFactory(okHttpClient))
                }
                // Smooth scrolling on slow connections: generous memory
                // cache for poster rails + a big disk cache so posters
                // are not re-downloaded every session.
                .memoryCache {
                    MemoryCache.Builder()
                        .maxSizePercent(it, 0.25)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(it.cacheDir.resolve("image_cache").toOkioPath())
                        .maxSizeBytes(250L * 1024 * 1024)
                        .build()
                }
                .build()
        }
    }
}
