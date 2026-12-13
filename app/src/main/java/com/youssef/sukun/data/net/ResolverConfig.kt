package com.youssef.sukun.data.net

/**
 * The resolver's address, as the build received it.
 *
 * It comes from the RESOLVER_BASE_URL repository secret at build time and is never written
 * into the source. When the secret is absent the build still succeeds, this reads null, and
 * the resolver is off: the app keeps using the device-side path it uses today. The resolver
 * is an addition until a stream is confirmed through it, not a replacement.
 */
object ResolverConfig {

    /** A usable address, or null. Anything that is not an http(s) URL counts as absent. */
    fun parse(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (!value.startsWith("http://") && !value.startsWith("https://")) return null
        return value.trimEnd('/')
    }

    val baseUrl: String? = parse(
        runCatching { com.youssef.sukun.BuildConfig.RESOLVER_BASE_URL }.getOrNull()
    )

    val enabled: Boolean get() = baseUrl != null

    /** One line at start, so a build with or without the secret says which it is. */
    fun log() {
        NetLog.note(
            "resolver: " + (if (enabled) "enabled" else "disabled, the device path is the one in use")
        )
    }
}
