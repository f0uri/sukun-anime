package com.youssef.sukun.data.net

import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * A name lookup that survives a resolver that lies.
 *
 * On his network an anime host answers "no address" from the system resolver while the site
 * itself is up and serving: the block is by name, at the ISP's resolver, which is why the same
 * address answers from anywhere else. So the system resolver stays the normal path, and only a
 * name it cannot resolve is asked again over DNS-over-HTTPS, which that block does not touch.
 *
 * The two failures are kept apart on purpose. A name that DoH resolves is a block, and the app
 * carries on. A name that neither resolver knows is gone, and the request fails as it should,
 * because "blocked" and "gone" are different answers and the next report has to tell them apart.
 */
object DohDns : Dns {

    private const val ENDPOINT = "https://cloudflare-dns.com/dns-query"

    /** A name DoH answered is kept this long, so one lookup serves a whole session. */
    private const val TTL_MS = 5 * 60 * 1000L

    private val cache = ConcurrentHashMap<String, Pair<List<InetAddress>, Long>>()

    /**
     * The resolver's own host, resolved without asking anyone.
     *
     * Without this the fallback needs DNS to reach DNS: cloudflare-dns.com went through the
     * system resolver first, so a network that blocks that name by name took the resolver down
     * with the site it was meant to rescue. These are Cloudflare's published addresses and its
     * certificate covers the name, so connecting to the address and sending the name works.
     */
    private val BOOTSTRAP = mapOf(
        "cloudflare-dns.com" to listOf("1.1.1.1", "1.0.0.1"),
        "dns.google" to listOf("8.8.8.8", "8.8.4.4")
    )

    private val bootstrap = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val fixed = BOOTSTRAP[hostname]
            if (fixed != null) return fixed.map { InetAddress.getByName(it) }
            return Dns.SYSTEM.lookup(hostname)
        }
    }

    /**
     * This client must not use [DohDns] for anything but the resolver's own host: a blocked
     * name would recurse, so it resolves through [bootstrap] instead.
     */
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(bootstrap)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val system = runCatching { Dns.SYSTEM.lookup(hostname) }.getOrNull()
        if (!system.isNullOrEmpty()) return system
        val kept = cache[hostname]?.let { (addresses, at) ->
            addresses.takeIf { System.currentTimeMillis() - at < TTL_MS }
        }
        if (!kept.isNullOrEmpty()) return kept
        val started = System.currentTimeMillis()
        val resolved = runCatching { query(hostname) }.getOrNull().orEmpty()
        if (resolved.isNotEmpty()) {
            cache[hostname] = resolved to System.currentTimeMillis()
            NetLog.note(
                "dns " + hostname + ": the system resolver had no address, DoH gave " +
                    resolved.first().hostAddress + " in " +
                    (System.currentTimeMillis() - started) + " ms"
            )
            return resolved
        }
        NetLog.note("dns " + hostname + ": no address from the system resolver or from DoH")
        throw UnknownHostException(hostname + ": no address from the system resolver or from DoH")
    }

    /**
     * Whether the system resolver knows this name at all, without asking DoH.
     *
     * A WebView has no custom resolver, so a page read in the browser can only fail on a name
     * the system cannot resolve - after a 25-second wait that the plain client would have
     * spent answering. This is the check that skips that wait.
     */
    fun systemKnows(hostname: String): Boolean =
        hostname.isNotBlank() && !runCatching { Dns.SYSTEM.lookup(hostname) }.getOrNull().isNullOrEmpty()

    /** The addresses DoH answers for a name, A first and then AAAA. */
    private fun query(hostname: String): List<InetAddress> {
        for ((type, number) in listOf("A" to 1, "AAAA" to 28)) {
            val body = runCatching {
                val request = Request.Builder()
                    .url(ENDPOINT + "?name=" + hostname + "&type=" + type)
                    .header("Accept", "application/dns-json")
                    .get()
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) null else response.body?.string()
                }
            }.getOrNull() ?: continue
            val addresses = parseAddresses(body, number)
            if (addresses.isNotEmpty()) return addresses
        }
        return emptyList()
    }

    /** The `data` values of the answers of one record type, as addresses. */
    internal fun parseAddresses(body: String?, type: Int): List<InetAddress> {
        if (body.isNullOrBlank()) return emptyList()
        val answers = runCatching { JSONObject(body).optJSONArray("Answer") }.getOrNull()
            ?: return emptyList()
        val found = ArrayList<InetAddress>(answers.length())
        for (index in 0 until answers.length()) {
            val item = answers.optJSONObject(index) ?: continue
            if (item.optInt("type", 0) != type) continue
            val data = item.optString("data")
            if (data.isEmpty()) continue
            // A literal address is parsed, never looked up, so this cannot recurse.
            runCatching { InetAddress.getByName(data) }.getOrNull()?.let { found.add(it) }
        }
        return found
    }
}
