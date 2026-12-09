package com.pokerlanka.mixflix.core.player

/**
 * Which subtitles the player lists. The app finds Sinhala and English ones, but a video can
 * carry its own in other languages (a server's stream can hold Italian ones, for example).
 */
object SubtitleLanguages {

    /**
     * True for a subtitle in Sinhala or English, or one with no language (captions in the
     * video, a file the viewer picked). Without a language code, a [label] that names another
     * language ("Italian", "Español") hides it too.
     */
    fun isShown(language: String?, label: String? = null): Boolean {
        val code = code(language)
        if (code != null) return code in SINHALA_CODES || code in ENGLISH_CODES
        val firstWord = label?.trim()?.lowercase()?.split(' ', '(', '[', '-', '•', '.', ',')?.firstOrNull()
        return firstWord.isNullOrEmpty() || firstWord !in OTHER_LANGUAGE_NAMES
    }

    /**
     * Which of [tracks] (language code, label) to turn on first for [wanted], "si" or "en":
     * the first with that language code, else the first without a code whose label names the
     * language. -1 when none is. Codes come first because names mislead: "Site Sub" holds "SI".
     */
    fun defaultIndex(tracks: List<Pair<String?, String>>, wanted: String): Int {
        val codes = if (wanted == "si") SINHALA_CODES else ENGLISH_CODES
        val names = if (wanted == "si") listOf("සිංහල", "sinhala") else listOf("english")
        val byCode = tracks.indexOfFirst { (language, _) -> code(language) in codes }
        if (byCode >= 0) return byCode
        return tracks.indexOfFirst { (language, label) ->
            code(language) == null && names.any { it in label.lowercase() }
        }
    }

    /** The main part of a language code ("en" for "en-US"), or null for none or "und". */
    private fun code(language: String?): String? =
        language?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_')
            ?.takeIf { it.isNotEmpty() && it != UNDETERMINED }

    private const val UNDETERMINED = "und"

    private val SINHALA_CODES = setOf("si", "sin")
    private val ENGLISH_CODES = setOf("en", "eng")

    /** Names, in English and in the language itself, that streams use for their subtitle tracks. */
    private val OTHER_LANGUAGE_NAMES = setOf(
        "italian", "italiano", "spanish", "español", "espanol", "castellano", "french", "français", "francais",
        "german", "deutsch", "portuguese", "português", "portugues", "brazilian", "dutch", "nederlands",
        "polish", "polski", "russian", "русский", "ukrainian", "turkish", "türkçe", "turkce", "greek",
        "arabic", "العربية", "hebrew", "persian", "farsi", "hindi", "tamil", "telugu", "bengali", "urdu",
        "chinese", "中文", "japanese", "日本語", "korean", "한국어", "thai", "vietnamese", "tiếng",
        "indonesian", "malay", "romanian", "română", "hungarian", "magyar", "czech", "čeština", "slovak",
        "swedish", "svenska", "danish", "dansk", "norwegian", "norsk", "finnish", "suomi", "croatian",
        "serbian", "slovenian", "bulgarian", "lithuanian", "latvian", "estonian", "catalan", "filipino"
    )
}
