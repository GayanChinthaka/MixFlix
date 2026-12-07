package com.pokerlanka.mixflix.core.network

import com.pokerlanka.mixflix.core.model.MediaItem
import com.pokerlanka.mixflix.core.model.MediaPage
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.SearchFilters
import com.pokerlanka.mixflix.core.model.SearchProvider
import com.pokerlanka.mixflix.core.model.SearchSort
import com.pokerlanka.mixflix.core.model.YTS_COUNTRIES
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Fetches catalogue, search and filter-browse results directly from en.yts.lu when the
 * stream source is YTS, and resolves YTS page URLs to TMDB ids on demand.
 *
 * Network and HTTP errors are thrown, so screens can show what went wrong and offer a retry.
 */
class YtsRepository {

    private val tmdbIdCache = ConcurrentHashMap<String, Int>()

    suspend fun getTrendingMovies(): List<MediaItem> = fetchList("$BASE_URL/trending/movies").items

    suspend fun getPopularMovies(): List<MediaItem> = fetchList("$BASE_URL/movies?order_by=downloads").items

    suspend fun getTopRatedMovies(): List<MediaItem> = fetchList("$BASE_URL/movies?order_by=rating").items

    suspend fun getTrendingTv(): List<MediaItem> = fetchList("$BASE_URL/series?order_by=latest").items

    suspend fun getPopularTv(): List<MediaItem> = fetchList("$BASE_URL/series?order_by=downloads").items

