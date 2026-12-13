package com.youssef.sukun.data.net

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import kotlin.coroutines.resume

/**
 * The watch screen's engine, without the screen.
 *
 * Some of these sites answer a plain HTTP client with a challenge page while a real browser
 * loads them normally. The only way to read them is to let a WebView load the page and then
 * ask the page for its own DOM, which is what this does: one page, one small script, the
 * answer back as a string. The view is destroyed afterwards; the cookies it won stay in the
 * shared CookieManager, and [cookies] hands them to the plain client so it does not have to
 * pass the challenge a second time.
 */
object BrowserFetch {

    /**
     * The page's own text, read in the browser.
     *
     * This is the path every source takes now: a plain client is refused on his network
     * where the browser is not, so the request that matters is the browser's own.
     */
    suspend fun text(context: Context, url: String, timeoutMs: Long = 25_000L): String? = read(
        context = context,
        url = url,
        script = "(function(){try{return document.body?document.body.innerText:" +
            "document.documentElement.outerHTML}catch(e){return ''}})()",
        timeoutMs = timeoutMs
    )

    /** One page at a time: a WebView per read, and never two of them at once. */
    private val gate = Mutex()

    /** Loads [url], runs [script] when the page finishes, returns what the script answers. */
    suspend fun read(
        context: Context,
        url: String,
        script: String,
        timeoutMs: Long = 25_000L
    ): String? = gate.withLock {
        withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { continuation ->
            val web = runCatching { WebView(context) }.getOrNull()
            if (web == null) {
                continuation.resume(null)
                return@suspendCancellableCoroutine
            }
            var finished = false
            fun finish(value: String?) {
                if (finished) return
                finished = true
                runCatching {
                    web.stopLoading()
                    web.destroy()
                }
                if (continuation.isActive) continuation.resume(value)
            }
            web.settings.javaScriptEnabled = true
            web.settings.domStorageEnabled = true
            // Same closed page as the watch screen: no file access, no http inside https.
            web.settings.allowFileAccess = false
            web.settings.allowContentAccess = false
            web.settings.allowFileAccessFromFileURLs = false
            web.settings.allowUniversalAccessFromFileURLs = false
            web.settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            web.settings.userAgentString = Fetch.UA
            web.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? =
                    if (isAd(request.url.host ?: "")) blocked() else null

                override fun onPageFinished(view: WebView?, url: String?) {
                    view?.evaluateJavascript(script) { raw -> finish(unquote(raw)) }
                }
            }
            web.loadUrl(url)
            Handler(Looper.getMainLooper()).postDelayed({ finish(null) }, timeoutMs)
            continuation.invokeOnCancellation { finish(null) }
        }
        }
    }

    /** The cookies the browser holds for [url], ready to be sent as one Cookie header. */
    fun cookies(url: String): String = runCatching {
        CookieManager.getInstance().getCookie(url) ?: ""
    }.getOrDefault("")

    /** Keeps a cookie the plain client received where the browser will see it too. */
    fun keepCookie(url: String, cookie: String) {
        runCatching { CookieManager.getInstance().setCookie(url, cookie) }
    }

    /** evaluateJavascript answers with a JSON value; a string comes back quoted. */
    private fun unquote(raw: String?): String? {
        if (raw.isNullOrBlank() || raw == "null") return null
        return runCatching { org.json.JSONTokener(raw).nextValue() as? String }.getOrNull()
    }

    private fun blocked(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    private fun isAd(host: String): Boolean =
        host.isNotEmpty() && AD_HOSTS.any { host.contains(it, ignoreCase = true) }

    /** The same hosts the watch screen refuses inside its browser. */
    private val AD_HOSTS = listOf(
        "doubleclick", "googlesyndication", "google-analytics", "googletagmanager",
        "adservice", "popads", "propellerads", "onclickads", "mgid", "taboola",
        "outbrain", "juicyads", "exoclick", "hilltopads", "adsterra"
    )
}
