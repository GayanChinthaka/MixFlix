package com.pokerlanka.mixflix.core.network

import com.pokerlanka.mixflix.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cards are shaped like en.yts.lu's on 2026-12-07, cut down to the parts the parser reads. */
class YtsHtmlParserTest {

    private val base = "https://en.yts.lu"

    private fun card(
        id: Int,
        kind: String,
        slug: String,
        titleAttr: String,
        h3: String?,
        year: String,
        rating: String? = null,
        img: String = """<img src="https://image.tmdb.org/t/p/w342/$slug.jpg" data-fb="/img/w342/$slug.jpg" alt="x">"""
    ) = """
        <div class="card group" data-id="$id" data-kind="$kind" data-lang="en">
          <a href="https://en.yts.lu/$kind/$slug" class="block" title="$titleAttr">
            <div class="poster">$img</div>
            ${rating?.let { """<span class="pill r-high" title="Rating out of 10">★ $it</span>""" }.orEmpty()}
            ${h3?.let { """<h3 class="mt-2.5 truncate">$it</h3>""" }.orEmpty()}
            <p class="mt-0.5 flex gap-2 text-xs text-muted"><span>$year</span><span class="truncate">x</span></p>
          </a>
        </div>
    """

    private fun listPage(cards: String, next: Boolean, after: String = "") = """
        <html><head><title>TV series - page 2 - YTS</title></head><body>
        <form>filters</form>
        <div class="grid grid-cols-2 gap-x-4 gap-y-6">$cards</div>
        <nav>${if (next) """<a href="https://en.yts.lu/series?page=3" rel="next" class="btn">Next</a>""" else ""}</nav>
        $after
        </body></html>
    """

    @Test
    fun readsTheCardsInTheResultsGrid() {
        val html = listPage(
            card(651, "series", "chicago-med-2015", "Chicago Med (2015) · TV series", "Chicago Med", "2015", "7.6") +
                card(22417, "movies", "the-batman-2022", "The Batman (2022) · Movie", "The Batman", "2022", "7.8"),
            next = true
        )

        val page = YtsHtmlParser.parseListPage(html, base)

        assertEquals(2, page.items.size)
        val series = page.items[0]
        assertEquals(-651, series.id)
        assertEquals(MediaType.TV, series.mediaType)
        assertEquals("Chicago Med", series.title)
        assertEquals("2015", series.releaseYear)
        assertEquals(7.6, series.rating, 0.001)
        assertEquals("https://en.yts.lu/series/chicago-med-2015", series.ytsUrl)
        assertEquals("en", series.originalLanguage)
        assertEquals("https://image.tmdb.org/t/p/w342/chicago-med-2015.jpg", series.posterUrl)
        assertEquals(MediaType.MOVIE, page.items[1].mediaType)
        assertTrue(page.hasNext)
    }

    @Test
    fun theHomePageThatAnEmptyListingReturnsHasNoResults() {
        // Asking for a genre a type does not have, or a page past the end, returns the home
        // page: no results grid, but rows of new releases that are not results.
        val home = """
            <html><head><title>YTS</title></head><body>
            <section><h2>New releases</h2><div class="row-scroll">
            ${card(96355, "movies", "la-ola-2025", "La ola (2025) · Movie", "La ola", "2025")}
            ${card(1, "series", "psyren-2026", "PSYREN (2026) · TV series", "PSYREN", "2026")}
            </div></section></body></html>
        """

        val page = YtsHtmlParser.parseListPage(home, base)

        assertTrue(page.items.isEmpty())
        assertFalse(page.hasNext)
    }

    @Test
    fun cardsAfterTheGridAreNotResults() {
        val html = listPage(
            card(5, "movies", "a-2020", "A (2020) · Movie", "A", "2020"),
            next = false,
            after = card(6, "movies", "b-2021", "B (2021) · Movie", "B", "2021")
        )

        val page = YtsHtmlParser.parseListPage(html, base)

        assertEquals(listOf("A"), page.items.map { it.title })
        assertFalse(page.hasNext)
    }

    @Test
    fun withoutAHeadingTheTitleAttributeLosesItsYearAndKind() {
        val html = listPage(
            card(651, "series", "chicago-med-2015", "Chicago Med (2015) · TV series", h3 = null, year = "2015"),
            next = false
        )

        val item = YtsHtmlParser.parseListPage(html, base).items.single()

        assertEquals("Chicago Med", item.title)
        assertEquals("2015", item.releaseYear)
        assertEquals(0.0, item.rating, 0.0)
    }

    @Test
    fun aRelativeFallbackPosterGetsTheSiteAddress() {
        val html = listPage(
            card(7, "movies", "x-2020", "X (2020) · Movie", "X", "2020", img = """<img src="" data-fb="/img/w342/x.jpg">"""),
            next = false
        )

        assertEquals("https://en.yts.lu/img/w342/x.jpg", YtsHtmlParser.parseListPage(html, base).items.single().posterUrl)
    }

    @Test
    fun noPosterAtAllIsNull() {
        val html = listPage(card(8, "movies", "y-2020", "Y (2020) · Movie", "Y", "2020", img = ""), next = false)

        assertNull(YtsHtmlParser.parseListPage(html, base).items.single().posterUrl)
    }

    @Test
    fun decodesNamedAndNumericEntities() {
        assertEquals("Harry Potter and the Sorcerer's Stone", YtsHtmlParser.decodeHtml("Harry Potter and the Sorcerer&#039;s Stone"))
        assertEquals("Tom & Jerry", YtsHtmlParser.decodeHtml("Tom &amp; Jerry"))
        assertEquals("Amélie", YtsHtmlParser.decodeHtml("Am&#xe9;lie"))
        assertEquals("&#99999999;", YtsHtmlParser.decodeHtml("&#99999999;"))
    }
}
