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

/**
 * Where search and browse results come from. The YTS stream source has its own catalogue;
 * every other source uses TMDB. Each offers different filter choices.
 */
enum class SearchProvider {
    TMDB, YTS;

    val categories: List<SearchCategory>
        get() = SearchCategory.entries.filter { it.isAvailableOn(this) }

    /** 0 means any rating. Both answer 1+ to 9+ (YTS checked by its page counts on 2026-12-07). */
    val ratingOptions: List<Int>
        get() = listOf(0) + (1..9).toList()

    /** YTS has no vote counts: Most voted would be the same list as Popular. */
    val sorts: List<SearchSort>
        get() = if (this == YTS) SearchSort.entries - SearchSort.MOST_VOTED else SearchSort.entries

    val networks: List<SearchNetwork>
        get() = SearchNetwork.entries.filter { this == TMDB || it.ytsName != null }
}

val SourceProvider.searchProvider: SearchProvider
    get() = if (this == SourceProvider.YTS) SearchProvider.YTS else SearchProvider.TMDB

/**
 * How one category is asked of TMDB for one media type: a genre, a keyword, or (for 18+)
 * the US R / NC-17 age ratings.
 */
data class CategoryQuery(val genreId: Int? = null, val keywordId: Int? = null, val adultRated: Boolean = false)

/**
 * Categories, named as on the categories list the app's users know. Movies and series use
 * different TMDB genres, and some categories exist for only one of them (null = none).
 * Events, Sports & Events and XXX are YTS genres with no TMDB equivalent of their own, so
 * TMDB does not offer them. Ids were checked against the TMDB API on 2026-12-06.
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
    EVENTS(R.string.genre_events, null, null),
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
    SPORTS_EVENTS(R.string.genre_sports_events, null, null),
    TALK(R.string.genre_talk, null, CategoryQuery(10767)),
    THRILLER(R.string.genre_thriller, CategoryQuery(53), null),
    TV_MOVIE(R.string.genre_tv_movie, CategoryQuery(10770), null),
    WAR(R.string.genre_war, CategoryQuery(10752), CategoryQuery(10768)),
    WESTERN(R.string.genre_western, CategoryQuery(37), CategoryQuery(37)),
    XXX(R.string.genre_xxx, null, null),
    ADULT_RATED(R.string.genre_adult_rated, CategoryQuery(adultRated = true), null);

    fun queryFor(type: MediaType): CategoryQuery? = if (type == MediaType.MOVIE) movie else tv

    /** The genre name YTS uses for this category and type, or null when YTS has none. */
    fun ytsGenre(type: MediaType): String? =
        if (type == MediaType.MOVIE) YTS_MOVIE_GENRES[this] else YTS_SERIES_GENRES[this]

    fun isAvailableOn(provider: SearchProvider): Boolean = MediaType.entries.any { type ->
        when (provider) {
            SearchProvider.TMDB -> queryFor(type) != null
            SearchProvider.YTS -> ytsGenre(type) != null
        }
    }

    /** Genres can be checked on search results; keywords and age ratings only when browsing. */
    val worksWithText: Boolean get() = listOfNotNull(movie, tv).all { it.genreId != null }
}

/**
 * Genre names on en.yts.lu, read from its filter lists on 2026-12-07. Movies and series have
 * different lists; asking for a genre a type does not have returns the site's home page.
 */
private val YTS_MOVIE_GENRES: Map<SearchCategory, String> = mapOf(
    SearchCategory.ADULT_RATED to "18+",
    SearchCategory.ACTION to "Action",
    SearchCategory.ADVENTURE to "Adventure",
    SearchCategory.ANIMATION to "Animation",
    SearchCategory.BIOGRAPHY to "Biography",
    SearchCategory.COMEDY to "Comedy",
    SearchCategory.CRIME to "Crime",
    SearchCategory.DOCUMENTARY to "Documentary",
    SearchCategory.DRAMA to "Drama",
    SearchCategory.FAMILY to "Family",
    SearchCategory.FANTASY to "Fantasy",
    SearchCategory.FILM_NOIR to "Film-Noir",
    SearchCategory.GAME_SHOW to "Game-Show",
    SearchCategory.HISTORY to "History",
    SearchCategory.HORROR to "Horror",
    SearchCategory.MUSIC to "Music",
    SearchCategory.MUSICAL to "Musical",
    SearchCategory.MYSTERY to "Mystery",
    SearchCategory.NEWS to "News",
    SearchCategory.REALITY to "Reality",
    SearchCategory.ROMANCE to "Romance",
    SearchCategory.SCIENCE_FICTION to "Sci-Fi",
    SearchCategory.SHORT to "Short",
    SearchCategory.SPORT to "Sport",
    SearchCategory.SPORTS_EVENTS to "Sports & Events",
    SearchCategory.TALK to "Talk",
    SearchCategory.THRILLER to "Thriller",
    SearchCategory.TV_MOVIE to "TV Movie",
    SearchCategory.WAR to "War",
    SearchCategory.WESTERN to "Western",
    SearchCategory.XXX to "XXX"
)

