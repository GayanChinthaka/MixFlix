package com.pokerlanka.mixflix.core.model

import java.text.DateFormat
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Release dates come from TMDB as "yyyy-MM-dd". */
object ReleaseDates {

    private fun isoFormat() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }

    fun todayIso(): String = isoFormat().format(Date())

    /** True when the title has a known release date after [today]. ISO dates compare as text. */
    fun isUpcoming(releaseDate: String, today: String = todayIso()): Boolean =
        releaseDate.length == 10 && releaseDate > today

    /** "15 Dec 2026" style date in the viewer's locale, or the raw text if it cannot be read. */
    fun display(releaseDate: String, locale: Locale = Locale.getDefault()): String =
        try {
            val date = isoFormat().parse(releaseDate) ?: return releaseDate
            DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(date)
        } catch (e: ParseException) {
            releaseDate
        }
}
