package com.pokerlanka.mixflix.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrailersTest {

    private fun video(
        key: String,
        type: String = "Trailer",
        official: Boolean = true,
        site: String = "YouTube",
        publishedAt: String = "2024-01-01T00:00:00.000Z"
    ) = TitleVideo(site = site, key = key, type = type, official = official, publishedAt = publishedAt)

    @Test
    fun noVideosIsNoTrailer() {
        assertNull(Trailers.pick(emptyList()))
    }

    @Test
    fun clipsAndFeaturettesAreNotTrailers() {
        val videos = listOf(video("clip000001", type = "Clip"), video("feat000001", type = "Featurette"))
        assertNull(Trailers.pick(videos))
    }

    @Test
    fun trailerComesBeforeTeaser() {
        val videos = listOf(video("teaser0001", type = "Teaser"), video("trailer001", type = "Trailer"))
        assertEquals("trailer001", Trailers.pick(videos)?.youtubeKey)
    }

    @Test
    fun teaserIsUsedWhenThereIsNoTrailer() {
        val videos = listOf(video("clip000001", type = "Clip"), video("teaser0001", type = "Teaser"))
        assertEquals("teaser0001", Trailers.pick(videos)?.youtubeKey)
    }

    @Test
    fun officialComesBeforeFanUpload() {
        val videos = listOf(
            video("fan0000001", official = false, publishedAt = "2025-01-01T00:00:00.000Z"),
            video("official01", official = true, publishedAt = "2024-01-01T00:00:00.000Z")
        )
        assertEquals("official01", Trailers.pick(videos)?.youtubeKey)
    }

    @Test
    fun newestOfficialTrailerWins() {
        val videos = listOf(
            video("first00001", publishedAt = "2024-05-01T16:00:00.000Z"),
            video("final00001", publishedAt = "2024-08-20T16:00:00.000Z")
        )
        assertEquals("final00001", Trailers.pick(videos)?.youtubeKey)
    }

    @Test
    fun onlyYouTubeVideosWithAValidKeyCount() {
        val videos = listOf(
            video("vimeo00001", site = "Vimeo"),
            video("bad key/../x"),
            video("yswBxKPFSvA", site = "youtube", publishedAt = "2020-01-01T00:00:00.000Z")
        )
        assertEquals("yswBxKPFSvA", Trailers.pick(videos)?.youtubeKey)
    }

    @Test
    fun trailerAddress() {
        assertEquals("https://www.youtube.com/watch?v=yswBxKPFSvA", Trailer("yswBxKPFSvA").watchUrl)
    }
}
