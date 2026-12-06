package com.pokerlanka.mixflix.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class ReleaseDatesTest {

    @Test
    fun futureDateIsUpcoming() {
        assertTrue(ReleaseDates.isUpcoming("2026-12-18", today = "2026-12-06"))
    }

    @Test
    fun todayAndPastAreReleased() {
        assertFalse(ReleaseDates.isUpcoming("2026-12-06", today = "2026-12-06"))
        assertFalse(ReleaseDates.isUpcoming("2010-07-15", today = "2026-12-06"))
    }

    @Test
    fun missingOrPartialDateIsNotUpcoming() {
        assertFalse(ReleaseDates.isUpcoming("", today = "2026-12-06"))
        assertFalse(ReleaseDates.isUpcoming("2027", today = "2026-12-06"))
    }

    @Test
    fun displayFallsBackToRawTextWhenUnreadable() {
        assertEquals("soon", ReleaseDates.display("soon", Locale.US))
    }
}
