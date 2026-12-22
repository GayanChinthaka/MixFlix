package com.pokerlanka.mixflix.core.network

import com.google.gson.annotations.SerializedName
import com.pokerlanka.mixflix.core.adblock.AdBlockEngine
import com.pokerlanka.mixflix.core.model.Episode
import com.pokerlanka.mixflix.core.model.MediaDetails
import com.pokerlanka.mixflix.core.model.MediaItem
import com.pokerlanka.mixflix.core.model.MediaPage
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.SeasonSummary
import com.pokerlanka.mixflix.core.model.TitleVideo
import com.pokerlanka.mixflix.core.model.Trailer
import com.pokerlanka.mixflix.core.model.Trailers
import com.pokerlanka.mixflix.core.util.AppLog
import com.pokerlanka.mixflix.core.util.suspendRunCatching
import android.content.Context
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Response
import com.pokerlanka.mixflix.core.model.SearchCategory
import com.pokerlanka.mixflix.core.model.SearchFilters
import com.pokerlanka.mixflix.core.model.SearchSort
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.File
import java.util.concurrent.TimeUnit

private const val TMDB_BASE_URL = "https://api.themoviedb.org/3/"
// Set TMDB_API_KEY in local.properties (or as an environment variable on CI).
private val TMDB_API_KEY: String = com.pokerlanka.mixflix.BuildConfig.TMDB_API_KEY
private const val IMAGE_BASE = "https://image.tmdb.org/t/p/"
private const val TMDB_HTTP_CACHE_BYTES = 20L * 1024 * 1024
private const val TMDB_CACHE_MAX_AGE_SECONDS = 600
private const val DETAILS_VIDEO_LANGUAGES = "en,null"

interface TmdbApi {
    @GET("trending/movie/week")
    suspend fun trendingMovies(@Query("api_key") key: String = TMDB_API_KEY, @Query("page") page: Int = 1): TmdbListResponse

    @GET("trending/tv/week")
    suspend fun trendingTv(@Query("api_key") key: String = TMDB_API_KEY, @Query("page") page: Int = 1): TmdbListResponse

    @GET("movie/popular")
    suspend fun popularMovies(@Query("api_key") key: String = TMDB_API_KEY, @Query("page") page: Int = 1): TmdbListResponse

    @GET("tv/popular")
    suspend fun popularTv(@Query("api_key") key: String = TMDB_API_KEY, @Query("page") page: Int = 1): TmdbListResponse

    @GET("movie/top_rated")
    suspend fun topRatedMovies(@Query("api_key") key: String = TMDB_API_KEY, @Query("page") page: Int = 1): TmdbListResponse

    @GET("search/multi")
    suspend fun searchMulti(
        @Query("query") query: String,
        @Query("api_key") key: String = TMDB_API_KEY,
        @Query("page") page: Int = 1
    ): TmdbListResponse

    /** Browse by category, year and rating. [type] is "movie" or "tv". */
    @GET("discover/{type}")
    suspend fun discover(
        @Path("type") type: String,
        @Query("with_genres") genreId: Int? = null,
        @Query("with_keywords") keywordId: Int? = null,
        @Query("certification_country") certificationCountry: String? = null,
        @Query("certification") certification: String? = null,
        @Query("primary_release_date.gte") movieFrom: String? = null,
        @Query("primary_release_date.lte") movieTo: String? = null,
        @Query("first_air_date.gte") tvFrom: String? = null,
        @Query("first_air_date.lte") tvTo: String? = null,
        @Query("with_original_language") originalLanguage: String? = null,
        @Query("with_networks") networkId: Int? = null,
        @Query("vote_average.gte") minRating: Int? = null,
        // Without a minimum, titles with two votes of 10 fill the top of rating filters.
        @Query("vote_count.gte") minVotes: Int? = null,
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("include_adult") includeAdult: Boolean = false,
        @Query("api_key") key: String = TMDB_API_KEY,
        @Query("page") page: Int = 1
    ): TmdbListResponse

