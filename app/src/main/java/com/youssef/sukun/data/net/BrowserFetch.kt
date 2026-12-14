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

    /** One solve per host at a time: a second read waits instead of racing the first. */
    private val hostLocks =
        java.util.concurrent.ConcurrentHashMap<String, Mutex>()

    private fun lockFor(host: String): Mutex = hostLocks.getOrPut(host) { Mutex() }

    /**
     * Reads one page and says which of the four things happened.
     *
     * A page that loads normally answers at once, as it always did. A page that answers with
     * a challenge is given up to [Clearance.SOLVE_MS] to hand out a `cf_clearance` cookie
     * that was not there before, and only a new cookie ends the wait. If it never arrives the
     * answer is [Clearance.Outcome.Challenged], and the refused cookie is purged so the next
     * attempt starts clean rather than retrying a value the site has already rejected.
     */
    suspend fun outcome(
        context: Context,
        url: String,
        script: String,
        timeoutMs: Long = 25_000L,
        /**
         * Reload once when a challenge is still up after eight seconds.
         *
         * A managed challenge sometimes only completes on a second navigation, because its
         * script has to run against a page the first load created. One reload is much cheaper
         * than a lost source, but it is opt-in: the sources whose clearance already works do
         * not need it and should not pay for it.
         */
        reloadOnChallenge: Boolean = false
    ): Clearance.Outcome {
        val host = hostOf(url)
        if (host.isEmpty()) return Clearance.Outcome.Failed("no host")
        NetLog.note("browser: " + host)
        return lockFor(host).withLock {
            val before = cookies(url)
            // One WebView at a time, across every host. [gate] was declared and never used, so
            // five sources asked in parallel opened five browsers at once on one phone.
            val answer = gate.withLock {
                readPage(context, url, script, timeoutMs, before, reloadOnChallenge)
            }
            if (answer is Clearance.Outcome.Challenged) purgeClearance(url)
            answer
        }
    }

    private fun hostOf(url: String): String =
        runCatching { android.net.Uri.parse(url).host.orEmpty() }.getOrDefault("")

    /**
     * A refused clearance is worse than none: it is sent, rejected, and the site keeps
     * asking. Purging it makes the next attempt a first attempt.
     */
    private fun purgeClearance(url: String) {
        runCatching {
            val manager = CookieManager.getInstance()
            manager.setCookie(url, Clearance.COOKIE + "=; Max-Age=0; Path=/")
            manager.flush()
        }
    }

    private suspend fun readPage(
        context: Context,
        url: String,
        script: String,
        timeoutMs: Long,
        before: String?,
        reloadOnChallenge: Boolean = false
    ): Clearance.Outcome = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { continuation ->
            val web = runCatching { WebView(context) }.getOrNull()
            if (web == null) {
                continuation.resume(Clearance.Outcome.Failed("no web view"))
                return@suspendCancellableCoroutine
            }
            val handler = Handler(Looper.getMainLooper())
            val started = System.currentTimeMillis()
            // The challenge deadline has to land BEFORE the timeout that settles the read, or
            // Challenged can never be reached: SOLVE_MS is 30 s and every caller's timeout is
            // 25 s, so a real challenge was always reported as TimedOut. That is his blkom log.
            val deadline = started + minOf(
                Clearance.SOLVE_MS,
                (timeoutMs - 1_000L).coerceAtLeast(1_000L)
            )
            var settled = false
            var reloaded = false
            var announced = false
            lateinit var poll: Runnable
            fun settle(value: Clearance.Outcome) {
                if (settled) return
                settled = true
                handler.removeCallbacksAndMessages(null)
                runCatching {
                    web.stopLoading()
                    web.destroy()
                }
                if (continuation.isActive) continuation.resume(value)
            }
            fun readBody() {
                web.evaluateJavascript(script) { raw ->
                    val body = unquote(raw)
                    settle(
                        if (body.isNullOrBlank()) Clearance.Outcome.Empty
                        else Clearance.Outcome.Loaded(body)
                    )
                }
            }
            fun probe() {
                if (settled) return
                web.evaluateJavascript(PROBE_JS) { raw ->
                    if (settled) return@evaluateJavascript
                    val challenged = raw.orEmpty().contains("true")
                    if (!challenged) {
                        // The page itself is here, which is the only thing that may be read.
                        readBody()
                    } else if (Clearance.earned(before, cookies(url))) {
                        readBody()
                    } else if (System.currentTimeMillis() >= deadline) {
                        settle(Clearance.Outcome.Challenged(hostOf(url)))
                    } else {
                        if (!announced) {
                            // What kind of challenge it is, so a report says more than "stuck".
                            announced = true
                            web.evaluateJavascript(KIND_JS) { kind ->
                                NetLog.note("browser: challenge on " + hostOf(url) + " " + unquote(kind))
                            }
                        }
                        if (reloadOnChallenge && !reloaded &&
                            System.currentTimeMillis() - started > 8_000L
                        ) {
                            reloaded = true
                            NetLog.note("browser: reloading once to clear the challenge on " + hostOf(url))
                            web.reload()
                        }
                        handler.postDelayed(poll, Clearance.POLL_MS)
                    }
                }
            }
            poll = Runnable { probe() }
            // A challenge that hands its cookie through a third-party frame cannot be passed
            // with third-party cookies refused, which is the default on some WebView builds.
            runCatching {
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
            }
            web.settings.javaScriptEnabled = true
            web.settings.domStorageEnabled = true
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

                override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                    probe()
                }
            }
            web.loadUrl(url)
            handler.postDelayed({ settle(Clearance.Outcome.TimedOut) }, timeoutMs)
            continuation.invokeOnCancellation { settle(Clearance.Outcome.Failed("cancelled")) }
        }
    }

    /** Loads [url], runs [script] when the page finishes, returns what the script answers. */
    suspend fun read(
        context: Context,
        url: String,
        script: String,
        timeoutMs: Long = 25_000L
    ): String? = when (val answer = outcome(context, url, script, timeoutMs)) {
        is Clearance.Outcome.Loaded -> answer.body
        else -> null
    }

    /** The cookies the browser holds for [url], ready to be sent as one Cookie header. */
    fun cookies(url: String): String = runCatching {
        CookieManager.getInstance().getCookie(url) ?: ""
    }.getOrDefault("")

    /** Keeps a cookie the plain client received where the browser will see it too. */
    fun keepCookie(url: String, cookie: String) {
        runCatching { CookieManager.getInstance().setCookie(url, cookie) }
    }

    /**
     * What a challenge page looks like from inside. It is a probe, not a parse: a challenged
     * page must never be read as a list.
     */
    private const val PROBE_JS =
        "(function(){try{var t=(document.title||'')+' '+(document.body?" +
            "document.body.innerText.slice(0,300):'');" +
            "var c=!!document.querySelector('#challenge-form,#cf-challenge-running," +
            "#challenge-stage,.cf-browser-verification');" +
            "return (c||/just a moment|checking your browser|verify you are human|" +
            "attention required/i.test(t)).toString()}catch(e){return 'false'}})()"

    /** Which family of challenge is up, in one word, for the log. */
    private const val KIND_JS =
        "(function(){try{var h=document.documentElement.innerHTML||'';" +
            "var k=h.indexOf('turnstile')>=0?'turnstile':" +
            "(h.indexOf('challenge-platform')>=0?'managed':'other');" +
            "return k+' | '+(document.title||'').slice(0,40)}catch(e){return 'unknown'}})()"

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
