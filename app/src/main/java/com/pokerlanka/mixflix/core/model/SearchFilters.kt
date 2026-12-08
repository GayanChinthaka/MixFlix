package com.pokerlanka.mixflix.core.model

import androidx.annotation.StringRes
import com.pokerlanka.mixflix.R
import java.util.Calendar
import java.util.Locale

enum class SearchType(@StringRes val labelRes: Int) {
    ALL(R.string.search_type_all),
    MOVIE(R.string.search_type_movies),
    TV(R.string.search_type_tv)
}

/** Lowest-rating choices: 0 means any, then 1+ to 9+. */
val SEARCH_RATING_OPTIONS: List<Int> = listOf(0) + (1..9).toList()

/**
 * How one category is asked of TMDB for one media type: a genre, a keyword, or (for 18+)
 * the US R / NC-17 age ratings.
 */
data class CategoryQuery(val genreId: Int? = null, val keywordId: Int? = null, val adultRated: Boolean = false)

/**
 * Categories, named as on the categories list the app's users know. Movies and series use
 * different TMDB genres, and some categories exist for only one of them (null = none).
 * Ids were checked against the TMDB API on 2026-12-06.
 */
enum class SearchCategory(@StringRes val labelRes: Int, val movie: CategoryQuery?, val tv: CategoryQuery?) {
    ACTION(R.string.genre_action, CategoryQuery(28), CategoryQuery(10759)),
    ADVENTURE(R.string.genre_adventure, CategoryQuery(12), CategoryQuery(10759)),
    ANIMATION(R.string.genre_animation, CategoryQuery(16), CategoryQuery(16)),
    BIOGRAPHY(R.string.genre_biography, CategoryQuery(keywordId = 5565), CategoryQuery(keywordId = 5565)),
    COMEDY(R.string.genre_comedy, CategoryQuery(35), CategoryQuery(35)),
    CRIME(R.string.genre_crime, CategoryQuery(80), CategoryQuery(80)),
    DOCUMENTARY(R.string.genre_documentary, CategoryQuery(99), CategoryQuery(99)),
    DRAMA(R.string.genre_drama, CategoryQuery(18), CategoryQuery(18)),
    FAMILY(R.string.genre_family, CategoryQuery(10751), CategoryQuery(10751)),
    FANTASY(R.string.genre_fantasy, CategoryQuery(14), CategoryQuery(10765)),
    FILM_NOIR(R.string.genre_film_noir, CategoryQuery(keywordId = 9807), CategoryQuery(keywordId = 9807)),
    GAME_SHOW(R.string.genre_game_show, null, CategoryQuery(keywordId = 4325)),
    HISTORY(R.string.genre_history, CategoryQuery(36), null),
    HORROR(R.string.genre_horror, CategoryQuery(27), null),
    KIDS(R.string.genre_kids, null, CategoryQuery(10762)),
    MUSIC(R.string.genre_music, CategoryQuery(10402), null),
    MUSICAL(R.string.genre_musical, CategoryQuery(keywordId = 4344), CategoryQuery(keywordId = 4344)),
    MYSTERY(R.string.genre_mystery, CategoryQuery(9648), CategoryQuery(9648)),
    NEWS(R.string.genre_news, null, CategoryQuery(10763)),
    POLITICS(R.string.genre_politics, null, CategoryQuery(10768)),
    REALITY(R.string.genre_reality, null, CategoryQuery(10764)),
    ROMANCE(R.string.genre_romance, CategoryQuery(10749), null),
    SCIENCE_FICTION(R.string.genre_science_fiction, CategoryQuery(878), CategoryQuery(10765)),
    SHORT(R.string.genre_short, CategoryQuery(keywordId = 263548), null),
    SOAP(R.string.genre_soap, null, CategoryQuery(10766)),
    SPORT(R.string.genre_sport, CategoryQuery(keywordId = 6075), CategoryQuery(keywordId = 6075)),
    TALK(R.string.genre_talk, null, CategoryQuery(10767)),
    THRILLER(R.string.genre_thriller, CategoryQuery(53), null),
    TV_MOVIE(R.string.genre_tv_movie, CategoryQuery(10770), null),
    WAR(R.string.genre_war, CategoryQuery(10752), CategoryQuery(10768)),
    WESTERN(R.string.genre_western, CategoryQuery(37), CategoryQuery(37)),
    ADULT_RATED(R.string.genre_adult_rated, CategoryQuery(adultRated = true), null);

