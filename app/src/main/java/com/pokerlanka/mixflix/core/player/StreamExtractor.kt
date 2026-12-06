package com.pokerlanka.mixflix.core.player

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.pokerlanka.mixflix.core.adblock.AdBlockEngine
import com.pokerlanka.mixflix.core.model.CustomSiteConfig
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.SourceProvider
import com.pokerlanka.mixflix.core.model.StreamResult
import com.pokerlanka.mixflix.core.model.SubtitleTrack
import java.util.concurrent.atomic.AtomicBoolean

object EmbedUrlBuilder {

    fun buildCandidateUrls(
        mediaId: Int,
        mediaType: MediaType,
        season: Int,
        episode: Int,
        source: SourceProvider,
        customSite: CustomSiteConfig?
    ): List<Pair<String, String>> {
        val filmpireCandidates = when (mediaType) {
            MediaType.MOVIE -> listOf(
                "Filmpire • Server 2" to "https://www.filmpire.cc/watch/index.html?type=movie&id=$mediaId&server=2",
                "Filmpire • Server 3" to "https://www.filmpire.cc/watch/index.html?type=movie&id=$mediaId&server=3",
                "Filmpire • Server 1" to "https://www.filmpire.cc/watch/index.html?type=movie&id=$mediaId&server=1"
            )
            MediaType.TV -> listOf(
                "Filmpire • Server 2" to "https://www.filmpire.cc/watch/index.html?type=tv&id=$mediaId&season=$season&episode=$episode&server=2",
                "Filmpire • Server 3" to "https://www.filmpire.cc/watch/index.html?type=tv&id=$mediaId&season=$season&episode=$episode&server=3",
                "Filmpire • Server 1" to "https://www.filmpire.cc/watch/index.html?type=tv&id=$mediaId&season=$season&episode=$episode&server=1"
            )
        }

        val moviepireCandidates = when (mediaType) {
            MediaType.MOVIE -> listOf(
                "Moviepire • Site" to "https://moviepire.sc/movie/$mediaId"
            )
            MediaType.TV -> listOf(
                "Moviepire • Site" to "https://moviepire.sc/series/$mediaId"
            )
        }

        return when (source) {
            SourceProvider.MOVIEPIRE -> moviepireCandidates + filmpireCandidates
            SourceProvider.FILMPIRE -> filmpireCandidates + moviepireCandidates
            SourceProvider.CUSTOM -> {
                val base = customSite?.baseUrl?.trimEnd('/').orEmpty()
                val label = customSite?.name ?: "Custom"
                val customCandidates = if (base.isNotBlank()) {
                    when (mediaType) {
                        MediaType.MOVIE -> listOf(
                            "$label • Watch" to "$base/watch/index.html?type=movie&id=$mediaId&server=1",
                            "$label • Movie" to "$base/movie/$mediaId"
                        )
                        MediaType.TV -> listOf(
                            "$label • Watch" to "$base/watch/index.html?type=tv&id=$mediaId&season=$season&episode=$episode&server=1",
                            "$label • Series" to "$base/tv/$mediaId/$season/$episode"
                        )
                    }
                } else emptyList()
                customCandidates + filmpireCandidates + moviepireCandidates
            }
        }
    }
}

private const val STREAM_HOOK_JS = """
(function() {
    if (window.__mpHooked) return;
    window.__mpHooked = true;
    function checkUrl(u) {
        if (!u || typeof u !== 'string') return;
        const l = u.toLowerCase();
        if (l.includes('.m3u8') || l.includes('.mp4') || l.includes('master.txt') || l.includes('/playlist/')) {
            if (!l.includes('trailer') && !l.includes('ads')) {
                window.MoviepireBridge && window.MoviepireBridge.onStreamFound(u);
            }
        }
    }
    const origFetch = window.fetch;
    window.fetch = function() {
        try { checkUrl(typeof arguments[0] === 'string' ? arguments[0] : arguments[0]?.url); } catch(e) {}
        return origFetch.apply(this, arguments);
    };
    const origOpen = XMLHttpRequest.prototype.open;
    XMLHttpRequest.prototype.open = function(method, url) {
        try { checkUrl(url); } catch(e) {}
        return origOpen.apply(this, arguments);
    };
    const timer = setInterval(function() {
        const bodyText = (document.body && document.body.innerText || '').trim();
        if (/media not found|video not found|not available|404 not found/i.test(bodyText) && bodyText.length < 200) {
            clearInterval(timer);
            window.MoviepireBridge && window.MoviepireBridge.onPageError('Media not found on this server (may not be released yet).');
            return;
        }
        document.querySelectorAll('video, source').forEach(function(el) {
            if (el.src && !el.src.startsWith('blob:')) checkUrl(el.src);
        });
        const btn = document.querySelector('button[class*="play"], .jw-icon-display, .vjs-big-play-button, #play, .play-btn');
        if (btn) btn.click();
    }, 1200);
    window.__mpStop = function() { clearInterval(timer); };
})();
"""

private const val BRIDGE_NAME = "MoviepireBridge"

/**
 * Owns one sniffer WebView. Call [release] when the WebView leaves the screen so its
 * page, timers and renderer resources are freed and no late callbacks fire.
 */
class SnifferHandle internal constructor(private val webView: WebView) {
    @Volatile
    internal var released = false
        private set

