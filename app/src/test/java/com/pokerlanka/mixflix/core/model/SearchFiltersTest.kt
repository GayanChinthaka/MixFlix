package com.pokerlanka.mixflix.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SearchFiltersTest {

    @Test
    fun onlyTypesTheCategoryHasAreAskedFor() {
        // TMDB series have no Horror genre, and movies have no Kids genre.
        assertEquals(listOf(MediaType.MOVIE), SearchFilters(category = SearchCategory.HORROR).mediaTypes())
        assertEquals(listOf(MediaType.TV), SearchFilters(category = SearchCategory.KIDS).mediaTypes())
        assertEquals(
            emptyList<MediaType>(),
            SearchFilters(type = SearchType.TV, category = SearchCategory.HISTORY).mediaTypes()
        )
    }

    @Test
    fun aNetworkMeansSeriesOnly() {
        val filters = SearchFilters(network = SearchNetwork.NETFLIX)
        assertEquals(listOf(MediaType.TV), filters.mediaTypes())
    }

    @Test
    fun everyCategoryCanBeAskedOfTmdb() {
        assertTrue(SearchCategory.entries.all { c -> MediaType.entries.any { c.queryFor(it) != null } })
    }

    @Test
    fun releasedOnlyLeavesOutTitlesNotOutYet() {
        fun movie(date: String, year: String = date.take(4)) =
            MediaItem(1, "X", "", null, null, year, 7.0, MediaType.MOVIE, releaseDate = date)
        val today = "2026-12-07"
        val on = SearchFilters(releasedOnly = true)
        assertTrue(on.allowsRelease(movie("2026-12-01"), today))
        assertFalse(on.allowsRelease(movie("2026-12-16"), today))
        // A title with no release date is judged by its year.
        assertTrue(on.allowsRelease(movie(date = "", year = "2026"), today))
        assertFalse(on.allowsRelease(movie(date = "", year = "2027"), today))
        // Off: everything stays.
        assertTrue(SearchFilters().allowsRelease(movie("2026-12-16"), today))
        assertEquals(1, on.activeCount)
    }

    @Test
    fun languagesHaveNames() {
        assertEquals("Japanese", languageName("ja", Locale.ENGLISH))
        assertEquals("Sinhala", languageName("si", Locale.ENGLISH))
        // TMDB's "cn" is Cantonese, not a language code of its own.
        assertEquals("Cantonese", languageName("cn", Locale.ENGLISH))
        assertEquals("XQ", languageName("xq", Locale.ENGLISH))
        assertEquals(SEARCH_LANGUAGES.size, SEARCH_LANGUAGES.toSet().size)
    }

    @Test
    fun aTmdbTextSearchKeepsOnlyTheChosenLanguage() {
        fun item(lang: String) = MediaItem(1, "Ring", "", null, null, "1998", 7.0, MediaType.MOVIE, originalLanguage = lang)
        val filters = SearchFilters(language = "ja")
        assertTrue(filters.matches(item("ja")))
        assertFalse(filters.matches(item("en")))
    }

    @Test
    fun theTenYearsBeforeTheLastFiveDoNotShareAYearWithThem() {
        // Last year sits inside the last five on purpose; the ten years before them, and
        // "before" that, each start where the next range ends.
        val (fiveFrom, _) = YearRange.LAST_FIVE.bounds(now = 2026)
        val (tenFrom, tenTo) = YearRange.LAST_TEN.bounds(now = 2026)
        val (_, olderTo) = YearRange.OLDER.bounds(now = 2026)
        assertEquals(fiveFrom!! - 1, tenTo)
        assertEquals(tenFrom!! - 1, olderTo)
    }

    @Test
    fun keywordCategoriesAndNetworksOnlyWorkWhenBrowsing() {
        assertTrue(SearchFilters(language = "ja", network = SearchNetwork.NETFLIX).hasBrowseOnlyFilters)
        assertTrue(SearchFilters(category = SearchCategory.BIOGRAPHY).hasBrowseOnlyFilters)
        // A language and a genre are checked on text results too.
        assertFalse(SearchFilters(language = "ja", category = SearchCategory.DRAMA).hasBrowseOnlyFilters)
    }
}
