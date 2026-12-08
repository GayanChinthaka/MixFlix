package com.pokerlanka.mixflix.core.player

import android.annotation.SuppressLint
import android.os.SystemClock
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.pokerlanka.mixflix.core.adblock.AdBlockEngine
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.SourceProvider
import com.pokerlanka.mixflix.core.model.StreamResult
import com.pokerlanka.mixflix.core.model.SubtitleTrack
import com.pokerlanka.mixflix.core.util.AppLog
import java.util.concurrent.atomic.AtomicBoolean

object EmbedUrlBuilder {

    fun buildCandidateUrls(
        mediaId: Int,
        mediaType: MediaType,
        season: Int,
        episode: Int,
        source: SourceProvider,
        preferredLabels: List<String> = emptyList()
    ): List<Pair<String, String>> {
        val candidates = buildInDefaultOrder(mediaId, mediaType, season, episode, source)
        // Servers in preferredLabels go first, in that order (the viewer's chosen server, then
        // the one that worked last time). The rest keep their usual order. A label this media
        // type does not have is ignored.
        val preferred = preferredLabels.distinct().mapNotNull { label -> candidates.firstOrNull { it.first == label } }
        return preferred + (candidates - preferred.toSet())
    }

    /** The server names of [source] for [mediaType], in their usual order. */
    fun serverLabels(source: SourceProvider, mediaType: MediaType): List<String> =
        buildInDefaultOrder(mediaId = 0, mediaType = mediaType, season = 1, episode = 1, source = source)
            .map { it.first }

    private fun buildInDefaultOrder(
        mediaId: Int,
        mediaType: MediaType,
        season: Int,
        episode: Int,
        source: SourceProvider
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
                "Moviepire • VidCore" to "https://vidcore.net/movie/$mediaId?autoPlay=true",
                "Moviepire • VidFast" to "https://vidfast.vc/movie/$mediaId?autoPlay=true&theme=ec1c24&",
                "Moviepire • VAPlayer" to "https://vaplayer.ru/embed/movie/$mediaId?skin=netflix&color=e50914&autoplay=1&",
                "Moviepire • ScreenFetch" to "https://screenfetch4.cyou/embed/movie?tmdb=$mediaId",
                "Moviepire • VidSrc" to "https://vidsrc.me/embed/movie/$mediaId"
            )
            MediaType.TV -> listOf(
                "Moviepire • VidSrc.xyz" to "https://vidsrc.xyz/embed/tv/$mediaId/$season-$episode",
                "Moviepire • VidFast" to "https://vidfast.vc/tv/$mediaId/$season/$episode?autoPlay=true&theme=ec1c24&nextButton=true&",
                "Moviepire • VAPlayer" to "https://vaplayer.ru/embed/tv/$mediaId/$season/$episode?skin=netflix&color=e50914&autoplay=1&",
                "Moviepire • ScreenFetch" to "https://screenfetch4.cyou/embed/tv?tmdb=$mediaId&season=$season&episode=$episode",
                "Moviepire • VidSrc" to "https://vidsrc.me/embed/tv/$mediaId"
            )
        }

        val ytsCandidates = when (mediaType) {
            MediaType.MOVIE -> listOf(
                "YTS • LightServ" to "https://en.yts.lu/lightserv/movie/$mediaId",
                "YTS • VidSrc VIP" to "https://embed.vidsrc.si/embed/movie/$mediaId?autoplay=1&ds_lang=en",
                "YTS • VidFast" to "https://vidfast.pro/movie/$mediaId?autoPlay=true",
                "YTS • VidLink" to "https://vidlink.pro/movie/$mediaId?autoplay=true&title=true",
                "YTS • VidUp" to "https://vidup.to/movie/$mediaId?autoPlay=true",
                "YTS • VidRock" to "https://vidrock.net/movie/$mediaId"
            )
            MediaType.TV -> listOf(
                "YTS • LightServ" to "https://en.yts.lu/lightserv/tv/$mediaId/$season/$episode",
                "YTS • VidSrc VIP" to "https://embed.vidsrc.si/embed/tv/$mediaId/$season/$episode?autoplay=1&ds_lang=en",
                "YTS • VidFast" to "https://vidfast.pro/tv/$mediaId/$season/$episode?autoPlay=true",
                "YTS • VidLink" to "https://vidlink.pro/tv/$mediaId/$season/$episode?autoplay=true&title=true",
                "YTS • VidUp" to "https://vidup.to/tv/$mediaId/$season/$episode?autoPlay=true",
                "YTS • VidRock" to "https://vidrock.net/tv/$mediaId/$season/$episode"
            )
        }

        return when (source) {
            SourceProvider.MOVIEPIRE -> moviepireCandidates
            SourceProvider.FILMPIRE -> filmpireCandidates
            SourceProvider.YTS -> ytsCandidates
        }
    }
}

