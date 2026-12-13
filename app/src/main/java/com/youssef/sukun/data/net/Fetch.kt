package com.youssef.sukun.data.net

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * One plain GET, recorded in [NetLog] with everything that explains a refusal: the status,
 * the byte count, and the head of the body when the site answers with something other than
 * 2xx. Before this, a Cloudflare page, a 403 and a dead network all arrived as a silent
 * null and the next report could only guess which one it had been.
 */
object Fetch {

    const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0.0.0 Mobile Safari/537.36"

    fun text(
        client: OkHttpClient,
        url: String,
        label: String,
        headers: Map<String, String> = emptyMap()
    ): String? {
        val id = NetLog.start(url, "GET", label)
        val builder = Request.Builder().url(url).header("User-Agent", UA).get()
        headers.forEach { (name, value) -> builder.header(name, value) }
        var status = 0
        var bytes = 0L
        var error = ""
        val body = runCatching {
            client.newCall(builder.build()).execute().use { response ->
                status = response.code
                if (!response.isSuccessful) {
                    error = "HTTP " + response.code + ": " + head(response)
                    return@use null
                }
                response.body?.string()?.also { bytes = it.length.toLong() }
            }
        }.onFailure {
            error = it.javaClass.simpleName + ": " + (it.message ?: "")
        }.getOrNull()
        NetLog.finish(id, status, bytes, error)
        return body
    }

    /** The first 200 bytes of a failed body, on one line. */
    private fun head(response: Response): String = runCatching {
        val source = response.body?.source() ?: return ""
        source.request(200L)
        val buffer = source.buffer.clone()
        buffer.readUtf8(minOf(200L, buffer.size))
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(200)
    }.getOrDefault("")
}
