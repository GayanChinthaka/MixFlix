package com.pokerlanka.mixflix.core.model

/** A video TMDB lists for a title: a trailer, teaser, clip and so on. */
data class TitleVideo(
    val site: String,
    val key: String,
    /** "Trailer", "Teaser", "Clip", "Featurette", "Behind the Scenes"... */
    val type: String,
    val official: Boolean,
    /** When it was published, ISO 8601 as TMDB writes it; empty if unknown. */
    val publishedAt: String = ""
)

/** A trailer on YouTube. */
data class Trailer(val youtubeKey: String) {
    /**
     * The YouTube app, other YouTube players and browsers all open this address. Not
     * "vnd.youtube:": some players take that one too, and crash on it.
     */
    val watchUrl: String get() = "https://www.youtube.com/watch?v=$youtubeKey"
}

object Trailers {

    private val YOUTUBE_KEY = Regex("[A-Za-z0-9_-]{6,20}")

    /**
     * The trailer to show for a title, or null when TMDB has none. Only YouTube trailers and
     * teasers count. A trailer comes before a teaser, an official video before a fan upload,
     * and then the newest, which is usually the final trailer.
     */
    fun pick(videos: List<TitleVideo>): Trailer? = videos
        .filter { it.site.equals("YouTube", ignoreCase = true) && YOUTUBE_KEY.matches(it.key) }
        .filter { it.type == "Trailer" || it.type == "Teaser" }
        .sortedWith(
            compareBy<TitleVideo> { if (it.type == "Trailer") 0 else 1 }
                .thenBy { if (it.official) 0 else 1 }
                .thenByDescending { it.publishedAt }
        )
        .firstOrNull()
        ?.let { Trailer(it.key) }
}
