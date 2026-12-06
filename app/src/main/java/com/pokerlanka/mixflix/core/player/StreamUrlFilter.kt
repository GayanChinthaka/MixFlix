package com.pokerlanka.mixflix.core.player

/**
 * Decides whether a URL seen inside an embed page is the main video stream.
 *
 * Words are matched as whole URL tokens (split on anything that is not a letter or digit),
 * so "/ads/" or "preroll.mp4" are rejected but "uploads/" or "downloads/" are not.
 * The same rule is used by the Kotlin request sniffer and by the injected page script.
 */
object StreamUrlFilter {

    private val MEDIA_MARKERS = listOf(".m3u8", ".mp4", "master.txt")

    /** Tokens that mark ads, trailers and previews rather than the main video. */
    val EXCLUDED_TOKENS: Set<String> = setOf(
        "ad", "ads", "adserver", "advert", "adverts", "advertising",
        "preroll", "midroll", "vast", "vpaid",
        "trailer", "trailers", "preview", "previews", "teaser"
    )

    private val TOKEN_SPLIT = Regex("[^a-z0-9]+")

    fun isLikelyStream(url: String): Boolean {
        val lower = url.lowercase()
        if (MEDIA_MARKERS.none { lower.contains(it) }) return false
        if (lower.substringBefore('?').endsWith(".js")) return false
        return !hasExcludedToken(lower)
    }

    fun hasExcludedToken(url: String): Boolean =
        url.lowercase().split(TOKEN_SPLIT).any { it in EXCLUDED_TOKENS }

    /** JavaScript array literal of [EXCLUDED_TOKENS], for the injected page script. */
    internal fun excludedTokensJsArray(): String =
        EXCLUDED_TOKENS.joinToString(prefix = "[", postfix = "]") { "'$it'" }
}