    /** With its English (and unlabelled) videos, to find a trailer in the same request. */
    @GET("movie/{id}")
    suspend fun movieDetails(
        @Path("id") id: Int,
        @Query("api_key") key: String = TMDB_API_KEY,
        @Query("append_to_response") append: String = "videos",
        @Query("include_video_language") videoLanguages: String = DETAILS_VIDEO_LANGUAGES
    ): TmdbDetailsDto

    /** With its English (and unlabelled) videos, to find a trailer in the same request. */
    @GET("tv/{id}")
    suspend fun tvDetails(
        @Path("id") id: Int,
        @Query("api_key") key: String = TMDB_API_KEY,
        @Query("append_to_response") append: String = "videos",
        @Query("include_video_language") videoLanguages: String = DETAILS_VIDEO_LANGUAGES
    ): TmdbDetailsDto

    /** [languages]: ISO 639-1 codes, comma-separated; "null" is videos without a language. */
    @GET("{type}/{id}/videos")
    suspend fun videos(
        @Path("type") type: String,
        @Path("id") id: Int,
        @Query("include_video_language") languages: String,
        @Query("api_key") key: String = TMDB_API_KEY
    ): TmdbVideosDto

    @GET("tv/{id}/season/{season}")
    suspend fun tvSeason(
        @Path("id") id: Int,
        @Path("season") season: Int,
        @Query("api_key") key: String = TMDB_API_KEY
    ): TmdbSeasonDto

    @GET("{type}/{id}/external_ids")
    suspend fun externalIds(
        @Path("type") type: String,
        @Path("id") id: Int,
        @Query("api_key") key: String = TMDB_API_KEY
    ): TmdbExternalIdsDto
}

data class TmdbExternalIdsDto(
    @SerializedName("imdb_id") val imdbId: String? = null
)

data class TmdbListResponse(
    val results: List<TmdbMediaDto> = emptyList(),
    @SerializedName("total_pages") val totalPages: Int = 1
)

data class TmdbMediaDto(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    val overview: String? = null,
    @SerializedName("poster_path") val posterPath: String? = null,
    @SerializedName("backdrop_path") val backdropPath: String? = null,
    @SerializedName("release_date") val releaseDate: String? = null,
    @SerializedName("first_air_date") val firstAirDate: String? = null,
    @SerializedName("vote_average") val voteAverage: Double = 0.0,
    @SerializedName("vote_count") val voteCount: Int = 0,
    @SerializedName("media_type") val mediaType: String? = null,
    @SerializedName("genre_ids") val genreIds: List<Int> = emptyList(),
    @SerializedName("original_language") val originalLanguage: String? = null
)

data class TmdbGenreDto(val id: Int, val name: String)

data class TmdbSeasonSummaryDto(
    @SerializedName("season_number") val seasonNumber: Int,
    val name: String? = null,
    @SerializedName("episode_count") val episodeCount: Int = 0
)

data class TmdbDetailsDto(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    val overview: String? = null,
    @SerializedName("poster_path") val posterPath: String? = null,
    @SerializedName("backdrop_path") val backdropPath: String? = null,
    @SerializedName("release_date") val releaseDate: String? = null,
    @SerializedName("first_air_date") val firstAirDate: String? = null,
    @SerializedName("vote_average") val voteAverage: Double = 0.0,
    val runtime: Int? = null,
    @SerializedName("episode_run_time") val episodeRunTime: List<Int>? = null,
    val genres: List<TmdbGenreDto> = emptyList(),
    val seasons: List<TmdbSeasonSummaryDto>? = null,
    @SerializedName("original_language") val originalLanguage: String? = null,
    val videos: TmdbVideosDto? = null
)

data class TmdbVideosDto(
    val results: List<TmdbVideoDto>? = null
)

