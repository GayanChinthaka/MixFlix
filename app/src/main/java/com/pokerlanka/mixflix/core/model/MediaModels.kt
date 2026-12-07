package com.pokerlanka.mixflix.core.model

enum class MediaType(val apiPath: String) {
    MOVIE("movie"),
    TV("tv")
}

data class MediaItem(
    val id: Int,
    val title: String,
    val overview: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val releaseYear: String,
    val rating: Double,
    val mediaType: MediaType,
    val genreIds: List<Int> = emptyList(),
    /** First release (movie) or first air date (series), "yyyy-MM-dd"; empty if unknown. */
    val releaseDate: String = "",
    val voteCount: Int = 0,
    val ytsUrl: String? = null,
    /** Original language, ISO 639-1 as TMDB writes it ("ja"; "cn" is Cantonese); empty if unknown. */
    val originalLanguage: String = ""
)

/** One page of search or browse results, and whether the source has another page after it. */
data class MediaPage(val items: List<MediaItem>, val hasMore: Boolean) {
    companion object {
        val EMPTY = MediaPage(emptyList(), hasMore = false)
    }
}

data class SeasonSummary(
    val seasonNumber: Int,
    val name: String,
    val episodeCount: Int
)

data class Episode(
    val id: Int,
    val episodeNumber: Int,
    val seasonNumber: Int,
    val name: String,
    val overview: String,
    val stillUrl: String?,
    val runtimeMinutes: Int?
)

data class MediaDetails(
    val id: Int,
    val title: String,
    val overview: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val releaseYear: String,
    val rating: Double,
    val runtimeMinutes: Int?,
    val genres: List<String>,
    val mediaType: MediaType,
    val seasons: List<SeasonSummary> = emptyList(),
    val releaseDate: String = "",
    /** Original language, ISO 639-1; empty if unknown. */
    val originalLanguage: String = ""
)

enum class SourceProvider(val displayName: String, val baseUrl: String) {
    MOVIEPIRE("Moviepire (moviepire.sc)", "https://moviepire.sc"),
    FILMPIRE("Filmpire (filmpire.cc)", "https://www.filmpire.cc"),
    YTS("YTS (en.yts.lu)", "https://en.yts.lu")
}

data class SubtitleTrack(
    val url: String,
    val label: String,
    val language: String = "en"
)

data class StreamResult(
    val streamUrl: String,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<SubtitleTrack> = emptyList(),
    val sourceLabel: String = ""
)
