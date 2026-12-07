package com.pokerlanka.mixflix.core.network

import com.pokerlanka.mixflix.core.model.MediaItem
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.SearchCategory
import com.pokerlanka.mixflix.core.model.SearchFilters
import com.pokerlanka.mixflix.core.model.SearchSort
import com.pokerlanka.mixflix.core.model.SearchType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

/**
 * Fetches catalog, search, and filter-browse results directly from en.yts.lu when
 * Stream Source is set to YTS, and resolves YTS page URLs to TMDB IDs on demand.
 */
class YtsRepository {

    private val tmdbIdCache = ConcurrentHashMap<String, Int>()

    suspend fun getTrendingMovies(): List<MediaItem> = withContext(Dispatchers.IO) {
        fetchCards("$BASE_URL/trending/movies")
    }

    suspend fun getPopularMovies(): List<MediaItem> = withContext(Dispatchers.IO) {
        fetchCards("$BASE_URL/movies?order_by=downloads")
    }

    suspend fun getTopRatedMovies(): List<MediaItem> = withContext(Dispatchers.IO) {
        fetchCards("$BASE_URL/movies?order_by=rating")
    }

    suspend fun getTrendingTv(): List<MediaItem> = withContext(Dispatchers.IO) {
        fetchCards("$BASE_URL/series?order_by=latest")
    }

    suspend fun getPopularTv(): List<MediaItem> = withContext(Dispatchers.IO) {
        fetchCards("$BASE_URL/series?order_by=downloads")
    }

