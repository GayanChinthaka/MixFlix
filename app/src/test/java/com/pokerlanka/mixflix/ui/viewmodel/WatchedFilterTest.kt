package com.pokerlanka.mixflix.ui.viewmodel

import com.pokerlanka.mixflix.core.database.WatchHistoryEntity
import com.pokerlanka.mixflix.core.model.MediaItem
import com.pokerlanka.mixflix.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class WatchedFilterTest {

    private fun item(id: Int, type: MediaType = MediaType.MOVIE) = MediaItem(
        id = id, title = "Title $id", overview = "", posterUrl = null, backdropUrl = null,
        releaseYear = "2024", rating = 7.0, mediaType = type
    )

    private fun history(key: String) = WatchHistoryEntity(
        profileId = "guest", key = key, mediaId = key.substringAfter('_').toInt(),
        mediaType = key.substringBefore('_'), title = key, posterUrl = null, backdropUrl = null
    )

    @Test
    fun rowsLeaveOutWatchedTitles() {
        val state = HomeUiState(
            isLoading = false,
            heroItem = item(1),
            trendingMovies = listOf(item(1), item(2)),
            trendingTv = listOf(item(1, MediaType.TV), item(3, MediaType.TV)),
            popularMovies = listOf(item(2), item(4)),
            topRatedMovies = listOf(item(4))
        )
        val result = WatchedFilter.home(state, setOf("movie_1", "movie_4", "tv_3"))
        assertEquals(listOf(item(2)), result.trendingMovies)
        // A series with the same number as a watched movie stays.
        assertEquals(listOf(item(1, MediaType.TV)), result.trendingTv)
        assertEquals(listOf(item(2)), result.popularMovies)
        assertEquals(emptyList<MediaItem>(), result.topRatedMovies)
    }

    @Test
    fun aWatchedTopTitleMakesWayForTheNextTrendingMovie() {
        val state = HomeUiState(heroItem = item(1), trendingMovies = listOf(item(1), item(2)))
        assertEquals(item(2), WatchedFilter.home(state, setOf("movie_1")).heroItem)
    }

    @Test
    fun continueWatchingLeavesOutWatchedTitles() {
        val list = listOf(history("movie_1"), history("tv_5"), history("movie_6"))
        assertEquals(listOf(history("tv_5"), history("movie_6")), WatchedFilter.history(list, setOf("movie_1")))
    }

    @Test
    fun nothingWatchedChangesNothing() {
        val state = HomeUiState(heroItem = item(1), trendingMovies = listOf(item(1)))
        assertSame(state, WatchedFilter.home(state, emptySet()))
    }
}
