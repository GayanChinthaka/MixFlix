package com.pokerlanka.mixflix.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamSpeedTest {

    private val master = """
        #EXTM3U
        #EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=9000000,BANDWIDTH=800000,RESOLUTION=640x360
        360/index.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=5000000,RESOLUTION=1920x1080
        1080/index.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=12000000,RESOLUTION=3840x2160
        https://cdn.example/2160/index.m3u8
    """.trimIndent()

    @Test
    fun `measures the best version up to 1080p`() {
        assertEquals("https://host.example/movie/1080/index.m3u8", StreamSpeed.bestVariant(master, "https://host.example/movie/master.m3u8"))
    }

    @Test
    fun `a media playlist has no versions`() {
        assertNull(StreamSpeed.bestVariant("#EXTM3U\n#EXTINF:6.0,\nseg0.ts\n", "https://host.example/a.m3u8"))
    }

    @Test
    fun `reads the first segments`() {
        val media = "#EXTM3U\n#EXT-X-MAP:URI=\"init.mp4\"\n#EXTINF:6.0,\nseg0.ts\n#EXTINF:6.0,\n/abs/seg1.ts\n#EXTINF:6.0,\nseg2.ts\n"
        assertEquals(
            listOf("https://host.example/v/seg0.ts", "https://host.example/abs/seg1.ts"),
            StreamSpeed.segments(media, "https://host.example/v/index.m3u8", 2)
        )
    }
}