data class TmdbVideoDto(
    val key: String? = null,
    val site: String? = null,
    val type: String? = null,
    val official: Boolean? = null,
    @SerializedName("published_at") val publishedAt: String? = null
)

data class TmdbEpisodeDto(
    val id: Int,
    @SerializedName("episode_number") val episodeNumber: Int,
    @SerializedName("season_number") val seasonNumber: Int,
    val name: String? = null,
    val overview: String? = null,
    @SerializedName("still_path") val stillPath: String? = null,
    val runtime: Int? = null,
    @SerializedName("air_date") val airDate: String? = null,
    @SerializedName("vote_average") val voteAverage: Double? = null
)

data class TmdbSeasonDto(
    val episodes: List<TmdbEpisodeDto> = emptyList()
)

object NetworkModule {
    @Volatile
    private var tmdbCacheDir: File? = null

    /** Call once from Application.onCreate so the catalogue client can keep a disk cache. */
    fun init(context: Context) {
        tmdbCacheDir = File(context.cacheDir, "http_tmdb")
    }

    /** Shared client for video, subtitles and remote control. No disk cache: video must not fill it. */
    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                if (AdBlockEngine.shouldBlock(url)) {
                    Response.Builder()
                        .request(req)
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(204)
                        .message("Blocked by Moviepire AdBlock")
                        .body(okhttp3.ResponseBody.create(null, ByteArray(0)))
                        .build()
                } else {
                    chain.proceed(req)
                }
            }
            .build()
    }

    private val tmdbHttpCache: Cache? by lazy {
        tmdbCacheDir?.let { Cache(it, TMDB_HTTP_CACHE_BYTES) }
    }

    /**
     * Catalogue client: same connections as [okHttpClient], plus a small disk cache so tabs,
     * details and the home rows don't refetch the same lists for 10 minutes.
     */
    private val tmdbClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .cache(tmdbHttpCache)
            .addNetworkInterceptor { chain ->
                val response = chain.proceed(chain.request())
                if (response.isSuccessful) {
                    response.newBuilder()
                        .header("Cache-Control", "public, max-age=$TMDB_CACHE_MAX_AGE_SECONDS")
                        .removeHeader("Pragma")
                        .build()
                } else {
                    response
                }
            }
            .build()
    }

    fun clearHttpCache() {
        runCatching { tmdbHttpCache?.evictAll() }
    }

    val tmdbApi: TmdbApi by lazy {
        Retrofit.Builder()
            .baseUrl(TMDB_BASE_URL)
            .client(tmdbClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TmdbApi::class.java)
    }
}

/**
 * @param isTv picks image sizes: TV screens get larger posters and backdrops than phones.
 */
private const val SEARCH_PAGES_WITH_FILTERS = 3
private const val DISCOVER_MIN_VOTES = 100