/**
 * Injected into the page and, where supported, into every frame (the video player usually
 * sits in a cross-origin iframe). Reports stream URLs, reports "not found" pages, mutes any
 * media the page plays, and presses the player's play button so the stream starts loading.
 */
private val STREAM_HOOK_JS = """
(function() {
    if (window.__mpHooked) return;
    window.__mpHooked = true;
    const excluded = ${StreamUrlFilter.excludedTokensJsArray()};
    function checkUrl(u) {
        if (!u || typeof u !== 'string') return;
        const l = u.toLowerCase();
        if (l.includes('.m3u8') || l.includes('.mp4') || l.includes('master.txt') || l.includes('/playlist/')) {
            const isExcluded = l.split(/[^a-z0-9]+/).some(function(t) { return excluded.indexOf(t) !== -1; });
            if (!isExcluded) {
                let abs = u;
                try { abs = new URL(u, location.href).href; } catch(e) {}
                // The frame's origin is what the video server expects as Referer/Origin.
                window.MoviepireBridge && window.MoviepireBridge.onStreamFound(abs, location.origin || '');
            }
        }
    }
    try {
        const origPlay = HTMLMediaElement.prototype.play;
        HTMLMediaElement.prototype.play = function() {
            try { this.muted = true; } catch(e) {}
            return origPlay.apply(this, arguments);
        };
    } catch(e) {}
    const origFetch = window.fetch;
    if (origFetch) {
        window.fetch = function() {
            try { checkUrl(typeof arguments[0] === 'string' ? arguments[0] : arguments[0] && arguments[0].url); } catch(e) {}
            return origFetch.apply(this, arguments);
        };
    }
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
        document.querySelectorAll('video, audio').forEach(function(m) { m.muted = true; });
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
        // Detach before destroy so the WebView is not left in the view tree.
        (webView.parent as? android.view.ViewGroup)?.removeView(webView)
        webView.removeAllViews()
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
    val startedAt = SystemClock.elapsedRealtime()
    AppLog.i("Looking for stream on $sourceLabel")
    val subtitles = mutableListOf<SubtitleTrack>()
    // Read from WebView network threads, written on the main thread.
    val found = AtomicBoolean(false)
    var errorReported = false

    fun reportError(reason: String) {
        if (handle.released || found.get() || errorReported) return
        errorReported = true
        AppLog.w("Server $sourceLabel failed after ${SystemClock.elapsedRealtime() - startedAt} ms: $reason")
        onLoadError(reason)
    }

    fun emitStream(streamUrl: String, headers: Map<String, String>, via: String) {
        if (handle.released || !found.compareAndSet(false, true)) return
        AppLog.i(
            "Stream found on $sourceLabel via $via after ${SystemClock.elapsedRealtime() - startedAt} ms: " +
                (android.net.Uri.parse(streamUrl).host ?: "?")
        )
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
            fun onStreamFound(url: String, frameOrigin: String?) {
                if (AdBlockEngine.shouldBlock(url) || StreamUrlFilter.hasExcludedToken(url)) return
                // Send what the browser would send from that frame, or the server may answer 403.
                val headers = frameOrigin
                    ?.takeIf { it.startsWith("http") }
                    ?.let { mapOf("Referer" to "$it/", "Origin" to it) }
                    ?: emptyMap()
                webView.post { emitStream(url, headers, via = "page script") }
            }

            @JavascriptInterface
            fun onPageError(reason: String) {
                webView.post { reportError(reason) }
            }
        },
        BRIDGE_NAME
    )

    // Run the hook inside every frame, including the cross-origin player iframe.
    // Older WebView versions without this feature fall back to onPageFinished (main frame only).
    if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
        WebViewCompat.addDocumentStartJavaScript(webView, STREAM_HOOK_JS, setOf("*"))
    }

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
            // Skip heavy visual assets in the hidden sniffer WebView to speed up loading on TV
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

            if (!found.get() && StreamUrlFilter.isLikelyStream(reqUrl)) {
                val headers = request.requestHeaders ?: emptyMap()
                webView.post { emitStream(reqUrl, headers, via = "network request") }
            }

            return super.shouldInterceptRequest(view, request)
        }
    }

    webView.loadUrl(targetUrl)
    return handle
}
