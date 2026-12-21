package com.pokerlanka.mixflix.core.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class WatchHistoryArtworkTest {

    private fun entry(poster: String?, backdrop: String?, positionMs: Long = 0L) = WatchHistoryEntity(
        profileId = "guest",
        key = "movie_864692",
        mediaId = 864692,
        mediaType = "movie",
        title = "Pathaan",
        posterUrl = poster,
        backdropUrl = backdrop,
        positionMs = positionMs,
        updatedAt = 1L
    )

    @Test
    fun saveWithoutArtworkKeepsTheSavedPoster() {
        val saved = entry("https://image.tmdb.org/t/p/w500/p.jpg", "https://image.tmdb.org/t/p/w1280/b.jpg")
        val result = entry(null, null, positionMs = 60_000L).withArtworkFrom(saved)
        assertEquals(saved.posterUrl, result.posterUrl)
        assertEquals(saved.backdropUrl, result.backdropUrl)
        assertEquals(60_000L, result.positionMs)
    }

    @Test
    fun newArtworkIsKept() {
        val saved = entry("https://image.tmdb.org/t/p/w500/old.jpg", null)
        val result = entry("https://image.tmdb.org/t/p/w500/new.jpg", null).withArtworkFrom(saved)
        assertEquals("https://image.tmdb.org/t/p/w500/new.jpg", result.posterUrl)
    }

    @Test
    fun nothingSavedChangesNothing() {
        val item = entry(null, null)
        assertSame(item, item.withArtworkFrom(null))
    }
}
