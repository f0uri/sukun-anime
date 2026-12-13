package com.youssef.sukun.data.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The megamax / share4max player family, resolved without a browser.
 *
 * The player never builds the HLS address: the server returns it already signed, inside an
 * encrypted `streams` payload, and the client only decrypts it. So the whole job is three
 * requests and one AES decrypt:
 *
 *  1. GET https://megamax.me/e/<hash> - the page, for its Inertia `version` and component.
 *  2. GET the same address with the Inertia headers and `X-Inertia-Partial-Data: streams` -
 *     the JSON whose `props.streams.data` is the encrypted blob.
 *  3. Decrypt that blob with AES-256-CBC, key derived from a fixed password and the blob's own
 *     salt by OpenSSL's EVP_BytesToKey(MD5). The blob's `iv` field is a decoy: the player
 *     ignores it, and the IV is the second half of the derived material.
 *
 * Verified against the live family before this was written: master playlist 200
 * application/vnd.apple.mpegurl, one 1920x1080 variant, 148 AES-128 segments, key and first
 * segment 200, about 1.7 s to first media bytes.
 */
object MegamaxResolver {

    private const val PASSWORD = "k7v2m4x9bqwpnj6t"
    private const val HOST = "https://megamax.me"

    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0.0.0 Mobile Safari/537.36"

    private val VERSION = Regex(""""version"\s*:\s*"([0-9a-fA-F]{16,64})"""")
    private val COMPONENT = Regex(""""component"\s*:\s*"([^"]+)"""")

    private val client = OkHttpClient.Builder().dns(com.youssef.sukun.data.net.DohDns)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** What a resolve ended as. Named states, so the screen can say which one it was. */
    sealed class Result {
        data class Play(val url: String, val quality: String = "") : Result()

        /** The file exists but carries no native source, only external mirrors. */
        data class NoStream(val reason: String) : Result()

        /** The family redeployed and the decrypt no longer works: fall back, do not crash. */
        object Changed : Result()

        data class Failed(val reason: String) : Result()
    }

    /** The hash inside /e/<hash>, /iframe/<hash>, or a bare hash. */
    fun hashOf(urlOrHash: String): String? {
        val text = urlOrHash.trim()
        if (text.isEmpty()) return null
        val match = Regex("""/(?:e|iframe|embed)/([A-Za-z0-9]+)""").find(text)
        if (match != null) return match.groupValues[1]
        return text.takeIf { it.matches(Regex("""[A-Za-z0-9]{6,40}""")) }
    }

    suspend fun resolve(urlOrHash: String): Result = withContext(Dispatchers.IO) {
        val hash = hashOf(urlOrHash) ?: return@withContext Result.Failed("no hash")
        val pageUrl = "$HOST/e/$hash"
        val page = get(pageUrl, inertia = null) ?: return@withContext Result.Failed("page")
        val version = VERSION.find(page)?.groupValues?.get(1)
            ?: return@withContext Result.Failed("no version")
        val component = COMPONENT.find(page)?.groupValues?.get(1)?.replace("\\/", "/")
            ?: return@withContext Result.Failed("no component")

        val payload = get(
            pageUrl,
            inertia = mapOf(
                "X-Inertia" to "true",
                "X-Inertia-Version" to version,
                "X-Inertia-Partial-Data" to "streams",
                "X-Inertia-Partial-Component" to component,
                "Referer" to pageUrl,
                "Accept" to "text/html, application/xhtml+xml"
            )
        ) ?: return@withContext Result.Failed("streams")

        val streams = runCatching {
            JSONObject(payload).getJSONObject("props").getJSONObject("streams")
        }.getOrNull() ?: return@withContext Result.Failed("no streams prop")

        val status = streams.optString("status")
        if (status.isNotEmpty() && !status.equals("ok", ignoreCase = true)) {
            return@withContext Result.NoStream(streams.optString("msg").ifEmpty { status })
        }
        val blob = streams.opt("data")
        val blobJson = when (blob) {
            is String -> blob
            is JSONObject -> blob.toString()
            else -> return@withContext Result.NoStream("no data")
        }
        val plain = runCatching { decrypt(blobJson) }.getOrNull()
            ?: return@withContext Result.Changed
        val file = runCatching { JSONObject(plain).optString("file") }.getOrNull()
        if (file.isNullOrBlank()) return@withContext Result.Changed
        val label = runCatching { JSONObject(plain).optString("label") }.getOrDefault("")
        Result.Play(file, label)
    }

    private fun get(url: String, inertia: Map<String, String>?): String? = runCatching {
        val builder = Request.Builder().url(url).header("User-Agent", UA)
        inertia?.forEach { (name, value) -> builder.header(name, value) }
        client.newCall(builder.get().build()).execute().use { response ->
            if (!response.isSuccessful) null else response.body?.string()
        }
    }.getOrNull()

    /**
     * The plaintext behind `{"ct","iv","s"}`.
     *
     * CryptoJS was handed a password, not a key, so it derives material with OpenSSL's
     * EVP_BytesToKey(MD5, one iteration) over the password and the blob's salt: 48 bytes, of
     * which the first 32 are the AES-256 key and the last 16 the IV. The blob's own `iv` field
     * equals that IV and is ignored by the player, so using it with AES-128 is the trap that
     * makes this fail.
     */
    internal fun decrypt(blobJson: String): String {
        val blob = JSONObject(blobJson)
        val cipherText = android.util.Base64.decode(blob.getString("ct"), android.util.Base64.DEFAULT)
        val salt = hexToBytes(blob.getString("s"))
        val material = evpBytesToKey(PASSWORD.toByteArray(Charsets.UTF_8), salt, 48)
        val key = material.copyOfRange(0, 32)
        val iv = material.copyOfRange(32, 48)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return String(cipher.doFinal(cipherText), Charsets.UTF_8)
    }

    /** OpenSSL's EVP_BytesToKey with MD5 and a single iteration, as CryptoJS implements it. */
    internal fun evpBytesToKey(password: ByteArray, salt: ByteArray, length: Int): ByteArray {
        val out = ArrayList<Byte>(length)
        var previous = ByteArray(0)
        while (out.size < length) {
            val digest = MessageDigest.getInstance("MD5")
            digest.update(previous)
            digest.update(password)
            digest.update(salt)
            previous = digest.digest()
            out.addAll(previous.toList())
        }
        return out.take(length).toByteArray()
    }

    internal fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.length % 2 == 0) { "odd hex" }
        return ByteArray(clean.length / 2) { index ->
            clean.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }
}
