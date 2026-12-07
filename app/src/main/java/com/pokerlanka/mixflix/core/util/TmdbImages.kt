package com.pokerlanka.mixflix.core.util

/**
 * Picks the TMDB poster size for the space a poster is drawn in. Both catalogues (TMDB, and
 * the YTS cards) serve posters from image.tmdb.org, with the width in the address
 * (".../t/p/w342/abc.jpg"). A larger file than the space needs only costs download time.
 */
object TmdbImages {

    /** Poster widths TMDB serves. */
    private val POSTER_WIDTHS = listOf(92, 154, 185, 342, 500, 780)

    private val SIZE_IN_URL = Regex("""(image\.tmdb\.org/t/p/)w\d+/""")

    /**
     * [url] at the smallest TMDB poster width that covers [widthPx], but no wider than
     * [maxWidth]. Addresses that are not TMDB posters come back unchanged.
     */
    fun posterForWidth(url: String, widthPx: Int, maxWidth: Int = 500): String {
        val match = SIZE_IN_URL.find(url) ?: return url
        val allowed = POSTER_WIDTHS.filter { it <= maxWidth }.ifEmpty { listOf(POSTER_WIDTHS.first()) }
        val width = allowed.firstOrNull { it >= widthPx } ?: allowed.last()
        return url.replaceRange(match.range, "${match.groupValues[1]}w$width/")
    }
}
