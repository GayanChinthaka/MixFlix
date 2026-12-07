package com.pokerlanka.mixflix.core.network

import com.pokerlanka.mixflix.core.model.MediaItem
import com.pokerlanka.mixflix.core.model.MediaType

/**
 * Reads en.yts.lu list pages (catalogue, browse, search).
 *
 * The results are the cards inside the page's results grid. A listing with nothing to show
 * (a genre the type does not have, a page past the last one) comes back as the site's home
 * page, which has no results grid but about 150 "New releases" cards. Those cards are not
 * results, so a page without the grid counts as empty.
 */
internal object YtsHtmlParser {

    data class ListPage(val items: List<MediaItem>, val hasNext: Boolean)

    private const val RESULTS_GRID = "<div class=\"grid grid-cols-2"
    private const val CARD_START = "<div class=\"card group\""

    private val ID_REGEX = Regex("""data-id="(\d+)"""")
    private val KIND_REGEX = Regex("""data-kind="(movies|series)"""")
    private val LANG_REGEX = Regex("""data-lang="([a-z]{2,3})"""")
    private val HREF_REGEX = Regex("""<a\s+href="(https://en\.yts\.lu/[^"]+)"""")
    private val TITLE_ATTR_REGEX = Regex("""<a\s[^>]*title="([^"]+)"""")
    private val H3_REGEX = Regex("""<h3[^>]*>([^<]+)</h3>""")
    private val YEAR_SPAN_REGEX = Regex("""<p[^>]*>\s*<span>(\d{4})</span>""")
    private val RATING_REGEX = Regex("""★\s*(\d+(?:\.\d+)?)""")
    private val IMG_REGEX = Regex("""<img\s+src="([^"]*)"(?:\s+data-fb="([^"]*)")?""")
    private val NEXT_PAGE_REGEX = Regex("""rel="next"""")

    /** "Chicago Med (2015) · TV series" → "Chicago Med (2015)". */
    private val KIND_SUFFIX_REGEX = Regex("""\s*·\s*(?:Movie|TV series|Series)\s*$""", RegexOption.IGNORE_CASE)
    private val YEAR_IN_TITLE_REGEX = Regex("""\s*\((\d{4})\)\s*$""")
    private val NUMERIC_ENTITY_REGEX = Regex("""&#(x[0-9a-fA-F]+|\d+);""")

    fun parseListPage(html: String, baseUrl: String): ListPage {
        val gridStart = html.indexOf(RESULTS_GRID)
        if (gridStart < 0) return ListPage(emptyList(), hasNext = false)
        val gridEnd = html.indexOf("<nav", gridStart).takeIf { it >= 0 } ?: html.length
        val items = html.substring(gridStart, gridEnd)
            .split(CARD_START)
            .drop(1)
            .mapNotNull { parseCard(it, baseUrl) }
            .distinctBy { "${it.mediaType}_${it.id}" }
        return ListPage(items, hasNext = NEXT_PAGE_REGEX.containsMatchIn(html))
    }

    private fun parseCard(card: String, baseUrl: String): MediaItem? {
        val ytsId = ID_REGEX.find(card)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val kind = KIND_REGEX.find(card)?.groupValues?.get(1) ?: return null
        val href = HREF_REGEX.find(card)?.groupValues?.get(1) ?: return null

        val attrTitle = TITLE_ATTR_REGEX.find(card)?.groupValues?.get(1)?.let(::decodeHtml)
            ?.replace(KIND_SUFFIX_REGEX, "")?.trim().orEmpty()
        val attrYear = YEAR_IN_TITLE_REGEX.find(attrTitle)
        val title = H3_REGEX.find(card)?.groupValues?.get(1)?.let(::decodeHtml)?.trim()?.takeIf { it.isNotEmpty() }
            ?: attrYear?.let { attrTitle.removeRange(it.range).trim() }?.takeIf { it.isNotEmpty() }
            ?: attrTitle
        if (title.isEmpty()) return null
        val year = YEAR_SPAN_REGEX.find(card)?.groupValues?.get(1) ?: attrYear?.groupValues?.get(1).orEmpty()

        val img = IMG_REGEX.find(card)
        val src = img?.groupValues?.get(1).orEmpty()
        val fallback = img?.groupValues?.get(2).orEmpty()
        val poster = when {
            src.startsWith("http") -> src
            fallback.startsWith("http") -> fallback
            fallback.startsWith("/") -> "$baseUrl$fallback"
            else -> null
        }

        return MediaItem(
            // Negative, so a YTS id is never taken for a TMDB id.
            id = -ytsId,
            title = title,
            overview = "",
            posterUrl = poster,
            backdropUrl = null,
            releaseYear = year,
            rating = RATING_REGEX.find(card)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0,
            mediaType = if (kind == "series") MediaType.TV else MediaType.MOVIE,
            ytsUrl = href,
            originalLanguage = LANG_REGEX.find(card)?.groupValues?.get(1).orEmpty()
        )
    }

    fun decodeHtml(s: String): String = s
        .replace(NUMERIC_ENTITY_REGEX) { m ->
            val code = m.groupValues[1]
            val value = if (code.startsWith("x")) code.drop(1).toIntOrNull(16) else code.toIntOrNull()
            value?.takeIf(Character::isValidCodePoint)?.let { String(Character.toChars(it)) } ?: m.value
        }
        .replace("&apos;", "'")
        .replace("&quot;", "\"")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")
}
