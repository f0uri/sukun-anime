package com.youssef.sukun.data.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * The resolver: one server that reads the sources for us, in front of the device path.
 *
 * It is an addition. A non-ok answer is a reason to fall back to the device path, never an
 * error to show: the app only stops looking when both have failed.
 *
 * Its address comes from the build secret, so this whole object is inert when the build has
 * no address. The titles parameter is mandatory because AniList refuses the server's egress
 * (403), so the server cannot look a show up by id: the id is only the key, and the names
 * are how it finds the show. The base title and the season title are sent together.
 */
object ResolverClient {

    /**
     * When the resolver last failed. While that is recent it is out of the path: his log has
     * a 502 on almost every request, and a tap must not pay for a call that cannot answer.
     * One success puts it back.
     */
    @Volatile
    private var failedAt = 0L

    private const val RETRY_MS = 15 * 60 * 1000L

    /** Enabled and not recently failing. */
    val usable: Boolean
        get() = enabled && (failedAt == 0L || System.currentTimeMillis() - failedAt > RETRY_MS)

    private fun failed() {
        failedAt = System.currentTimeMillis()
    }

    private fun answered() {
        failedAt = 0L
    }

    private val client = OkHttpClient.Builder().dns(com.youssef.sukun.data.net.DohDns)
        .callTimeout(45, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    val enabled: Boolean get() = ResolverConfig.enabled

    /** The id a resolver row carries, so a tap knows to ask the resolver by number. */
    const val SOURCE_ID = "resolver"

    /** The names, base first, as the server wants them: pipe-separated and encoded. */
    fun titlesParam(titles: List<String>): String =
        titles.map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(3)
            .joinToString("|")
            .let { java.net.URLEncoder.encode(it, "UTF-8") }

    fun episodesUrl(base: String, anilistId: Int, titles: List<String>, count: Int): String =
        "$base/v1/shows/$anilistId/episodes?titles=${titlesParam(titles)}&count=${count.coerceAtLeast(1)}"

    fun streamsUrl(
        base: String,
        anilistId: Int,
        episode: Int,
        titles: List<String>,
        count: Int
    ): String = "$base/v1/shows/$anilistId/episodes/$episode/streams" +
        "?titles=${titlesParam(titles)}&count=${count.coerceAtLeast(1)}"

    /** The outcome block every answer carries: whether it worked, why, and who answered. */
    class Outcome(val ok: Boolean, val code: String, val source: String, val lines: List<String>) {
        /** One Diagnostics line: the code, the source that answered, then each attempt. */
        fun summary(): String {
            val head = (if (ok) "ok" else code) + (if (source.isBlank()) "" else " via $source")
            return if (lines.isEmpty()) head else head + " · " + lines.joinToString(" · ")
        }
    }

    fun parseOutcome(body: String): Outcome {
        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: return Outcome(false, "unreadable", "", emptyList())
        val outcome = json.optJSONObject("outcome")
            ?: return Outcome(false, "no_outcome", "", emptyList())
        val attempts = outcome.optJSONArray("attempts")
        val lines = ArrayList<String>()
        if (attempts != null) {
            for (index in 0 until attempts.length()) {
                val item = attempts.optJSONObject(index) ?: continue
                val source = item.optString("source")
                val code = item.optString("code")
                val detail = item.optString("detail")
                lines.add(
                    if (detail.isEmpty()) "$source=$code" else "$source=$code ($detail)"
                )
            }
        }
        return Outcome(
            ok = outcome.optBoolean("ok", false),
            code = outcome.optString("code").ifEmpty { "unknown" },
            source = outcome.optString("source"),
            lines = lines
        )
    }

    /** The episodes the server found, as number to label. Empty when it found none. */
    fun parseEpisodes(body: String): List<Pair<Int, String>> {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val array = json.optJSONArray("episodes") ?: return emptyList()
        val rows = ArrayList<Pair<Int, String>>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val number = item.optInt("number", 0)
            if (number <= 0) continue
            val title = item.optString("title").ifEmpty { "الحلقة $number" }
            rows.add(number to title)
        }
        return rows.sortedBy { it.first }
    }