private val YTS_SERIES_GENRES: Map<SearchCategory, String> = mapOf(
    SearchCategory.ADULT_RATED to "18+",
    SearchCategory.ACTION to "Action",
    SearchCategory.ADVENTURE to "Adventure",
    SearchCategory.ANIMATION to "Animation",
    SearchCategory.COMEDY to "Comedy",
    SearchCategory.CRIME to "Crime",
    SearchCategory.DOCUMENTARY to "Documentary",
    SearchCategory.DRAMA to "Drama",
    SearchCategory.EVENTS to "Events",
    SearchCategory.FAMILY to "Family",
    SearchCategory.FANTASY to "Fantasy",
    SearchCategory.HISTORY to "History",
    SearchCategory.KIDS to "Kids",
    SearchCategory.MYSTERY to "Mystery",
    SearchCategory.NEWS to "News",
    SearchCategory.POLITICS to "Politics",
    SearchCategory.REALITY to "Reality",
    SearchCategory.ROMANCE to "Romance",
    SearchCategory.SCIENCE_FICTION to "Sci-Fi",
    SearchCategory.SOAP to "Soap",
    SearchCategory.SPORT to "Sports",
    SearchCategory.SPORTS_EVENTS to "Sports & Events",
    SearchCategory.TALK to "Talk",
    SearchCategory.WAR to "War",
    SearchCategory.WESTERN to "Western"
)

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

    /** The range as YTS writes it in its year filter: "2025" or "2020-2025". */
    fun ytsValue(now: Int = currentYear()): String {
        val (from, to) = bounds(now)
        val first = from ?: YTS_FIRST_YEAR
        val last = to ?: now
        return if (first == last) "$first" else "$first-$last"
    }

    companion object {
        fun currentYear(): Int = Calendar.getInstance().get(Calendar.YEAR)
        private const val YTS_FIRST_YEAR = 1900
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
 * Original languages offered as a filter, as ISO 639-1 codes the way TMDB and YTS write
 * them ("cn" is TMDB's code for Cantonese). Both sources take any of these; one with no
 * titles in it gives an empty list. Sinhala included: YTS has a few Sinhala films.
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

/**
 * TV networks and streaming services, with TMDB network ids checked on 2026-12-06 and the
 * name en.yts.lu uses (null when YTS does not list it), checked on 2026-12-07.
 */
enum class SearchNetwork(val displayName: String, val tmdbId: Int, val ytsName: String?) {
    NETFLIX("Netflix", 213, "Netflix"),
    PRIME_VIDEO("Prime Video", 1024, "Prime Video"),
    DISNEY_PLUS("Disney+", 2739, "Disney+"),
    HBO("HBO", 49, "HBO"),
    HBO_MAX("HBO Max", 3186, "HBO Max"),
    APPLE_TV("Apple TV+", 2552, "Apple TV"),
    HULU("Hulu", 453, "Hulu"),
    PARAMOUNT_NETWORK("Paramount Network", 2076, null),
    AMC("AMC", 174, null),
    SHOWTIME("Showtime", 67, "Showtime"),
    STARZ("Starz", 318, null),
    BBC_ONE("BBC One", 4, "BBC One"),
    ABC("ABC", 2, "ABC"),
    NBC("NBC", 6, "NBC"),
    CBS("CBS", 16, "CBS"),
    FOX("FOX", 19, "FOX")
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

    /**
     * Filters that TMDB can only apply when browsing, so they are skipped for text searches.
     * YTS applies every filter to a text search.
     */
    fun hasBrowseOnlyFilters(provider: SearchProvider): Boolean =
        provider == SearchProvider.TMDB &&
            ((category != null && !category.worksWithText) || network != null)

    /** The media types these filters allow on [provider]. */
    fun mediaTypes(provider: SearchProvider = SearchProvider.TMDB): List<MediaType> = when (type) {
        SearchType.ALL -> listOf(MediaType.MOVIE, MediaType.TV)
        SearchType.MOVIE -> listOf(MediaType.MOVIE)
        SearchType.TV -> listOf(MediaType.TV)
    }.filter { t ->
        category == null || when (provider) {
            SearchProvider.TMDB -> category.queryFor(t) != null
            SearchProvider.YTS -> category.ytsGenre(t) != null
        }
    }.filter { network == null || it == MediaType.TV }

    /** Drops choices [provider] does not offer, so a source change leaves no filter that does nothing. */
    fun sanitizedFor(provider: SearchProvider): SearchFilters = copy(
        category = category?.takeIf { it in provider.categories },
        minRating = minRating.takeIf { it in provider.ratingOptions } ?: 0,
        sort = sort.takeIf { it in provider.sorts } ?: SearchSort.POPULAR,
        network = network?.takeIf { it in provider.networks }
    )

    /** Applies the filters a TMDB text search can check on its results. */
    fun matches(item: MediaItem): Boolean {
        if (item.mediaType !in mediaTypes(SearchProvider.TMDB)) return false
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
     * [today], or, for YTS titles, which carry only a year, a later year.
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