    fun release() {
        if (released) return
        released = true
        webView.stopLoading()
        webView.evaluateJavascript("window.__mpStop && window.__mpStop()", null)
        webView.removeJavascriptInterface(BRIDGE_NAME)
        webView.webChromeClient = null
        webView.webViewClient = WebViewClient()
        webView.loadUrl("about:blank")
        webView.destroy()
    }
}

@SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
fun configureAdBlockedSnifferWebView(
    webView: WebView,
    targetUrl: String,
    sourceLabel: String,
    onStreamDetected: (StreamResult) -> Unit,
    onLoadError: (String) -> Unit
): SnifferHandle {
    val handle = SnifferHandle(webView)
    val subtitles = mutableListOf<SubtitleTrack>()
    // Read from WebView network threads, written on the main thread.
    val found = AtomicBoolean(false)
    var errorReported = false

    fun reportError(reason: String) {
        if (handle.released || found.get() || errorReported) return
        errorReported = true
        onLoadError(reason)
    }

    fun emitStream(streamUrl: String, headers: Map<String, String>) {
        if (handle.released || !found.compareAndSet(false, true)) return
        webView.evaluateJavascript("window.__mpStop && window.__mpStop()", null)
        val mergedHeaders = headers.toMutableMap().apply {
            if (!containsKey("Referer") && !containsKey("referer")) {
                put("Referer", targetUrl)
            }
            putIfAbsent("User-Agent", webView.settings.userAgentString)
        }
        onStreamDetected(
            StreamResult(
                streamUrl = streamUrl,
                headers = mergedHeaders,
                subtitles = synchronized(subtitles) { subtitles.toList() },
                sourceLabel = sourceLabel
            )
        )
    }

    webView.setBackgroundColor(android.graphics.Color.BLACK)

    webView.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        mediaPlaybackRequiresUserGesture = false
        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        javaScriptCanOpenWindowsAutomatically = false
        setSupportMultipleWindows(false)
        userAgentString =
            "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
    }

    webView.addJavascriptInterface(
        object {
            @JavascriptInterface
            fun onStreamFound(url: String) {
                if (!AdBlockEngine.shouldBlock(url)) {
                    webView.post { emitStream(url, emptyMap()) }
                }
            }

            @JavascriptInterface
            fun onPageError(reason: String) {
                webView.post { reportError(reason) }
            }
        },
        BRIDGE_NAME
    )

    webView.webChromeClient = object : WebChromeClient() {
        override fun onCreateWindow(
            view: WebView?,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: android.os.Message?
        ): Boolean = false
    }

    webView.webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
            val url = request?.url?.toString() ?: return false
            if (AdBlockEngine.shouldBlock(url)) return true
            if (request.isForMainFrame) {
                val targetHost = android.net.Uri.parse(targetUrl).host.orEmpty().removePrefix("www.")
                val newHost = request.url.host.orEmpty().removePrefix("www.")
                if (newHost.isNotEmpty() && targetHost.isNotEmpty() &&
                    !newHost.endsWith(targetHost) && !targetHost.endsWith(newHost)
                ) {
                    return true
                }
            }
            return false
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            view?.evaluateJavascript(AdBlockEngine.COSMETIC_BLOCK_SCRIPT, null)
            view?.evaluateJavascript(STREAM_HOOK_JS, null)
        }

        override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest?,
            error: android.webkit.WebResourceError?
        ) {
            if (request?.isForMainFrame == true) {
                reportError(error?.description?.toString() ?: "Network error")
            }
        }

        override fun onReceivedHttpError(
            view: WebView?,
            request: WebResourceRequest?,
            errorResponse: WebResourceResponse?
        ) {
            if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 200) >= 400) {
                reportError("$sourceLabel returned HTTP ${errorResponse?.statusCode}")
            }
        }

        override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
            val reqUrl = request?.url?.toString() ?: return null
            if (AdBlockEngine.shouldBlock(reqUrl)) {
                return AdBlockEngine.emptyWebResourceResponse()
            }

            val lower = reqUrl.lowercase()
            // Skip heavy visual assets in the 1x1 hidden sniffer WebView to speed up loading on TV
            val cleanPath = lower.substringBefore("?")
            if (cleanPath.endsWith(".png") || cleanPath.endsWith(".jpg") || cleanPath.endsWith(".jpeg") ||
                cleanPath.endsWith(".webp") || cleanPath.endsWith(".gif") || cleanPath.endsWith(".woff2") ||
                cleanPath.endsWith(".woff") || cleanPath.endsWith(".svg")
            ) {
                return AdBlockEngine.emptyWebResourceResponse()
            }

            if (lower.contains(".vtt") || lower.contains(".srt")) {
                synchronized(subtitles) {
                    if (subtitles.none { it.url == reqUrl }) {
                        subtitles.add(SubtitleTrack(url = reqUrl, label = "Site Sub ${subtitles.size + 1}"))
                    }
                }
            }

            val isVideoStream = (lower.contains(".m3u8") || lower.contains(".mp4") || lower.contains("master.txt")) &&
                !lower.contains("trailer") &&
                !lower.contains("preview") &&
                !lower.contains("ads") &&
                !lower.endsWith(".js")

            if (isVideoStream && !found.get()) {
                val headers = request.requestHeaders ?: emptyMap()
                webView.post { emitStream(reqUrl, headers) }
            }

            return super.shouldInterceptRequest(view, request)
        }
    }

    webView.loadUrl(targetUrl)
    return handle
}
