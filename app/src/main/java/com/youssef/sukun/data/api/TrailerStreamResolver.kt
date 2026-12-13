package com.youssef.sukun.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * A direct video stream the app can hand to Media3/ExoPlayer.
 *
 * WebView video (Chromium's MSE pipeline) renders black frames with
 * working audio on some MediaTek devices; ExoPlayer's standard
 * MediaCodec path does not, so trailers are resolved to a real URL
 * here and played natively.
 */
data class TrailerStream(
    val url: String,
    val kind: Kind,
    /** Separate audio track URL for adaptive (video-only + audio-only) pairs. */
    val audioUrl: String? = null,
) {
    enum class Kind { PROGRESSIVE, HLS, DASH }
}

/**
 * Resolves a playable stream URL for an AniList trailer.
 *
 * - YouTube: talks to YouTube's own InnerTube "player" endpoint with
 *   several clients (ANDROID / IOS / WEB). ANDROID and IOS return plain
 *   progressive MP4 links — no signature or PO-token solving — and if all
 *   clients fail, the nocookie embed page's embedded player response is
 *   scraped as a last resort. No API key is used or needed.
 * - Dailymotion: reads the public player/metadata endpoint, which lists
 *   per-quality MP4 (and HLS) URLs.
 *
 * Every network call runs on [Dispatchers.IO]; call from a coroutine.
 */
object TrailerStreamResolver {

    private const val YOUTUBE_PLAYER_ENDPOINT =
        "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"
    private const val YOUTUBE_EMBED_URL = "https://www.youtube-nocookie.com/embed/"
    private const val DAILYMOTION_METADATA =
        "https://www.dailymotion.com/player/metadata/video/"

    private const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val http = OkHttpClient.Builder().dns(com.youssef.sukun.data.net.DohDns)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /** Resolves a stream for the given AniList trailer site. */
    suspend fun resolve(
        site: String?,
        videoId: String,
        fallbackTitle: String? = null,
    ): TrailerStream =
        withContext(Dispatchers.IO) {
            try {
                if (site == "dailymotion") {
                    resolveDailymotion(videoId)
                } else {
                    resolveYoutube(videoId)
                }
            } catch (primaryFailure: Exception) {
                // The AniList trailer ID can be region-locked, removed, or
                // bot-walled. Fall back to other trailer sources for the
                // same anime before giving up: Jikan promo videos first,
                // then a Dailymotion search (its streams are not walled).
                val title = fallbackTitle?.takeIf { it.isNotBlank() }
                    ?: throw primaryFailure
                resolveViaJikan(title, skipVideoId = videoId)
                    ?: resolveViaDailymotionSearch(title)
                    ?: throw primaryFailure
            }
        }

    // ===== Jikan fallback =====

    /**
     * Finds the anime on Jikan (MyAnimeList) by title and tries each of
     * its promo/trailer YouTube IDs until one resolves to a stream.
     */
    private fun resolveViaJikan(title: String, skipVideoId: String): TrailerStream? {
        return try {
            val searchUrl = "https://api.jikan.moe/v4/anime?limit=1&sfw&q=" +
                java.net.URLEncoder.encode(title, "UTF-8")
            val searchBody = httpGet(searchUrl) ?: return null
            val malId = json.parseToJsonElement(searchBody).jsonObject["data"]
                ?.let { it as? JsonArray }?.firstOrNull()
                ?.let { it as? JsonObject }?.get("mal_id")
                ?.let { it as? JsonPrimitive }?.contentOrNull?.toIntOrNull()
                ?: return null
            val videosBody = httpGet(
                "https://api.jikan.moe/v4/anime/$malId/videos"
            ) ?: return null
            val promos = json.parseToJsonElement(videosBody).jsonObject["data"]
                ?.let { it as? JsonObject }?.get("promo")
                ?.let { it as? JsonArray } ?: return null
            val youtubeIds = promos.mapNotNull { promo ->
                (promo as? JsonObject)?.get("trailer")
                    ?.let { it as? JsonObject }?.get("youtube_id")
                    ?.let { it as? JsonPrimitive }?.contentOrNull
            }.filter { it.isNotBlank() && it != skipVideoId }.distinct()
            for (youtubeId in youtubeIds) {
                try {
                    return resolveYoutube(youtubeId)
                } catch (e: Exception) {
                    // Try the next promo.
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    // ===== Dailymotion search fallback =====

    private fun resolveViaDailymotionSearch(title: String): TrailerStream? {
        return try {
            val query = java.net.URLEncoder.encode("$title trailer", "UTF-8")
            val body = httpGet(
                "https://api.dailymotion.com/videos?search=$query" +
                    "&fields=id,title&limit=5&sort=relevance"
            ) ?: return null
            val list = json.parseToJsonElement(body).jsonObject["list"]
                ?.let { it as? JsonArray } ?: return null
            for (entry in list) {
                val id = (entry as? JsonObject)?.get("id")
                    ?.let { it as? JsonPrimitive }?.contentOrNull ?: continue
                try {
                    return resolveDailymotion(id)
                } catch (e: Exception) {
                    // Try the next result.
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    private fun httpGet(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .build()
        return http.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body?.string() else null
        }
    }

    // ===== YouTube =====

    /**
     * InnerTube clients known to hand back unencrypted direct URLs
     * (no `n`-parameter or signature solving). ANDROID first: it serves
     * plain progressive MP4; IOS and WEB are fallbacks if one is blocked.
     */
    private data class Client(
        val name: String,
        val version: String,
        val clientNumber: String,
        val userAgent: String,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        val osName: String? = null,
        val osVersion: String? = null,
        val androidSdkVersion: Int? = null,
    )

    private val youtubeClients = listOf(
        // ANDROID/IOS first: verified 2026-12-11 they answer OK fast
        // with plain adaptive-format URLs (video-only + audio-only),
        // which pickStream pairs up. ANDROID_VR can hit a sign-in
        // wall, so it is a fallback now.
        Client(
            name = "ANDROID",
            version = "20.10.38",
            clientNumber = "3",
            userAgent = "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip",
            osName = "Android",
            osVersion = "14",
            androidSdkVersion = 34,
        ),
        Client(
            name = "IOS",
            version = "20.10.4",
            clientNumber = "5",
            userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 17_5 " +
                "like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148",
            deviceMake = "Apple",
            deviceModel = "iPhone16,2",
            osName = "iPhone",
            osVersion = "17.5.1.21F90",
        ),
        Client(
            name = "ANDROID_VR",
            version = "1.60.19",
            clientNumber = "28",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19 " +
                "(Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            osName = "Android",
            osVersion = "12L",
            androidSdkVersion = 32,
        ),
        Client(
            name = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
            version = "2.0",
            clientNumber = "85",
            userAgent = BROWSER_USER_AGENT,
        ),
        Client(
            name = "WEB",
            version = "2.20250401.00.00",
            clientNumber = "1",
            userAgent = BROWSER_USER_AGENT,
        ),
    )

    private fun resolveYoutube(videoId: String): TrailerStream {
        var lastFailure: Exception? = null
        for (client in youtubeClients) {
            try {
                val request = youtubePlayerRequest(videoId, client)
                val body = http.newCall(request).execute().use { response ->
                    response.body?.string()
                }
                if (body.isNullOrBlank()) continue
                val parsed = try {
                    json.decodeFromString(PlayerResponse.serializer(), body)
                } catch (e: Exception) {
                    continue
                }
                val playability = parsed.playabilityStatus
                val status = playability?.status
                if (status != null && status != "OK") {
                    lastFailure = IllegalStateException(
                        "playability $status: ${playability?.reason ?: "-"}"
                    )
                    continue
                }
                val stream = parsed.streamingData?.let { pickStream(it) }
                if (stream != null) return stream
            } catch (e: Exception) {
                lastFailure = e
            }
        }
        // Last resort: the embed page ships the same player response
        // inline; extract it with a brace-balanced scan.
        try {
            resolveYoutubeFromEmbedPage(videoId)?.let { return it }
        } catch (e: Exception) {
            lastFailure = e
        }
        throw lastFailure ?: IllegalStateException("no youtube stream for $videoId")
    }

    private fun youtubePlayerRequest(videoId: String, client: Client): Request {
        val body = buildJsonObject {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", client.name)
                    put("clientVersion", client.version)
                    put("hl", "en")
                    put("gl", "US")
                    client.deviceMake?.let { put("deviceMake", it) }
                    client.deviceModel?.let { put("deviceModel", it) }
                    client.osName?.let { put("osName", it) }
                    client.osVersion?.let { put("osVersion", it) }
                    client.androidSdkVersion?.let { put("androidSdkVersion", it) }
                }
            }
        }.toString()
        return Request.Builder()
            .url(YOUTUBE_PLAYER_ENDPOINT)
            .post(body.toRequestBody(jsonMediaType))
            .header("User-Agent", client.userAgent)
            .header("X-Youtube-Client-Name", client.clientNumber)
            .header("X-Youtube-Client-Version", client.version)
            .build()
    }

    private fun resolveYoutubeFromEmbedPage(videoId: String): TrailerStream? {
        val request = Request.Builder()
            .url(YOUTUBE_EMBED_URL + videoId)
            .header("User-Agent", BROWSER_USER_AGENT)
            .build()
        val html = http.newCall(request).execute().use { response ->
            response.body?.string()
        } ?: return null
        val playerJson = extractJsonObject(html, "ytInitialPlayerResponse") ?: return null
        val parsed = try {
            json.decodeFromString(PlayerResponse.serializer(), playerJson)
        } catch (e: Exception) {
            return null
        }
        return parsed.streamingData?.let { pickStream(it) }
    }

    /**
     * Extracts the balanced JSON object assigned to [key] inside [html].
     * String-aware so braces inside the JSON never end the scan early.
     */
    private fun extractJsonObject(html: String, key: String): String? {
        val keyIndex = html.indexOf(key).takeIf { it >= 0 } ?: return null
        val start = html.indexOf('{', keyIndex).takeIf { it >= 0 } ?: return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until html.length) {
            val c = html[i]
            if (escaped) {
                escaped = false
                continue
            }
            when {
                c == '\\' -> escaped = true
                c == '"' -> inString = !inString
                inString -> Unit
                c == '{' -> depth++
                c == '}' -> {
                    depth--
                    if (depth == 0) return html.substring(start, i + 1)
                }
            }
        }
        return null
    }

    // ===== Shared stream picking =====

    /**
     * Picks the most compatible stream: a muxed progressive MP4 first
     * (H.264 always has a hardware decoder, even on low-end SoCs), capped
     * at 720p for trailers, then HLS/DASH manifests as fallbacks —
     * ExoPlayer ships renderers for both.
     */
    private fun pickStream(data: StreamingData): TrailerStream? {
        val muxed = (data.formats ?: emptyList())
            .filter { format ->
                format.url != null &&
                    (format.mimeType ?: "").startsWith("video/mp4")
            }
            .sortedByDescending { it.height ?: 0 }
        val progressiveUrl = (muxed.firstOrNull { (it.height ?: 0) <= 720 }
            ?: muxed.firstOrNull())?.url
        if (progressiveUrl != null) {
            return TrailerStream(progressiveUrl, TrailerStream.Kind.PROGRESSIVE)
        }
        // ANDROID/IOS clients return only adaptive formats: separate
        // video-only and audio-only tracks with plain URLs. Pair the
        // best H.264 video (<=720p) with the best MP4 audio; ExoPlayer
        // merges them at playback.
        val adaptive = data.adaptiveFormats ?: emptyList()
        val videoTrack = adaptive
            .filter { it.url != null && (it.mimeType ?: "").startsWith("video/mp4") }
            .sortedByDescending { it.height ?: 0 }
            .let { tracks ->
                tracks.firstOrNull { (it.height ?: 0) in 1..720 }
                    ?: tracks.firstOrNull()
            }
        val audioTrack = adaptive
            .filter { it.url != null && (it.mimeType ?: "").startsWith("audio/mp4") }
            .maxByOrNull { it.bitrate ?: 0 }
        if (videoTrack?.url != null && audioTrack?.url != null) {
            return TrailerStream(
                url = videoTrack.url,
                kind = TrailerStream.Kind.PROGRESSIVE,
                audioUrl = audioTrack.url,
            )
        }
        data.hlsManifestUrl?.let { url ->
            if (url.isNotBlank()) return TrailerStream(url, TrailerStream.Kind.HLS)
        }
        data.dashManifestUrl?.let { url ->
            if (url.isNotBlank()) return TrailerStream(url, TrailerStream.Kind.DASH)
        }
        return null
    }

    // ===== Dailymotion =====

    private fun resolveDailymotion(videoId: String): TrailerStream {
        val request = Request.Builder()
            .url(DAILYMOTION_METADATA + videoId)
            .header("User-Agent", BROWSER_USER_AGENT)
            .build()
        val body = http.newCall(request).execute().use { response ->
            response.body?.string()
        } ?: throw IllegalStateException("empty dailymotion response")
        val root = json.parseToJsonElement(body).jsonObject
        // Removed/private videos answer with {"error": {...}} and no qualities.
        if ("error" in root) throw IllegalStateException("dailymotion video unavailable")
        val qualities = root["qualities"] as? JsonObject
            ?: throw IllegalStateException("no dailymotion qualities")

        // Each quality maps to an object or a list of {type, url} entries.
        data class Candidate(val url: String, val type: String, val quality: Int)
        val candidates = mutableListOf<Candidate>()
        for ((qualityKey, value) in qualities.entries) {
            val entries: List<*> = when (value) {
                is JsonArray -> value
                is JsonObject -> listOf(value)
                else -> continue
            }
            for (entry in entries) {
                val obj = entry as? JsonObject ?: continue
                val url = (obj["url"] as? JsonPrimitive)?.contentOrNull ?: continue
                val type = (obj["type"] as? JsonPrimitive)?.contentOrNull ?: ""
                val quality = qualityKey.toIntOrNull() ?: -1
                candidates += Candidate(url, type, quality)
            }
        }
        if (candidates.isEmpty()) throw IllegalStateException("no dailymotion stream")

        fun isMp4(c: Candidate) =
            c.type.contains("mp4", ignoreCase = true) || c.url.contains(".mp4")
        fun isHls(c: Candidate) =
            c.type.contains("mpegurl", ignoreCase = true) || c.url.contains(".m3u8")

        val mp4 = candidates.filter { isMp4(it) }.sortedByDescending { it.quality }
        mp4.firstOrNull { it.quality in 1..720 }?.let {
            return TrailerStream(it.url, TrailerStream.Kind.PROGRESSIVE)
        }
        mp4.firstOrNull()?.let {
            return TrailerStream(it.url, TrailerStream.Kind.PROGRESSIVE)
        }
        candidates.firstOrNull { isHls(it) }?.let {
            return TrailerStream(it.url, TrailerStream.Kind.HLS)
        }
        throw IllegalStateException("no dailymotion stream")
    }

    // ===== Response models (only the fields we read) =====

    @Serializable
    private data class PlayerResponse(
        val playabilityStatus: PlayabilityStatus? = null,
        val streamingData: StreamingData? = null,
    )

    @Serializable
    private data class PlayabilityStatus(
        val status: String? = null,
        val reason: String? = null,
    )

    @Serializable
    private data class StreamingData(
        val formats: List<StreamFormat>? = null,
        val adaptiveFormats: List<StreamFormat>? = null,
        val hlsManifestUrl: String? = null,
        val dashManifestUrl: String? = null,
    )

    @Serializable
    private data class StreamFormat(
        val mimeType: String? = null,
        val height: Int? = null,
        val bitrate: Int? = null,
        val url: String? = null,
        val signatureCipher: String? = null,
    )
}