    suspend fun search(query: String, filters: SearchFilters, page: Int = 1): List<MediaItem> =
        withContext(Dispatchers.IO) {
            if (query.isBlank()) return@withContext emptyList()
            val q = query.trim()
            val hasFilter = filters.category != null || filters.year != null ||
                filters.minRating > 0 || !filters.country.isNullOrBlank()
            if (hasFilter) {
                return@withContext discover(filters, page, keyword = q)
            }
            if (page > 1) return@withContext emptyList()
            val url = "$BASE_URL/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", q)
                .build()
                .toString()
            fetchCards(url)
                .filter { item ->
                    when (filters.type) {
                        SearchType.ALL -> true
                        SearchType.MOVIE -> item.mediaType == MediaType.MOVIE
                        SearchType.TV -> item.mediaType == MediaType.TV
                    }
                }
                .sortedBy { item ->
                    val t = item.title.lowercase()
                    val ql = q.lowercase()
                    when {
                        t == ql -> 0
                        t.startsWith(ql) -> 1
                        t.contains(ql) -> 2
                        else -> 3
                    }
                }
        }

    suspend fun discover(filters: SearchFilters, page: Int = 1, keyword: String? = null): List<MediaItem> =
        withContext(Dispatchers.IO) {
            coroutineScope {
                val paths = when (filters.type) {
                    SearchType.MOVIE -> listOf("movies")
                    SearchType.TV -> listOf("series")
                    SearchType.ALL -> listOf("movies", "series")
                }
                val lists = paths.map { path ->
                    async { fetchCards(buildBrowseUrl(path, filters, page, keyword)) }
                }.awaitAll()
                val combined = interleave(lists).distinctBy { "${it.mediaType}_${it.id}" }
                if (!keyword.isNullOrBlank()) {
                    val ql = keyword.lowercase()
                    combined.sortedBy { item ->
                        val t = item.title.lowercase()
                        when {
                            t == ql -> 0
                            t.startsWith(ql) -> 1
                            t.contains(ql) -> 2
                            else -> 3
                        }
                    }
                } else {
                    combined
                }
            }
        }

    /**
     * Extracts the TMDB ID embedded in a YTS movie/series page (e.g. from lightserv/embed URLs).
     */
    suspend fun resolveTmdbId(ytsUrl: String): Int? = withContext(Dispatchers.IO) {
        tmdbIdCache[ytsUrl]?.let { return@withContext it }
        val html = fetchHtml(ytsUrl) ?: return@withContext null
        val match = TMDB_ID_REGEX.find(html) ?: return@withContext null
        val id = match.groupValues.drop(1).firstOrNull { it.isNotBlank() }?.toIntOrNull()
        if (id != null && id > 0) {
            tmdbIdCache[ytsUrl] = id
        }
        id
    }

    private fun buildBrowseUrl(path: String, filters: SearchFilters, page: Int, keyword: String? = null): String {
        val builder = "$BASE_URL/$path".toHttpUrl().newBuilder()
            .addQueryParameter("page", page.toString())

        if (!keyword.isNullOrBlank()) {
            builder.addQueryParameter("keyword", keyword)
        }
        filters.category?.let { cat ->
            builder.addQueryParameter("genre", cat.toYtsGenre(isSeries = path == "series"))
        }
        val (fromYear, toYear) = filters.year?.bounds() ?: (null to null)
        if (fromYear != null) builder.addQueryParameter("year", fromYear.toString())
        if (toYear != null) builder.addQueryParameter("year_to", toYear.toString())
        if (filters.minRating > 0) builder.addQueryParameter("rating", filters.minRating.toString())
        if (!filters.country.isNullOrBlank()) builder.addQueryParameter("country", filters.country)

        val orderBy = when (filters.sort) {
            SearchSort.POPULAR -> "downloads"
            SearchSort.LATEST -> "latest"
            SearchSort.OLDEST -> "oldest"
            SearchSort.RATING -> "rating"
            SearchSort.MOST_VOTED -> "downloads"
            SearchSort.ALPHABETICAL -> "alphabetical"
        }
        builder.addQueryParameter("order_by", orderBy)
        return builder.build().toString()
    }

    private fun fetchCards(url: String): List<MediaItem> {
        val html = fetchHtml(url) ?: return emptyList()
        return CARD_REGEX.findAll(html).mapNotNull { m ->
            val ytsId = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val kind = m.groupValues[2]
            val href = m.groupValues[3]
            val rawTitle = decodeHtml(m.groupValues[4])
            val imgSrc = m.groupValues[5]
            val fallbackSrc = m.groupValues[6]

            val mediaType = if (kind == "series") MediaType.TV else MediaType.MOVIE
            val cleaned = rawTitle
                .replace(Regex("\\s*·\\s*(Movie|Series)\\s*$"), "")
                .trim()
            val yearMatch = YEAR_IN_TITLE_REGEX.find(cleaned)
            val year = yearMatch?.groupValues?.get(1).orEmpty()
            val title = if (yearMatch != null) cleaned.removeRange(yearMatch.range).trim() else cleaned

            val poster = when {
                imgSrc.startsWith("http") -> imgSrc
                fallbackSrc.startsWith("http") -> fallbackSrc
                fallbackSrc.startsWith("/") -> "$BASE_URL$fallbackSrc"
                else -> null
            }

            MediaItem(
                id = -ytsId,
                title = title.ifBlank { cleaned },
                overview = "",
                posterUrl = poster,
                backdropUrl = null,
                releaseYear = year,
                rating = 0.0,
                mediaType = mediaType,
                ytsUrl = href
            )
        }.distinctBy { "${it.mediaType}_${it.id}" }.toList()
    }

    private fun fetchHtml(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        NetworkModule.okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            resp.body?.string()
        }
    }.getOrNull()

    private fun SearchCategory.toYtsGenre(isSeries: Boolean): String = when (this) {
        SearchCategory.ACTION -> "Action"
        SearchCategory.ADVENTURE -> "Adventure"
        SearchCategory.ANIMATION -> "Animation"
        SearchCategory.BIOGRAPHY -> "Biography"
        SearchCategory.COMEDY -> "Comedy"
        SearchCategory.CRIME -> "Crime"
        SearchCategory.DOCUMENTARY -> "Documentary"
        SearchCategory.DRAMA -> "Drama"
        SearchCategory.EVENTS -> "Events"
        SearchCategory.FAMILY -> "Family"
        SearchCategory.FANTASY -> "Fantasy"
        SearchCategory.FILM_NOIR -> "Film-Noir"
        SearchCategory.GAME_SHOW -> "Game-Show"
        SearchCategory.HISTORY -> "History"
        SearchCategory.HORROR -> "Horror"
        SearchCategory.KIDS -> "Kids"
        SearchCategory.MUSIC -> "Music"
        SearchCategory.MUSICAL -> "Musical"
        SearchCategory.MYSTERY -> "Mystery"
        SearchCategory.NEWS -> "News"
        SearchCategory.POLITICS -> "Politics"
        SearchCategory.REALITY -> "Reality"
        SearchCategory.ROMANCE -> "Romance"
        SearchCategory.SCIENCE_FICTION -> "Sci-Fi"
        SearchCategory.SHORT -> "Short"
        SearchCategory.SOAP -> "Soap"
        SearchCategory.SPORT -> if (isSeries) "Sports" else "Sport"
        SearchCategory.SPORTS_EVENTS -> "Sports & Events"
        SearchCategory.TALK -> "Talk"
        SearchCategory.THRILLER -> "Thriller"
        SearchCategory.TV_MOVIE -> "TV Movie"
        SearchCategory.WAR -> "War"
        SearchCategory.WESTERN -> "Western"
        SearchCategory.XXX -> "XXX"
        SearchCategory.ADULT_RATED -> "18+"
    }

    private fun interleave(lists: List<List<MediaItem>>): List<MediaItem> {
        if (lists.size <= 1) return lists.firstOrNull().orEmpty()
        val maxLen = lists.maxOfOrNull { it.size } ?: 0
        return buildList {
            for (i in 0 until maxLen) {
                for (list in lists) {
                    if (i < list.size) add(list[i])
                }
            }
        }
    }

    private fun decodeHtml(s: String): String = s
        .replace("&amp;", "&")
        .replace("&#039;", "'")
        .replace("&apos;", "'")
        .replace("&quot;", "\"")
        .replace("&lt;", "<")
        .replace("&gt;", ">")

    companion object {
        private const val BASE_URL = "https://en.yts.lu"
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 Chrome/124.0.0.0 Mobile Safari/537.36"

        private val YEAR_IN_TITLE_REGEX = Regex("\\s*\\((\\d{4})\\)\\s*$")
        private val TMDB_ID_REGEX = Regex(
            """lightserv\\?/(?:movie|tv)\\?/(\d+)|embed\\?/(?:movie|tv)\\?/(\d+)|vidfast\.pro\\?/(?:movie|tv)\\?/(\d+)"""
        )
        private val CARD_REGEX = Regex(
            """data-id="(\d+)"\s+data-kind="(movies|series)"[^>]*>\s*<a\s+href="(https://en\.yts\.lu/[^"]+)"[^>]*title="([^"]+)"[\s\S]{0,600}?<img\s+src="([^"]*)"(?:\s+data-fb="([^"]*)")?""",
            RegexOption.IGNORE_CASE
        )
    }
}
