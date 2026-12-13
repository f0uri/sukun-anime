package com.youssef.sukun.data.net

/**
 * The clearance a challenged site hands out, and the states a browser read can end in.
 *
 * Cloudflare's challenge is passed by a browser, and what it leaves behind is a
 * `cf_clearance` cookie bound to the address and the user agent that earned it. So the one
 * thing that means "past the challenge" is a new value for that cookie. A page having
 * finished loading does not mean it: the interstitial finishes loading too, and that is
 * exactly what made a challenged read look like an empty list.
 */
object Clearance {

    const val COOKIE = "cf_clearance"

    /** mihon's own solve window. Past this, the challenge is reported, not retried. */
    const val SOLVE_MS = 30_000L

    /** How often the cookie is re-read while a challenge is up. */
    const val POLL_MS = 700L

    /** The value of one cookie inside a `Cookie`/`Set-Cookie` header, or null. */
    fun value(header: String?, name: String = COOKIE): String? = header.orEmpty()
        .split(';')
        .map { it.trim() }
        .firstOrNull { it.startsWith(name + "=") }
        ?.substringAfter('=')
        ?.takeIf { it.isNotBlank() }

    /** True when a clearance now exists that was not there, or not the same, before. */
    fun earned(before: String?, after: String?): Boolean {
        val now = value(after) ?: return false
        return now != value(before)
    }

    /** Cloudflare says so in its own header; nothing else may be read as a challenge. */
    fun isChallenge(headers: Map<String, String>): Boolean = headers.entries
        .firstOrNull { it.key.equals("cf-mitigated", true) }
        ?.value
        ?.contains("challenge", true) == true

    /**
     * What a read ended as.
     *
     * [Challenged] is a state of its own, never an empty result: a challenged page has no
     * list to show, and saying "nothing here" about it is the lie that put a nine-episode
     * list on a show that has eleven.
     */
    sealed class Outcome {
        data class Loaded(val body: String) : Outcome()
        data class Challenged(val host: String) : Outcome()
        object Empty : Outcome()
        object TimedOut : Outcome()
        data class Failed(val reason: String) : Outcome()
    }
}
