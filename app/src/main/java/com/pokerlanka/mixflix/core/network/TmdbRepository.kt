package com.pokerlanka.mixflix.core.network

import com.google.gson.annotations.SerializedName
import com.pokerlanka.mixflix.core.adblock.AdBlockEngine
import com.pokerlanka.mixflix.core.model.Episode
import com.pokerlanka.mixflix.core.model.MediaDetails
import com.pokerlanka.mixflix.core.model.MediaItem
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.SeasonSummary
import com.pokerlanka.mixflix.core.util.AppLog
import com.pokerlanka.mixflix.core.util.suspendRunCatching
import android.content.Context
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Response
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

    @GET("movie/{id}")
    suspend fun movieDetails(@Path("id") id: Int, @Query("api_key") key: String = TMDB_API_KEY): TmdbDetailsDto

    @GET("tv/{id}")
    suspend fun tvDetails(@Path("id") id: Int, @Query("api_key") key: String = TMDB_API_KEY): TmdbDetailsDto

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
    val results: List<TmdbMediaDto> = emptyList()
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
    @SerializedName("media_type") val mediaType: String? = null,
    @SerializedName("genre_ids") val genreIds: List<Int> = emptyList()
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
    val seasons: List<TmdbSeasonSummaryDto>? = null
)

data class TmdbEpisodeDto(
    val id: Int,
    @SerializedName("episode_number") val episodeNumber: Int,
    @SerializedName("season_number") val seasonNumber: Int,
    val name: String? = null,
    val overview: String? = null,
    @SerializedName("still_path") val stillPath: String? = null,
    val runtime: Int? = null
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

    suspend fun search(query: String): List<MediaItem> {
        if (query.isBlank()) return emptyList()
        return api.searchMulti(query.trim()).results.mapNotNull { dto ->
            when (dto.mediaType) {
                "movie" -> dto.toMediaItem(MediaType.MOVIE)
                "tv" -> dto.toMediaItem(MediaType.TV)
                else -> null
            }
        }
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
            seasons = dto.seasons.orEmpty()
                .filter { it.seasonNumber > 0 }
                .map { SeasonSummary(it.seasonNumber, it.name ?: "Season ${it.seasonNumber}", it.episodeCount) }
        )
    }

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
                runtimeMinutes = ep.runtime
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
            releaseDate = (releaseDate ?: firstAirDate).orEmpty()
        )
    }
}