    /**
     * Text search. With list filters or a sort chosen, it searches the paged movie and series
     * lists by keyword, so every filter applies; otherwise it uses the site's own search,
     * which answers in a single page.
     */
    suspend fun search(query: String, filters: SearchFilters, page: Int = 1): MediaPage {
        val q = query.trim()
        if (q.isEmpty()) return MediaPage.EMPTY
        if (usesListSearch(filters)) return discover(filters, page, keyword = q)
        if (page > 1) return MediaPage.EMPTY
        val url = "$BASE_URL/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", q)
            .build()
            .toString()
        val types = filters.mediaTypes(SearchProvider.YTS)
        val items = fetchList(url).items.filter { it.mediaType in types }
        return MediaPage(sortByMatch(items, q), hasMore = false)
    }

    /** Browse the movie and series lists by [filters], optionally narrowed by [keyword]. */
    suspend fun discover(filters: SearchFilters, page: Int = 1, keyword: String? = null): MediaPage = coroutineScope {
        // Types the chosen genre does not exist for are skipped: YTS would answer with its home page.
        val pages = filters.mediaTypes(SearchProvider.YTS).map { type ->
            async { fetchList(buildBrowseUrl(type, filters, page, keyword)) }
        }.awaitAll()
        val items = interleave(pages.map { it.items }).distinctBy { "${it.mediaType}_${it.id}" }
        MediaPage(
            items = if (!keyword.isNullOrBlank() && filters.sort == SearchSort.POPULAR) sortByMatch(items, keyword) else items,
            hasMore = pages.any { it.hasNext }
        )
    }

    /**
     * Reads the TMDB id that a YTS movie or series page embeds in its player links. The id
     * comes early in the page, so reading stops there instead of downloading all of it.
     */
    suspend fun resolveTmdbId(ytsUrl: String): Int? {
        tmdbIdCache[ytsUrl]?.let { return it }
        val id = fetch(ytsUrl, ::findTmdbId)
        if (id != null && id > 0) tmdbIdCache[ytsUrl] = id
        return id
    }

    private fun findTmdbId(body: ResponseBody): Int? {
        val source = body.source()
        var line = source.readUtf8Line()
        while (line != null) {
            TMDB_ID_REGEX.find(line)?.let { match ->
                return match.groupValues.drop(1).firstOrNull { it.isNotBlank() }?.toIntOrNull()
            }
            line = source.readUtf8Line()
        }
        return null
    }

    private fun buildBrowseUrl(type: MediaType, filters: SearchFilters, page: Int, keyword: String?): String {
        val path = if (type == MediaType.TV) "series" else "movies"
        val builder = "$BASE_URL/$path".toHttpUrl().newBuilder()
        // The site redirects page=1 to the same URL without it.
        if (page > 1) builder.addQueryParameter("page", page.toString())
        if (!keyword.isNullOrBlank()) builder.addQueryParameter("keyword", keyword)
        filters.category?.ytsGenre(type)?.let { builder.addQueryParameter("genre", it) }
        filters.year?.let { builder.addQueryParameter("year", it.ytsValue()) }
        if (filters.minRating >= YTS_MIN_RATING) builder.addQueryParameter("rating", filters.minRating.toString())
        filters.country?.let { YTS_COUNTRIES[it] }?.let { builder.addQueryParameter("country", it) }
        if (type == MediaType.TV) filters.network?.ytsName?.let { builder.addQueryParameter("network", it) }
        val orderBy = when (filters.sort) {
            SearchSort.POPULAR, SearchSort.MOST_VOTED -> "downloads"
            SearchSort.LATEST -> "latest"
            SearchSort.OLDEST -> "oldest"
            SearchSort.RATING -> "rating"
            SearchSort.ALPHABETICAL -> "alphabetical"
        }
        builder.addQueryParameter("order_by", orderBy)
        return builder.build().toString()
    }

    private suspend fun fetchList(url: String): YtsHtmlParser.ListPage =
        fetch(url) { YtsHtmlParser.parseListPage(it.string(), BASE_URL) }

    /**
     * Runs one request and reads its body with [read] on OkHttp's thread. Cancelling the
     * coroutine cancels the request, so a search the viewer typed past stops downloading.
     */
    private suspend fun <T> fetch(url: String, read: (ResponseBody) -> T): T = suspendCancellableCoroutine { cont ->
        val call = NetworkModule.okHttpClient.newCall(
            Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        )
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                cont.resumeWith(Result.failure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                val result = runCatching {
                    response.use {
                        if (!it.isSuccessful) throw HttpStatusException(it.code, url)
                        read(it.body ?: throw IOException("Empty answer from $url"))
                    }
                }
                cont.resumeWith(result)
            }
        })
    }

    private fun sortByMatch(items: List<MediaItem>, query: String): List<MediaItem> {
        val q = query.trim().lowercase()
        return items.sortedBy { item ->
            val t = item.title.lowercase()
            when {
                t == q -> 0
                t.startsWith(q) -> 1
                t.contains(q) -> 2
                else -> 3
            }
        }
    }

    private fun interleave(lists: List<List<MediaItem>>): List<MediaItem> {
        if (lists.size <= 1) return lists.firstOrNull().orEmpty()
        val maxLen = lists.maxOf { it.size }
        return buildList {
            for (i in 0 until maxLen) {
                for (list in lists) {
                    if (i < list.size) add(list[i])
                }
            }
        }
    }

    companion object {
        private const val BASE_URL = "https://en.yts.lu"
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 Chrome/124.0.0.0 Mobile Safari/537.36"

        /** The site's rating filter starts at 5; lower choices would be ignored. */
        private const val YTS_MIN_RATING = 5

        private val TMDB_ID_REGEX = Regex(
            """lightserv\\?/(?:movie|tv)\\?/(\d+)|embed\\?/(?:movie|tv)\\?/(\d+)|vidfast\.pro\\?/(?:movie|tv)\\?/(\d+)"""
        )

        /**
         * True when a text search with these filters must use the paged lists. Plain text with
         * at most a type uses the site's own search, which the app merges with TMDB results.
         */
        fun usesListSearch(filters: SearchFilters): Boolean =
            filters.category != null || filters.year != null || filters.minRating > 0 ||
                filters.country != null || filters.network != null || filters.sort != SearchSort.POPULAR
    }
}