    fun queryFor(type: MediaType): CategoryQuery? = if (type == MediaType.MOVIE) movie else tv

    /** Genres can be checked on search results; keywords and age ratings only when browsing. */
    val worksWithText: Boolean get() = listOfNotNull(movie, tv).all { it.genreId != null }
}

/** Year ranges that move with the calendar: in 2026, 2026 / 2025 / 2020–2025 / 2010–2019 / before 2010. */
enum class YearRange {
    THIS_YEAR, LAST_YEAR, LAST_FIVE, LAST_TEN, OLDER;

    /** First and last year, either open (null). */
    fun bounds(now: Int = currentYear()): Pair<Int?, Int?> = when (this) {
        THIS_YEAR -> now to now
        LAST_YEAR -> now - 1 to now - 1
        LAST_FIVE -> now - 6 to now - 1
        LAST_TEN -> now - 16 to now - 7
        OLDER -> null to now - 17
    }

    fun contains(year: Int, now: Int = currentYear()): Boolean {
        val (from, to) = bounds(now)
        return (from == null || year >= from) && (to == null || year <= to)
    }

    companion object {
        fun currentYear(): Int = Calendar.getInstance().get(Calendar.YEAR)
    }
}

/** Sort orders, following the usual movie-site choices that TMDB can answer. */
enum class SearchSort(@StringRes val labelRes: Int, val movieKey: String, val tvKey: String) {
    POPULAR(R.string.sort_popular, "popularity.desc", "popularity.desc"),
    LATEST(R.string.sort_latest, "primary_release_date.desc", "first_air_date.desc"),
    OLDEST(R.string.sort_oldest, "primary_release_date.asc", "first_air_date.asc"),
    RATING(R.string.sort_rating, "vote_average.desc", "vote_average.desc"),
    MOST_VOTED(R.string.sort_most_voted, "vote_count.desc", "vote_count.desc"),
    ALPHABETICAL(R.string.sort_alphabetical, "title.asc", "name.asc")
}

/**
 * Original languages offered as a filter, as ISO 639-1 codes the way TMDB writes them
 * ("cn" is TMDB's code for Cantonese). One with no titles in it gives an empty list.
 */
val SEARCH_LANGUAGES = listOf(
    "en", "si", "ta", "hi", "te", "ml", "kn", "bn", "mr", "pa", "ur", "gu",
    "ja", "ko", "zh", "cn", "th", "id", "ms", "tl", "vi",
    "fr", "de", "es", "it", "pt", "ru", "tr", "ar", "fa", "he",
    "pl", "nl", "sv", "da", "no", "fi", "uk", "el", "cs", "hu", "ro"
)

/** A language's name in [displayIn] (the phone's language by default); the code if unknown. */
fun languageName(code: String, displayIn: Locale = Locale.getDefault()): String {
    // TMDB writes Cantonese as "cn", which is not a language code; Cantonese is "yue".
    val tag = if (code == "cn") "yue" else code
    return Locale(tag).getDisplayLanguage(displayIn)
        .takeIf { it.isNotBlank() && !it.equals(tag, ignoreCase = true) }
        ?.replaceFirstChar { it.titlecase(displayIn) }
        ?: code.uppercase()
}

