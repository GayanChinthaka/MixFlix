package com.pokerlanka.mixflix.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class TmdbImagesTest {

    private val poster = "https://image.tmdb.org/t/p/w342/abc.jpg"

    @Test
    fun picksTheSmallestSizeThatCoversTheCard() {
        // Home card on a 440 dpi phone: 124 dp ≈ 341 px.
        assertEquals("https://image.tmdb.org/t/p/w342/abc.jpg", TmdbImages.posterForWidth(poster, 341))
        // Search grid cell on the same phone: about 480 px.
        assertEquals("https://image.tmdb.org/t/p/w500/abc.jpg", TmdbImages.posterForWidth(poster, 480))
        // 1080p Android TV card: 150 dp at 2x = 300 px.
        assertEquals("https://image.tmdb.org/t/p/w342/abc.jpg", TmdbImages.posterForWidth(poster.replace("w342", "w500"), 300))
    }

    @Test
    fun neverGoesPastTheCap() {
        assertEquals("https://image.tmdb.org/t/p/w500/abc.jpg", TmdbImages.posterForWidth(poster, 1200))
        assertEquals("https://image.tmdb.org/t/p/w780/abc.jpg", TmdbImages.posterForWidth(poster, 1200, maxWidth = 780))
    }

    @Test
    fun leavesOtherAddressesAlone() {
        val yts = "https://en.yts.lu/img/w342/abc.jpg"
        assertEquals(yts, TmdbImages.posterForWidth(yts, 600))
    }
}
