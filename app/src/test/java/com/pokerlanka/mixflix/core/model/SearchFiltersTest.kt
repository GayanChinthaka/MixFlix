package com.pokerlanka.mixflix.core.model

import com.pokerlanka.mixflix.core.network.YtsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SearchFiltersTest {

    @Test
    fun ytsOnlyAsksForGenresATypeHas() {
        // YTS series have no Horror, and movies have no Kids: asking would return the home page.
        assertEquals(listOf(MediaType.MOVIE), SearchFilters(category = SearchCategory.HORROR).mediaTypes(SearchProvider.YTS))
        assertEquals(listOf(MediaType.TV), SearchFilters(category = SearchCategory.KIDS).mediaTypes(SearchProvider.YTS))
        assertEquals(
            emptyList<MediaType>(),
            SearchFilters(type = SearchType.TV, category = SearchCategory.FILM_NOIR).mediaTypes(SearchProvider.YTS)
        )
        assertEquals("Sport", SearchCategory.SPORT.ytsGenre(MediaType.MOVIE))
        assertEquals("Sports", SearchCategory.SPORT.ytsGenre(MediaType.TV))
    }

    @Test
    fun aNetworkMeansSeriesOnly() {
        val filters = SearchFilters(network = SearchNetwork.NETFLIX)
        assertEquals(listOf(MediaType.TV), filters.mediaTypes(SearchProvider.TMDB))
        assertEquals(listOf(MediaType.TV), filters.mediaTypes(SearchProvider.YTS))
    }

    @Test
    fun switchingToYtsDropsChoicesYtsCannotAnswer() {
        val tmdb = SearchFilters(
            category = SearchCategory.ACTION,
            minRating = 3,
            sort = SearchSort.MOST_VOTED,
            language = "si",
            network = SearchNetwork.AMC
        )

        val yts = tmdb.sanitizedFor(SearchProvider.YTS)

        assertEquals(SearchCategory.ACTION, yts.category)
        // YTS answers every rating from 1+: total pages fall 2037 → 2012 → 1963 → 1843 for any, 1+, 3+, 4+.
        assertEquals(3, yts.minRating)
        assertEquals(SearchSort.POPULAR, yts.sort)
        assertEquals("si", yts.language)
        assertNull(yts.network)
    }

    @Test
    fun switchingToTmdbDropsYtsOnlyChoices() {
        val yts = SearchFilters(category = SearchCategory.XXX, minRating = 7, language = "ja", network = SearchNetwork.NETFLIX)

        val tmdb = yts.sanitizedFor(SearchProvider.TMDB)

        assertNull(tmdb.category)
        assertEquals(7, tmdb.minRating)
        assertEquals("ja", tmdb.language)
        assertEquals(SearchNetwork.NETFLIX, tmdb.network)
    }

    @Test
    fun tmdbDoesNotOfferCategoriesThatWouldRepeatAnother() {
        // On TMDB, Events and Sports & Events were the Sport keyword, and XXX was 18+.
        val tmdb = SearchProvider.TMDB.categories
        assertFalse(SearchCategory.EVENTS in tmdb)
        assertFalse(SearchCategory.SPORTS_EVENTS in tmdb)
        assertFalse(SearchCategory.XXX in tmdb)
        assertTrue(SearchCategory.SPORT in tmdb)
        assertTrue(SearchCategory.entries.all { it.isAvailableOn(SearchProvider.YTS) })
    }

    @Test
    fun releasedOnlyLeavesOutTitlesNotOutYet() {
        fun movie(date: String, year: String = date.take(4)) =
            MediaItem(1, "X", "", null, null, year, 7.0, MediaType.MOVIE, releaseDate = date)
        val today = "2026-12-07"
        val on = SearchFilters(releasedOnly = true)
        assertTrue(on.allowsRelease(movie("2026-12-01"), today))
        assertFalse(on.allowsRelease(movie("2026-12-16"), today))
        // YTS titles carry only a year.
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
    fun yearRangesInYtsForm() {
        assertEquals("2026", YearRange.THIS_YEAR.ytsValue(now = 2026))
        assertEquals("2025", YearRange.LAST_YEAR.ytsValue(now = 2026))
        assertEquals("2020-2025", YearRange.LAST_FIVE.ytsValue(now = 2026))
        assertEquals("2010-2019", YearRange.LAST_TEN.ytsValue(now = 2026))
        assertEquals("1900-2009", YearRange.OLDER.ytsValue(now = 2026))
    }

    @Test
    fun ytsAppliesEveryFilterToTextSearches() {
        val filters = SearchFilters(language = "ja", network = SearchNetwork.NETFLIX)
        assertTrue(filters.hasBrowseOnlyFilters(SearchProvider.TMDB))
        assertFalse(filters.hasBrowseOnlyFilters(SearchProvider.YTS))
        // A language is checked on TMDB text results too.
        assertFalse(SearchFilters(language = "ja").hasBrowseOnlyFilters(SearchProvider.TMDB))
    }

    @Test
    fun plainTextOnYtsUsesTheSiteSearch() {
        assertFalse(YtsRepository.usesListSearch(SearchFilters()))
        assertFalse(YtsRepository.usesListSearch(SearchFilters(type = SearchType.MOVIE)))
        assertTrue(YtsRepository.usesListSearch(SearchFilters(sort = SearchSort.LATEST)))
        assertTrue(YtsRepository.usesListSearch(SearchFilters(network = SearchNetwork.NETFLIX)))
        assertTrue(YtsRepository.usesListSearch(SearchFilters(language = "ta")))
    }
}
