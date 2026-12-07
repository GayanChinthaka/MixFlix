package com.pokerlanka.mixflix.core.model

import com.pokerlanka.mixflix.core.network.YtsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
            country = "LK",
            network = SearchNetwork.AMC
        )

        val yts = tmdb.sanitizedFor(SearchProvider.YTS)

        assertEquals(SearchCategory.ACTION, yts.category)
        // YTS answers every rating from 1+: total pages fall 2037 → 2012 → 1963 → 1843 for any, 1+, 3+, 4+.
        assertEquals(3, yts.minRating)
        assertEquals(SearchSort.POPULAR, yts.sort)
        assertNull(yts.country)
        assertNull(yts.network)
    }

    @Test
    fun switchingToTmdbDropsYtsOnlyChoices() {
        val yts = SearchFilters(category = SearchCategory.XXX, minRating = 7, country = "SE", network = SearchNetwork.NETFLIX)

        val tmdb = yts.sanitizedFor(SearchProvider.TMDB)

        assertNull(tmdb.category)
        assertEquals(7, tmdb.minRating)
        assertNull(tmdb.country)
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
    fun ytsCountriesAreSentByName() {
        assertEquals("United States", YTS_COUNTRIES["US"])
        assertTrue(SearchProvider.YTS.countries.all { it.length == 2 && it == it.uppercase() })
        assertFalse("LK" in SearchProvider.YTS.countries)
    }

    @Test
    fun yearRangesInYtsForm() {
        assertEquals("2026", YearRange.THIS_YEAR.ytsValue(now = 2026))
        assertEquals("2025", YearRange.LAST_YEAR.ytsValue(now = 2026))
        assertEquals("2020-2025", YearRange.LAST_FIVE.ytsValue(now = 2026))
        assertEquals("2010-2020", YearRange.LAST_TEN.ytsValue(now = 2026))
        assertEquals("1900-2009", YearRange.OLDER.ytsValue(now = 2026))
    }

    @Test
    fun ytsAppliesEveryFilterToTextSearches() {
        val filters = SearchFilters(country = "US", network = SearchNetwork.NETFLIX)
        assertTrue(filters.hasBrowseOnlyFilters(SearchProvider.TMDB))
        assertFalse(filters.hasBrowseOnlyFilters(SearchProvider.YTS))
    }

    @Test
    fun plainTextOnYtsUsesTheSiteSearch() {
        assertFalse(YtsRepository.usesListSearch(SearchFilters()))
        assertFalse(YtsRepository.usesListSearch(SearchFilters(type = SearchType.MOVIE)))
        assertTrue(YtsRepository.usesListSearch(SearchFilters(sort = SearchSort.LATEST)))
        assertTrue(YtsRepository.usesListSearch(SearchFilters(network = SearchNetwork.NETFLIX)))
    }
}