    /** The first stream that is a media address, since some answers are only a host page. */
    fun parseStream(body: String): Triple<String, String, Boolean>? {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val array: JSONArray = json.optJSONArray("streams") ?: return null
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val url = item.optString("url")
            if (!MEDIA.containsMatchIn(url)) continue
            val hls = url.contains(".m3u8")
            return Triple(url, item.optString("quality"), hls)
        }
        return null
    }

    suspend fun episodes(
        anilistId: Int,
        titles: List<String>,
        count: Int
    ): Pair<List<Pair<Int, String>>, Outcome>? = withContext(Dispatchers.IO) {
        val base = ResolverConfig.baseUrl ?: return@withContext null
        val body = get(episodesUrl(base, anilistId, titles, count)) ?: run {
            failed()
            return@withContext null
        }
        val outcome = parseOutcome(body)
        NetLog.note("resolver episodes: " + outcome.summary())
        if (!outcome.ok) {
            failed()
            return@withContext null
        }
        answered()
        parseEpisodes(body) to outcome
    }

    suspend fun stream(
        anilistId: Int,
        episode: Int,
        titles: List<String>,
        count: Int
    ): Triple<String, String, Boolean>? = withContext(Dispatchers.IO) {
        val base = ResolverConfig.baseUrl ?: return@withContext null
        val body = get(streamsUrl(base, anilistId, episode, titles, count)) ?: run {
            failed()
            return@withContext null
        }
        val outcome = parseOutcome(body)
        NetLog.note("resolver streams: " + outcome.summary())
        if (!outcome.ok) {
            failed()
            return@withContext null
        }
        answered()
        parseStream(body)
    }

    /** Work that must never touch the screen path: a POST that is only a gift. */
    private val poster = kotlinx.coroutines.CoroutineScope(
        Dispatchers.IO + kotlinx.coroutines.SupervisorJob()
    )

    /**
     * Hands a list the phone read to the resolver, so every device gets it.
     *
     * Fire and forget, on purpose: it runs off the screen path, nothing awaits it, and a
     * failure is one Diagnostics line. A resolver that is down can never change what he
     * sees, because he already has the list by the time this is called.
     */
    fun postEpisodes(
        anilistId: Int,
        source: String,
        ref: String,
        title: String,
        episodes: List<com.youssef.sukun.data.source.SourceEpisode>
    ) {
        val base = ResolverConfig.baseUrl ?: return
        if (anilistId <= 0 || episodes.isEmpty()) return
        poster.launch {
            runCatching {
                val payload = episodePayload(source, ref, title, episodes)
                val request = Request.Builder()
                    .url("$base/v1/shows/$anilistId/episodes")
                    .post(payload.toRequestBody(JSON_BODY))
                    .build()
                client.newCall(request).execute().use { response ->
                    NetLog.note(
                        "resolver post: " + response.code + " for " + episodes.size + " rows"
                    )
                }
            }.onFailure {
                NetLog.note("resolver post failed: " + (it.message ?: "unknown"))
            }
        }
    }

    /** The exact body the resolver stores, built where a test can read it. */
    internal fun episodePayload(
        source: String,
        ref: String,
        title: String,
        episodes: List<com.youssef.sukun.data.source.SourceEpisode>
    ): String = JSONObject().apply {
        put("source", source)
        put("ref", ref)
        put("title", title)
        put(
            "episodes",
            JSONArray().apply {
                episodes.forEach { row ->
                    put(
                        JSONObject().apply {
                            put("number", row.number)
                            put("title", row.title)
                            put("ref", row.key)
                        }
                    )
                }
            }
        )
    }.toString()

    private fun get(url: String): String? = runCatching {
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            NetLog.note("resolver http " + response.code + " " + url.substringAfterLast('/').take(60))
            if (!response.isSuccessful) null else body
        }
    }.getOrNull()

    private val JSON_BODY = "application/json; charset=utf-8".toMediaType()

    private val MEDIA = Regex("""\.(mp4|m3u8)($|\?)""", RegexOption.IGNORE_CASE)
}
