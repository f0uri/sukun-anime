package com.youssef.sukun.ui.watch

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.youssef.sukun.data.source.Sources
import com.youssef.sukun.data.source.StreamSource
import com.youssef.sukun.ui.theme.naghmaColors
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream

/**
 * The site in a real browser view: the catalogue, the anime pages and the search results.
 * One thing is taken out of the browser: the stream frame. It is resolved natively, because
 * the embed host answers only a request that carries the site as its referer.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WatchScreen(
    initialQuery: String? = null,
    source: StreamSource = Sources.default,
    auto: Boolean = false,
    onPlay: () -> Unit,
    onCancel: () -> Unit = {}
) {
    val colors = naghmaColors()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(initialQuery ?: "") }
    var progress by remember { mutableIntStateOf(0) }
    var pageTitle by remember { mutableStateOf("") }
    var resolving by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf(false) }

    val web = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(false)
            // The page is a website, not a document store: no file or content access, no
            // universal access from file URLs, and no http content inside an https page.
            // Stated here so none of it depends on the target SDK's defaults.
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.allowFileAccessFromFileURLs = false
            settings.allowUniversalAccessFromFileURLs = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            web.stopLoading()
            web.destroy()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        AndroidView(
            factory = {
                val resolve: (String) -> Unit = { url ->
                    scope.launch {
                        resolving = true
                        failure = false
                        val mp4 = source.resolve(url)
                        resolving = false
                        if (mp4 == null) {
                            failure = true
                        } else {
                            Playback.play(mp4, pageTitle)
                            onPlay()
                        }
                    }
                }
                web.webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        progress = newProgress
                    }

                    // No popup path at all: a window.open from the page is refused.
                    override fun onCreateWindow(
                        view: WebView?,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: android.os.Message?
                    ): Boolean = false
                }
                web.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest
                    ): WebResourceResponse? {
                        val url = request.url.toString()
                        if (source.isStreamFrame(url)) {
                            resolve(url)
                            return empty()
                        }
                        if (isAd(request.url.host ?: "")) return empty()
                        return null
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest
                    ): Boolean {
                        val url = request.url.toString()
                        if (source.isStreamFrame(url)) {
                            resolve(url)
                            return true
                        }
                        // Anything that is not the site itself stays out: no external
                        // browser, no popunder, no redirect chain. Matched on a label
                        // boundary, so "notwitanime.site" is not the site.
                        val host = request.url.host ?: ""
                        return !isSiteHost(host)
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        progress = 0
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        progress = 100
                        pageTitle = view?.title ?: ""
                        // The fallback is meant to be invisible: on the search results it
                        // opens the first watch page, and there it presses play.
                        if (auto && !resolving) {
                            view?.evaluateJavascript(AUTO_JS, null)
                        }
                    }
                }
                web.loadUrl(
                    if (initialQuery.isNullOrBlank()) source.homeUrl
                    else source.searchUrl(initialQuery)
                )
                web
            },
            modifier = Modifier.fillMaxSize()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 8.dp, start = 16.dp, end = 16.dp)
                .height(56.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.card.copy(alpha = 0.94f))
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                Icons.Rounded.ArrowBack,
                contentDescription = null,
                tint = colors.ink,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { if (web.canGoBack()) web.goBack() }
                    .padding(8.dp)
            )
            Box(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                if (query.isEmpty()) {
                    Text(
                        text = if (pageTitle.isEmpty()) "ابحث عن أنمي" else pageTitle,
                        color = colors.mute,
                        fontSize = 15.sp,
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = colors.ink, fontSize = 15.sp),
                    cursorBrush = SolidColor(colors.acc),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (query.isNotBlank()) web.loadUrl(source.searchUrl(query))
                    }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = colors.acc,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { if (query.isNotBlank()) web.loadUrl(source.searchUrl(query)) }
                    .padding(8.dp)
            )
        }

        if (resolving || failure || auto) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 96.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.card.copy(alpha = 0.96f))
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (failure) "تعذر التشغيل" else "جارٍ تجهيز الحلقة",
                    color = colors.ink,
                    fontSize = 14.sp
                )
                Text(
                    text = "إلغاء",
                    color = colors.acc,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onCancel() }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }    }
}

/** The site and its own subdomains only: an exact host or a dot-suffixed one. */
private fun isSiteHost(host: String): Boolean {
    val name = host.lowercase()
    return SITE_HOSTS.any { name == it || name.endsWith("." + it) }
}

private val SITE_HOSTS = listOf("witanime.site", "witanime.com")

private val AD_HOSTS = listOf(
    "renamereptiliantrance.com",
    "a-ads.com",
    "adservice",
    "doubleclick",
    "googlesyndication",
    "googleadservices",
    "popads",
    "propellerads",
    "onclickads",
    "adsterra",
    "highperformanceformat",
    "media.net",
    "taboola",
    "outbrain",
    "adnxs",
    "betweendigital",
    "mgid.com",
    "revcontent",
    "zergnet",
    "pushnami"
)

private fun isAd(host: String): Boolean =
    host.isNotEmpty() && AD_HOSTS.any { host.contains(it, ignoreCase = true) }

private fun empty(): WebResourceResponse =
    WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

/**
 * Best effort inside the page: a search result opens its first watch page, and a watch page
 * presses its own play control. If the site changes its markup nothing breaks; the page
 * stays visible and can be used by hand.
 */
private const val AUTO_JS = """
(function() {
  try {
    var onWatch = location.pathname.indexOf('/watch/') === 0;
    if (onWatch) {
      var play = document.querySelector('a[href*=stream-gate], [class*=play]');
      if (play) { play.click(); return 'play'; }
      return 'watch';
    }
    var links = document.querySelectorAll('a[href*="/watch/"]');
    if (links.length) { links[0].click(); return 'open'; }
  } catch (e) {}
  return 'none';
})();
"""
