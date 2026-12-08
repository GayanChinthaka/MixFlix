package com.pokerlanka.mixflix.core.player

import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamProbeTest {

    @Test
    fun `playlists without an m3u8 name are played as HLS`() {
        assertEquals(MimeTypes.APPLICATION_M3U8, StreamProbe.mimeTypeFor("https://cdn.example/hls/abc/master.m3u8?t=1"))
        assertEquals(MimeTypes.APPLICATION_M3U8, StreamProbe.mimeTypeFor("https://cdn.example/x/master.txt"))
        assertEquals(MimeTypes.APPLICATION_M3U8, StreamProbe.mimeTypeFor("https://cdn.example/playlist/12345"))
    }

    @Test
    fun `an mp4 file is played as a file`() {
        assertNull(StreamProbe.mimeTypeFor("https://cdn.example/movie/550.mp4"))
        assertNull(StreamProbe.mimeTypeFor("https://cdn.example/movie/550.MP4?token=a.m3u8"))
    }

    @Test
    fun `the first bytes tell HLS, MP4 and anything else apart`() {
        assertEquals(StreamKind.HLS, StreamProbe.classify("#EXTM3U\n#EXT-X-VERSION:3".toByteArray(), "text/plain"))
        assertEquals(StreamKind.HLS, StreamProbe.classify("\uFEFF#EXTM3U".toByteArray(), null))
        val mp4 = byteArrayOf(0, 0, 0, 0x20) + "ftypisom".toByteArray()
        assertEquals(StreamKind.MP4, StreamProbe.classify(mp4, "application/octet-stream"))
        assertEquals(StreamKind.HLS, StreamProbe.classify("garbage".toByteArray(), "application/vnd.apple.mpegurl"))
        assertEquals(StreamKind.OTHER, StreamProbe.classify("<html><body>Not found".toByteArray(), "text/html"))
        assertEquals(StreamKind.OTHER, StreamProbe.classify(ByteArray(0), null))
    }
}
