package com.youssef.sukun.data.net

import android.content.Context
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.OkHttpClient
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory

/**
 * akwam's media hosts serve their leaf certificate only, with no intermediate, so a strict
 * client rejects them. The intermediate is bundled instead of relaxing trust: the chain is
 * then validated properly against the system roots, and nothing else is accepted.
 */
object AkwamHttp {

    private var client: OkHttpClient? = null

    fun client(context: Context): OkHttpClient {
        client?.let { return it }
        val built = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .sslSocketFactory(context.sslContext().socketFactory, context.trustManager())
            .build()
        client = built
        return built
    }

    /** The player fetches the media through the same trust, so a film plays as it loads. */
    fun dataSource(context: Context): OkHttpDataSource.Factory =
        OkHttpDataSource.Factory(client(context))

    private fun Context.sslContext(): SSLContext {
        val context = SSLContext.getInstance("TLS")
        context.init(null, arrayOf(trustManager()), null)
        return context
    }

    private fun Context.trustManager(): javax.net.ssl.X509TrustManager {
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, null) }
        // System roots first, then the one intermediate akwam's hosts omit.
        val system = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(null as KeyStore?) }
        var index = 0
        for (manager in system.trustManagers) {
            if (manager is javax.net.ssl.X509TrustManager) {
                manager.acceptedIssuers.forEach { issuer -> store.setCertificateEntry("ca${index++}", issuer) }
            }
        }
        val bundled = runCatching {
            resources.openRawResource(com.youssef.sukun.R.raw.dl365s_intermediate).use { stream ->
                CertificateFactory.getInstance("X.509").generateCertificate(stream) as X509Certificate
            }
        }.getOrNull()
        if (bundled != null) store.setCertificateEntry("dl365s-intermediate", bundled)
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(store)
        return factory.trustManagers.filterIsInstance<javax.net.ssl.X509TrustManager>().first()
    }
}
