package com.pokerlanka.mixflix.core.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamUrlFilterTest {

    @Test
    fun acceptsPlainHlsAndMp4Streams() {
        assertTrue(StreamUrlFilter.isLikelyStream("https://cdn.example.com/hls/abc/master.m3u8"))
        assertTrue(StreamUrlFilter.isLikelyStream("https://cdn.example.com/video/movie.mp4?token=1"))
        assertTrue(StreamUrlFilter.isLikelyStream("https://cdn.example.com/x/master.txt"))
    }

    @Test
    fun acceptsUrlsThatOnlyContainAdsAsPartOfAWord() {
        // The old filter rejected anything containing "ads".
        assertTrue(StreamUrlFilter.isLikelyStream("https://cdn.example.com/uploads/movie/index.m3u8"))
        assertTrue(StreamUrlFilter.isLikelyStream("https://dl.example.com/downloads/film.mp4"))
        assertTrue(StreamUrlFilter.isLikelyStream("https://threads.example.com/loads/playlist.m3u8"))
    }

    @Test
    fun rejectsAdsTrailersAndPreviews() {
        assertFalse(StreamUrlFilter.isLikelyStream("https://cdn.example.com/ads/preroll.mp4"))
        assertFalse(StreamUrlFilter.isLikelyStream("https://ads.example.com/video.m3u8"))
        assertFalse(StreamUrlFilter.isLikelyStream("https://cdn.example.com/media/trailer.mp4"))
        assertFalse(StreamUrlFilter.isLikelyStream("https://cdn.example.com/vast/ad-1.mp4"))
        assertFalse(StreamUrlFilter.isLikelyStream("https://cdn.example.com/preview/clip.m3u8"))
    }

    @Test
    fun rejectsNonMediaAndScripts() {
        assertFalse(StreamUrlFilter.isLikelyStream("https://cdn.example.com/player.js"))
        assertFalse(StreamUrlFilter.isLikelyStream("https://cdn.example.com/hls.mp4.js"))
        assertFalse(StreamUrlFilter.isLikelyStream("https://cdn.example.com/page.html"))
    }

    @Test
    fun subtitleFilesAreKept() {
        assertTrue(StreamUrlFilter.isSubtitleFile("https://cdn.example.com/subs/en.vtt"))
        assertTrue(StreamUrlFilter.isSubtitleFile("https://cdn.example.com/subs/movie.srt?token=1"))
        assertTrue(StreamUrlFilter.isSubtitleFile("https://cdn.example.com/get?file=eng.vtt"))
    }

    @Test
    fun seekBarPreviewMapsAreNotSubtitles() {
        // Shown as a subtitle, a preview map reads "sprite-01.webp#xywh=0,0,180,101".
        assertFalse(StreamUrlFilter.isSubtitleFile("https://cdn.example.com/x/thumbnails.vtt"))
        assertFalse(StreamUrlFilter.isSubtitleFile("https://cdn.example.com/x/sprite.vtt?v=2"))
        assertFalse(StreamUrlFilter.isSubtitleFile("https://cdn.example.com/storyboard/main.vtt"))
        assertFalse(StreamUrlFilter.isSubtitleFile("https://cdn.example.com/x/seek-preview.vtt"))
        assertFalse(StreamUrlFilter.isSubtitleFile("https://cdn.example.com/x/movie.mp4"))
    }
}
