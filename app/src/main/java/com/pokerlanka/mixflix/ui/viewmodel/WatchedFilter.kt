package com.pokerlanka.mixflix.ui.viewmodel

import com.pokerlanka.mixflix.core.database.WatchHistoryEntity
import com.pokerlanka.mixflix.core.model.MediaItem

/**
 * Home leaves out the titles the viewer marked as watched: in its rows and in Continue
 * Watching. Search still finds them, and clearing the mark brings them back. [watched]
 * holds keys such as "movie_603" or "tv_1399".
 */
object WatchedFilter {

    fun key(item: MediaItem): String = "${item.mediaType.apiPath}_${item.id}"

    fun items(items: List<MediaItem>, watched: Set<String>): List<MediaItem> =
        if (watched.isEmpty()) items else items.filterNot { key(it) in watched }

    fun history(history: List<WatchHistoryEntity>, watched: Set<String>): List<WatchHistoryEntity> =
        if (watched.isEmpty()) history else history.filterNot { it.key in watched }

    /** The Home rows without watched titles; the big title on top is the first trending movie left. */
    fun home(state: HomeUiState, watched: Set<String>): HomeUiState {
        if (watched.isEmpty()) return state
        val trendingMovies = items(state.trendingMovies, watched)
        return state.copy(
            heroItem = state.heroItem?.takeIf { key(it) !in watched } ?: trendingMovies.firstOrNull(),
            trendingMovies = trendingMovies,
            trendingTv = items(state.trendingTv, watched),
            popularMovies = items(state.popularMovies, watched),
            popularTv = items(state.popularTv, watched),
            topRatedMovies = items(state.topRatedMovies, watched)
        )
    }
}
