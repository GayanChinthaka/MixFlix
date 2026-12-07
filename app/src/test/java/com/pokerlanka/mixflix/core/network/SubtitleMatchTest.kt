package com.pokerlanka.mixflix.core.network

import com.pokerlanka.mixflix.core.model.MediaType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleMatchTest {

    // What the title search returns for "Avatar Aang: The Last Airbender" (2026, IMDb tt18259538).
    private val oldFilm = OpenSubRestDto(imdbId = "938283", kind = "movie", movieName = "The Last Airbender")
    private val seriesEpisode = OpenSubRestDto(
        imdbId = "10482696", seriesImdbId = "9018736", season = "1", episode = "1",
        kind = "episode", movieName = "\"Avatar: The Last Airbender\" Aang"
    )

    @Test
    fun dropsOtherFilmsWithSimilarTitles() {
        assertFalse(oldFilm.isFor("18259538", "Avatar Aang: The Last Airbender", MediaType.MOVIE, 1, 1))
        assertFalse(seriesEpisode.isFor("18259538", "Avatar Aang: The Last Airbender", MediaType.MOVIE, 1, 1))
    }

    @Test
    fun keepsTheSameFilm() {
        val same = OpenSubRestDto(imdbId = "18259538", kind = "movie", movieName = "Avatar Aang: The Last Airbender")
        assertTrue(same.isFor("18259538", "Avatar Aang: The Last Airbender", MediaType.MOVIE, 1, 1))
    }

    @Test
    fun withoutAnImdbIdTheTitleMustMatchExactly() {
        assertFalse(oldFilm.isFor("", "Avatar Aang: The Last Airbender", MediaType.MOVIE, 1, 1))
        assertTrue(oldFilm.isFor("", "The Last Airbender", MediaType.MOVIE, 1, 1))
    }

    @Test
    fun episodesMustBeTheSameSeriesSeasonAndEpisode() {
        assertTrue(seriesEpisode.isFor("9018736", "Avatar: The Last Airbender", MediaType.TV, 1, 1))
        assertFalse(seriesEpisode.isFor("9018736", "Avatar: The Last Airbender", MediaType.TV, 1, 2))
        assertFalse(seriesEpisode.isFor("417299", "Avatar: The Last Airbender", MediaType.TV, 1, 1))
        assertTrue(seriesEpisode.isFor("", "Avatar: The Last Airbender", MediaType.TV, 1, 1))
        assertFalse(seriesEpisode.isFor("", "The Last Airbender", MediaType.TV, 1, 1))
    }
}