/** TV networks and streaming services, with TMDB network ids checked on 2026-12-06. */
enum class SearchNetwork(val displayName: String, val tmdbId: Int) {
    NETFLIX("Netflix", 213),
    PRIME_VIDEO("Prime Video", 1024),
    DISNEY_PLUS("Disney+", 2739),
    HBO("HBO", 49),
    HBO_MAX("HBO Max", 3186),
    APPLE_TV("Apple TV+", 2552),
    HULU("Hulu", 453),
    PARAMOUNT_NETWORK("Paramount Network", 2076),
    AMC("AMC", 174),
    SHOWTIME("Showtime", 67),
    STARZ("Starz", 318),
    BBC_ONE("BBC One", 4),
    ABC("ABC", 2),
    NBC("NBC", 6),
    CBS("CBS", 16),
    FOX("FOX", 19)
}

data class SearchFilters(
    val type: SearchType = SearchType.ALL,
    val category: SearchCategory? = null,
    val year: YearRange? = null,
    /** Lowest rating out of 10; 0 means any. */
    val minRating: Int = 0,
    val sort: SearchSort = SearchSort.POPULAR,
    /** Original language, ISO 639-1, or null for any. */
    val language: String? = null,
    /** Series only. */
    val network: SearchNetwork? = null,
    /** Leave out titles that are not out yet. */
    val releasedOnly: Boolean = false
) {
    /** How many filters differ from the defaults; shown on Clear all. */
    val activeCount: Int
        get() = listOf(
            type != SearchType.ALL, category != null, year != null, minRating > 0,
            sort != SearchSort.POPULAR, language != null, network != null, releasedOnly
        ).count { it }

    val isActive: Boolean
        get() = activeCount > 0

    /** Filters that TMDB can only apply when browsing, so they are skipped for text searches. */
    val hasBrowseOnlyFilters: Boolean
        get() = (category != null && !category.worksWithText) || network != null

    /** The media types these filters allow. */
    fun mediaTypes(): List<MediaType> = when (type) {
        SearchType.ALL -> listOf(MediaType.MOVIE, MediaType.TV)
        SearchType.MOVIE -> listOf(MediaType.MOVIE)
        SearchType.TV -> listOf(MediaType.TV)
    }.filter { t -> category == null || category.queryFor(t) != null }
        .filter { network == null || it == MediaType.TV }

    /** Applies the filters a TMDB text search can check on its results. */
    fun matches(item: MediaItem): Boolean {
        if (item.mediaType !in mediaTypes()) return false
        val genreId = category?.queryFor(item.mediaType)?.genreId
        if (genreId != null && genreId !in item.genreIds) return false
        if (year != null) {
            val y = item.releaseYear.toIntOrNull() ?: return false
            if (!year.contains(y)) return false
        }
        if (minRating > 0 && item.rating < minRating) return false
        if (language != null && item.originalLanguage != language) return false
        return allowsRelease(item)
    }

    /**
     * False only when [releasedOnly] is on and [item] is not out yet: a release date after
     * [today], or, for a title with only a year, a later year.
     */
    fun allowsRelease(item: MediaItem, today: String = ReleaseDates.todayIso()): Boolean {
        if (!releasedOnly) return true
        if (item.releaseDate.isNotBlank()) return !ReleaseDates.isUpcoming(item.releaseDate, today)
        val year = item.releaseYear.toIntOrNull() ?: return true
        return year <= today.take(4).toInt()
    }

    /** Orders text-search results; Popular keeps TMDB's best-match order. */
    fun sorted(items: List<MediaItem>): List<MediaItem> = when (sort) {
        SearchSort.POPULAR -> items
        SearchSort.LATEST -> items.sortedByDescending { it.releaseDate }
        SearchSort.OLDEST -> items.sortedWith(compareBy({ it.releaseDate.isEmpty() }, { it.releaseDate }))
        SearchSort.RATING -> items.sortedByDescending { it.rating }
        SearchSort.MOST_VOTED -> items.sortedByDescending { it.voteCount }
        SearchSort.ALPHABETICAL -> items.sortedBy { it.title.lowercase() }
    }
}