class TmdbRepository(
    isTv: Boolean,
    private val api: TmdbApi = NetworkModule.tmdbApi
) {
    private val posterBase = IMAGE_BASE + if (isTv) "w500" else "w342"
    private val backdropBase = IMAGE_BASE + if (isTv) "w1280" else "w780"
    private val stillBase = IMAGE_BASE + "w300"

    suspend fun getTrendingMovies(): List<MediaItem> =
        api.trendingMovies().results.mapNotNull { it.toMediaItem(MediaType.MOVIE) }

    suspend fun getTrendingTv(): List<MediaItem> =
        api.trendingTv().results.mapNotNull { it.toMediaItem(MediaType.TV) }

    suspend fun getPopularMovies(): List<MediaItem> =
        api.popularMovies().results.mapNotNull { it.toMediaItem(MediaType.MOVIE) }

    suspend fun getPopularTv(): List<MediaItem> =
        api.popularTv().results.mapNotNull { it.toMediaItem(MediaType.TV) }

    suspend fun getTopRatedMovies(): List<MediaItem> =
        api.topRatedMovies().results.mapNotNull { it.toMediaItem(MediaType.MOVIE) }

    /**
     * Text search narrowed by [filters]. TMDB cannot filter a text search, so with filters
     * on, each [page] reads several TMDB pages and filters them here, so enough results are left.
     */
    suspend fun search(query: String, filters: SearchFilters = SearchFilters(), page: Int = 1): MediaPage {
        if (query.isBlank()) return MediaPage.EMPTY
        val q = query.trim()
        val pagesPerLoad = if (filters.isActive) SEARCH_PAGES_WITH_FILTERS else 1
        val firstApiPage = (page - 1) * pagesPerLoad + 1
        val lastApiPage = firstApiPage + pagesPerLoad - 1
        val responses = coroutineScope {
            (firstApiPage..lastApiPage).map { p ->
                async {
                    // The first page failing is a real error; the others are extra and may be missing.
                    if (p == firstApiPage) api.searchMulti(q, page = p)
                    else suspendRunCatching { api.searchMulti(q, page = p) }.getOrNull()
                }
            }.awaitAll().filterNotNull()
        }
        val totalPages = responses.first().totalPages
        val items = responses.flatMap { it.results }.mapNotNull { dto ->
            when (dto.mediaType) {
                "movie" -> dto.toMediaItem(MediaType.MOVIE)
                "tv" -> dto.toMediaItem(MediaType.TV)
                else -> null
            }
        }.distinctBy { "${it.mediaType}_${it.id}" }
            .filter { filters.matches(it) }
            .let { filters.sorted(it) }
        return MediaPage(items, hasMore = totalPages > lastApiPage)
    }

    /** Browse without search text. With both types allowed, movies and series are interleaved. */
    suspend fun discover(filters: SearchFilters, page: Int = 1): MediaPage = coroutineScope {
        val (fromYear, toYear) = filters.year?.bounds() ?: (null to null)
        // Released only, and "Latest" (which would otherwise open with films that are not
        // out yet), stop at today.
        val capAtToday = filters.releasedOnly || (filters.sort == SearchSort.LATEST && toYear == null)
        val todayCap = java.time.LocalDate.now().toString().takeIf { capAtToday }
        val from = fromYear?.let { "$it-01-01" }
        val to = listOfNotNull(toYear?.let { "$it-12-31" }, todayCap).minOrNull()
        val needsVotes = filters.minRating > 0 || filters.sort == SearchSort.RATING
        val includeAdult = filters.category == SearchCategory.ADULT_RATED
        val responses = filters.mediaTypes().map { type ->
            async {
                val cat = filters.category?.queryFor(type)
                val isMovie = type == MediaType.MOVIE
                api.discover(
                    type = type.apiPath,
                    genreId = cat?.genreId,
                    keywordId = cat?.keywordId,
                    certificationCountry = "US".takeIf { cat?.adultRated == true },
                    certification = "R|NC-17".takeIf { cat?.adultRated == true },
                    movieFrom = from.takeIf { isMovie },
                    movieTo = to.takeIf { isMovie },
                    tvFrom = from.takeIf { !isMovie },
                    tvTo = to.takeIf { !isMovie },
                    originalLanguage = filters.language,
                    networkId = filters.network?.tmdbId.takeIf { !isMovie },
                    minRating = filters.minRating.takeIf { it > 0 },
                    minVotes = DISCOVER_MIN_VOTES.takeIf { needsVotes },
                    sortBy = if (isMovie) filters.sort.movieKey else filters.sort.tvKey,
                    includeAdult = includeAdult,
                    page = page
                ).let { response -> response to response.results.mapNotNull { it.toMediaItem(type) } }
            }
        }.awaitAll()
        val lists = responses.map { it.second }
        val longest = lists.maxOfOrNull { it.size } ?: 0
        val merged = (0 until longest).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }
        // Each list is already in order; merging two needs one more pass.
        MediaPage(
            items = if (lists.size > 1 && filters.sort != SearchSort.POPULAR) filters.sorted(merged) else merged,
            hasMore = responses.any { (response, _) -> response.totalPages > page }
        )
    }

    suspend fun getDetails(id: Int, type: MediaType): MediaDetails {
        val dto = when (type) {
            MediaType.MOVIE -> api.movieDetails(id)
            MediaType.TV -> api.tvDetails(id)
        }
        return MediaDetails(
            id = dto.id,
            title = dto.title ?: dto.name ?: "Untitled",
            overview = dto.overview.orEmpty(),
            posterUrl = dto.posterPath?.let { "$posterBase$it" },
            backdropUrl = dto.backdropPath?.let { "$backdropBase$it" },
            releaseYear = (dto.releaseDate ?: dto.firstAirDate)?.take(4).orEmpty(),
            rating = dto.voteAverage,
            runtimeMinutes = dto.runtime ?: dto.episodeRunTime?.firstOrNull(),
            genres = dto.genres.map { it.name },
            mediaType = type,
            releaseDate = (dto.releaseDate ?: dto.firstAirDate).orEmpty(),
            originalLanguage = dto.originalLanguage.orEmpty(),
            trailer = dto.videos.trailer(),
            seasons = dto.seasons.orEmpty()
                .filter { it.seasonNumber > 0 }
                .map { SeasonSummary(it.seasonNumber, it.name ?: "Season ${it.seasonNumber}", it.episodeCount) }
        )
    }

    /**
     * A trailer in [language], the title's own, for a title with none in English. Null when
     * there is none or TMDB did not answer: the details show without a trailer.
     */
    suspend fun getTrailer(id: Int, type: MediaType, language: String): Trailer? =
        suspendRunCatching { api.videos(type.apiPath, id, "$language,null").trailer() }
            .onFailure { AppLog.w("No trailer list for ${type.apiPath} $id in $language", it) }
            .getOrNull()

    private fun TmdbVideosDto?.trailer(): Trailer? = Trailers.pick(
        this?.results.orEmpty().mapNotNull { v ->
            TitleVideo(
                site = v.site ?: return@mapNotNull null,
                key = v.key ?: return@mapNotNull null,
                type = v.type.orEmpty(),
                official = v.official == true,
                publishedAt = v.publishedAt.orEmpty()
            )
        }
    )

    suspend fun getImdbId(id: Int, type: MediaType): String? =
        suspendRunCatching { api.externalIds(type.apiPath, id).imdbId }
            .onFailure { AppLog.w("No IMDb id for ${type.apiPath} $id; subtitle search will use the title", it) }
            .getOrNull()

    suspend fun getEpisodes(tvId: Int, seasonNumber: Int): List<Episode> =
        api.tvSeason(tvId, seasonNumber).episodes.map { ep ->
            Episode(
                id = ep.id,
                episodeNumber = ep.episodeNumber,
                seasonNumber = ep.seasonNumber,
                name = ep.name ?: "Episode ${ep.episodeNumber}",
                overview = ep.overview.orEmpty(),
                stillUrl = ep.stillPath?.let { "$stillBase$it" },
                runtimeMinutes = ep.runtime,
                airDate = ep.airDate.orEmpty(),
                rating = ep.voteAverage ?: 0.0
            )
        }

    private fun TmdbMediaDto.toMediaItem(defaultType: MediaType): MediaItem? {
        val resolvedTitle = title ?: name ?: return null
        return MediaItem(
            id = id,
            title = resolvedTitle,
            overview = overview.orEmpty(),
            posterUrl = posterPath?.let { "$posterBase$it" },
            backdropUrl = backdropPath?.let { "$backdropBase$it" },
            releaseYear = (releaseDate ?: firstAirDate)?.take(4).orEmpty(),
            rating = voteAverage,
            mediaType = defaultType,
            genreIds = genreIds,
            releaseDate = (releaseDate ?: firstAirDate).orEmpty(),
            voteCount = voteCount,
            originalLanguage = originalLanguage.orEmpty()
        )
    }
}
