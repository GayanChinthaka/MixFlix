package com.pokerlanka.mixflix.core.adblock

import android.net.Uri
import android.webkit.WebResourceResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayInputStream

/**
 * Network-level and cosmetic ad-blocker used by both OkHttp interceptors
 * and WebView stream extractors/browsers.
 */
object AdBlockEngine {

    @Volatile
    var isEnabled: Boolean = true

    private val _blockedCount = MutableStateFlow(0)
    val blockedCount: StateFlow<Int> = _blockedCount.asStateFlow()

    private val blockedDomains: Set<String> = setOf(
        // Domains observed on moviepire.sc / embed players
        "aarems.org",
        "bancadeltempoidea.org",
        "holahupa.com",
        "bankingbloatedcaptive.com",
        "earringsatisfiedsplice.com",
        "highcpmrevenuegate.com",
        "cdn4ads.com",
        // Common streaming pop-under & ad networks
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "adsterra.com",
        "effectivegatecpm.com",
        "profitablegatecpm.com",
        "topcreativeformat.com",
        "exoclick.com",
        "juicyads.com",
        "trafficjunky.net",
        "hilltopads.net",
        "onclickalgo.com",
        "monetag.com",
        "alwingulla.com",
        "dolohen.com",
        "acscdn.com",
        "admaven.com",
        "adskeeper.co.uk",
        "mgid.com",
        "taboola.com",
        "outbrain.com",
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "googletagmanager.com",
        "google-analytics.com",
        "adnxs.com",
        "rubiconproject.com",
        "pubmatic.com",
        "criteo.com",
        "yandex.ru",
        "mc.yandex.ru",
        "histats.com",
        "whos.amung.us",
        "bet365.com",
        "1xbet.com",
        "melbet.com"
    )

    private val blockedUrlKeywords: List<String> = listOf(
        "/ads/",
        "/adserver",
        "/popunder",
        "/popup",
        "pagead",
        "adservice",
        "doubleclick",
        "analytics.js",
        "gtag/js",
        "bultykh",
        "highcpm",
        "clckd",
        "vast.xml",
        "vpaid"
    )

    fun resetCounter() {
        _blockedCount.value = 0
    }

    fun shouldBlock(url: String?): Boolean {
        if (!isEnabled || url.isNullOrBlank()) return false
        val lower = url.lowercase()

        if (lower.startsWith("intent://") || lower.startsWith("market://")) {
            _blockedCount.value++
            return true
        }

        val host = try {
            Uri.parse(lower).host.orEmpty()
        } catch (_: Exception) {
            ""
        }

        if (host.isNotEmpty() && isHostBlocked(host)) {
            _blockedCount.value++
            return true
        }

        if (blockedUrlKeywords.any { lower.contains(it) }) {
            // Avoid blocking legitimate media segments or subtitles
            if (!lower.contains(".m3u8") && !lower.contains(".mp4") && !lower.contains(".vtt") && !lower.contains(".srt")) {
                _blockedCount.value++
                return true
            }
        }

        return false
    }

    private fun isHostBlocked(host: String): Boolean {
        if (blockedDomains.contains(host)) return true
        var idx = host.indexOf('.')
        while (idx != -1) {
            val parent = host.substring(idx + 1)
            if (blockedDomains.contains(parent)) return true
            idx = host.indexOf('.', idx + 1)
        }
        return false
    }

    fun emptyWebResourceResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    /**
     * JS injected into WebView pages to neutralize popups, invisible click overlays, and ad banners.
     */
    const val COSMETIC_BLOCK_SCRIPT: String = """
        (function() {
            window.open = function() { return null; };
            document.addEventListener('click', function(e) {
                const a = e.target && e.target.closest ? e.target.closest('a') : null;
                if (a && (a.target === '_blank' || (a.href && !a.href.includes(location.hostname)))) {
                    e.preventDefault();
                    e.stopPropagation();
                }
            }, true);
            const style = document.createElement('style');
            style.textContent = `
                [class*="ad-"], [id*="ad-"], [class*="adsbox"], [class*="popup"],
                [id*="popup"], iframe[src*="ads"], iframe[src*="doubleclick"],
                .ad-container, .banner-ads, .pop-overlay {
                    display: none !important;
                    visibility: hidden !important;
                    pointer-events: none !important;
                }
            `;
            document.head && document.head.appendChild(style);
        })();
    """
}
