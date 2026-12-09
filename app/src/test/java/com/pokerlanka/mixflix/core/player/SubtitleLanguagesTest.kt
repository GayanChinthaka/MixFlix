package com.pokerlanka.mixflix.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleLanguagesTest {

    @Test
    fun `lists Sinhala and English`() {
        assertTrue(SubtitleLanguages.isShown("si"))
        assertTrue(SubtitleLanguages.isShown("sin"))
        assertTrue(SubtitleLanguages.isShown("en"))
        assertTrue(SubtitleLanguages.isShown("eng"))
        assertTrue(SubtitleLanguages.isShown("en-US"))
        assertTrue(SubtitleLanguages.isShown("EN_gb"))
    }

    @Test
    fun `hides other languages a stream carries`() {
        assertFalse(SubtitleLanguages.isShown("it", "Italian"))
        assertFalse(SubtitleLanguages.isShown("ita"))
        assertFalse(SubtitleLanguages.isShown("es-419"))
        assertFalse(SubtitleLanguages.isShown("fr"))
    }

    @Test
    fun `a language code wins over the label`() {
        // App subtitles always have a code; a file name in the label must not hide them.
        assertTrue(SubtitleLanguages.isShown("en", "English • The.French.Dispatch.2021"))
        assertTrue(SubtitleLanguages.isShown("si", "Italian movie subtitle"))
    }

    @Test
    fun `without a code, the label decides`() {
        assertFalse(SubtitleLanguages.isShown(null, "Italian"))
        assertFalse(SubtitleLanguages.isShown(null, "Italiano [Forced]"))
        assertFalse(SubtitleLanguages.isShown("und", "Español (Latinoamérica)"))
        assertTrue(SubtitleLanguages.isShown(null, "English"))
        assertTrue(SubtitleLanguages.isShown(null, "Site Sub 1"))
    }

    @Test
    fun `turns on the wanted language by its code, not by letters in a name`() {
        val tracks = listOf(
            "en" to "Site Sub 1",
            "en" to "English",
            "si" to "සිංහල (Sinhala) • Movie.2026",
            "en" to "English • Movie.French.Dispatch"
        )
        // "SITE SUB" holds "SI": the old rule chose it for Sinhala.
        assertEquals(2, SubtitleLanguages.defaultIndex(tracks, "si"))
        assertEquals(0, SubtitleLanguages.defaultIndex(tracks, "en"))
    }

    @Test
    fun `falls back to the name only for tracks without a code`() {
        assertEquals(1, SubtitleLanguages.defaultIndex(listOf(null to "Subtitle 1", null to "Sinhala"), "si"))
        assertEquals(0, SubtitleLanguages.defaultIndex(listOf("und" to "English [CC]"), "en"))
        assertEquals(-1, SubtitleLanguages.defaultIndex(listOf("en" to "English"), "si"))
        assertEquals(-1, SubtitleLanguages.defaultIndex(listOf(null to "Classic captions"), "si"))
    }

    @Test
    fun `keeps subtitles with no language at all`() {
        // Captions inside the video, for example.
        assertTrue(SubtitleLanguages.isShown(null, null))
        assertTrue(SubtitleLanguages.isShown("", ""))
        assertTrue(SubtitleLanguages.isShown("und"))
    }
}
