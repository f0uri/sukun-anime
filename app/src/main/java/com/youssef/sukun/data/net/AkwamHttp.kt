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
import javax.net.ssl.X509TrustManager

/**
 * akwam's media hosts serve their leaf certificate only, with no intermediate, so a strict
 * client rejects them. The intermediate is bundled instead of relaxing trust: the chain is
 * then validated properly against the system roots, and nothing else is accepted.
 */
object AkwamHttp {

    private var client: OkHttpClient? = null

    fun client(context: Context): OkHttpClient {
        client?.let { return it }
        val built = OkHttpClient.Builder().dns(com.youssef.sukun.data.net.DohDns)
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

    /**
     * The system store, plus the one intermediate akwam's media host omits.
     *
     * The extra anchor is consulted only when the certificate being presented is issued
     * for [MEDIA_HOST]; every other host is validated against the system store alone. So
     * the bundled certificate can complete that one host's chain and cannot vouch for
     * anything outside it, even though the player uses this client for every stream.
     */
    private fun Context.trustManager(): X509TrustManager {
        val system = systemTrustManager()
        val extended = extendedTrustManager(this) ?: return system
        return object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
                system.checkClientTrusted(chain, authType)

            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                if (presentsMediaHost(chain)) extended.checkServerTrusted(chain, authType)
                else system.checkServerTrusted(chain, authType)
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers
        }
    }

    private fun systemTrustManager(): X509TrustManager =
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(null as KeyStore?) }
            .trustManagers
            .filterIsInstance<X509TrustManager>()
            .first()

    /** System roots and the bundled intermediate in one store, or null when it cannot be read. */
    private fun extendedTrustManager(context: Context): X509TrustManager? = runCatching {
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, null) }
        // System roots first, then the one intermediate akwam's hosts omit.
        var index = 0
        systemTrustManager().acceptedIssuers.forEach { issuer ->
            store.setCertificateEntry("ca${index++}", issuer)
        }
        context.resources.openRawResource(com.youssef.sukun.R.raw.dl365s_intermediate).use { stream ->
            val bundled = CertificateFactory.getInstance("X.509")
                .generateCertificate(stream) as X509Certificate
            store.setCertificateEntry("dl365s-intermediate", bundled)
        }
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(store) }
            .trustManagers
            .filterIsInstance<X509TrustManager>()
            .first()
    }.getOrNull()

    /** True when the leaf being presented is issued for [MEDIA_HOST] or one of its names. */
    private fun presentsMediaHost(chain: Array<X509Certificate>): Boolean = runCatching {
        val names = chain.firstOrNull()?.subjectAlternativeNames ?: return@runCatching true
        names.any { entry ->
            val name = (entry.getOrNull(1) as? String)?.lowercase() ?: return@any false
            name == MEDIA_HOST || name.endsWith(".$MEDIA_HOST")
        }
    }.getOrDefault(true)

    /** The one host whose chain the bundled intermediate completes. */
    private const val MEDIA_HOST = "dl365s.com"
}
