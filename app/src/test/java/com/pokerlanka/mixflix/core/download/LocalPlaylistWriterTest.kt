package com.pokerlanka.mixflix.core.download

import com.pokerlanka.mixflix.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalPlaylistWriterTest {

    private fun seg(n: Int, us: Long = 6_000_000, disc: Boolean = false, init: String? = null, key: String? = null, iv: String? = null) =
        LocalSegment("v/seg_%05d.ts".format(n), us, disc, init, key, iv)

    @Test
    fun `plain playlist keeps sequence, rounds target duration up and ends`() {
        val text = LocalPlaylistWriter.media(LocalTrack(42, listOf(seg(0, 6_000_000), seg(1, 6_400_000))))
        val lines = text.lines()
        assertTrue("#EXT-X-TARGETDURATION:7" in lines)
        assertTrue("#EXT-X-MEDIA-SEQUENCE:42" in lines)
        assertTrue("#EXT-X-PLAYLIST-TYPE:VOD" in lines)
        assertTrue("#EXTINF:6.400," in lines)
        assertEquals("#EXT-X-ENDLIST", lines.last { it.isNotEmpty() })
        assertFalse(text.contains("EXT-X-KEY"))
        assertFalse(text.contains("DISCONTINUITY"))
    }

    @Test
    fun `discontinuity is written before the piece, never before the first`() {
        val text = LocalPlaylistWriter.media(LocalTrack(0, listOf(seg(0, disc = true), seg(1), seg(2, disc = true))))
        val lines = text.lines()
        assertEquals(1, lines.count { it == "#EXT-X-DISCONTINUITY" })
        assertEquals("v/seg_00002.ts", lines[lines.indexOf("#EXT-X-DISCONTINUITY") + 2])
    }

    @Test
    fun `key line only when key or IV changes, IV kept only when given`() {
        val text = LocalPlaylistWriter.media(
            LocalTrack(
                0,
                listOf(
                    seg(0, key = "v/key_0.bin"),
                    seg(1, key = "v/key_0.bin"),
                    seg(2, key = "v/key_1.bin", iv = "0x0000000000000000000000000000000A"),
                    seg(3)
                )
            )
        )
        val keys = text.lines().filter { it.startsWith("#EXT-X-KEY") }
        assertEquals(
            listOf(
                "#EXT-X-KEY:METHOD=AES-128,URI=\"v/key_0.bin\"",
                "#EXT-X-KEY:METHOD=AES-128,URI=\"v/key_1.bin\",IV=0x0000000000000000000000000000000A",
                "#EXT-X-KEY:METHOD=NONE"
            ),
            keys
        )
    }

    @Test
    fun `init piece written once and again when it changes`() {
        val text = LocalPlaylistWriter.media(
            LocalTrack(0, listOf(seg(0, init = "v/init_0.mp4"), seg(1, init = "v/init_0.mp4"), seg(2, disc = true, init = "v/init_1.mp4")))
        )
        assertEquals(
            listOf("#EXT-X-MAP:URI=\"v/init_0.mp4\"", "#EXT-X-MAP:URI=\"v/init_1.mp4\""),
            text.lines().filter { it.startsWith("#EXT-X-MAP") }
        )
    }

    @Test
    fun `master with separate audio links the group`() {
        val text = LocalPlaylistWriter.master(LocalVariant(2_500_000, 1280, 720, "avc1.64001f,mp4a.40.2"), hasAudio = true)
        assertTrue(text.contains("#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"aud\""))
        assertTrue(text.contains("URI=\"audio.m3u8\""))
        assertTrue(text.contains("#EXT-X-STREAM-INF:BANDWIDTH=2500000,RESOLUTION=1280x720,CODECS=\"avc1.64001f,mp4a.40.2\",AUDIO=\"aud\""))
        assertEquals("video.m3u8", text.lines().last { it.isNotEmpty() })
    }

    @Test
    fun `master without audio or resolution stays minimal`() {
        val text = LocalPlaylistWriter.master(LocalVariant(0), hasAudio = false)
        assertTrue(text.contains("#EXT-X-STREAM-INF:BANDWIDTH=1\n"))
        assertFalse(text.contains("AUDIO"))
    }

    @Test
    fun `piece extension keeps media types and turns disguised images into ts`() {
        assertEquals("ts", LocalPlaylistWriter.extensionFor("https://cdn.example/a/seg1.ts?token=x"))
        assertEquals("m4s", LocalPlaylistWriter.extensionFor("https://cdn.example/a/chunk.M4S"))
        assertEquals("ts", LocalPlaylistWriter.extensionFor("https://cdn.example/a/image_001.jpg"))
        assertEquals("ts", LocalPlaylistWriter.extensionFor("https://cdn.example/a/segment/12"))
        assertEquals("aac", LocalPlaylistWriter.extensionFor("audio/part.aac#frag"))
    }
}

class QualityPickerTest {

    private val options = listOf(
        QualityOption(1080, 1920, 5_000_000),
        QualityOption(720, 1280, 2_800_000),
        QualityOption(720, 1280, 2_200_000),
        QualityOption(480, 854, 1_200_000)
    )

    @Test
    fun `same height and bandwidth as before wins`() {
        assertEquals(options[2], QualityPicker.pick(options, 720, 2_200_000))
    }

    @Test
    fun `nearest height not above the wanted one, best bandwidth`() {
        assertEquals(options[1], QualityPicker.pick(options, 900))
        assertEquals(options[1], QualityPicker.pick(options, 720))
    }

    @Test
    fun `lowest when every option is above the wanted height`() {
        assertEquals(options[3], QualityPicker.pick(options, 360))
    }

    @Test
    fun `no wanted height takes the best`() {
        assertEquals(options[0], QualityPicker.pick(options, 0))
    }

    @Test
    fun `no options gives null`() {
        assertNull(QualityPicker.pick(emptyList(), 720))
    }

    @Test
    fun `distinct keeps the best of each height, best first`() {
        assertEquals(listOf(options[0], options[1], options[3]), QualityPicker.distinct(options))
    }

    @Test
    fun `estimate is bitrate times duration`() {
        assertEquals(2_500_000L / 8 * 600, QualityPicker.estimateBytes(2_500_000, 600_000_000))
        assertEquals(0L, QualityPicker.estimateBytes(0, 600_000_000))
    }
}

class DownloadHelpersTest {

    @Test
    fun `keys match the watch history for movies and add the episode for series`() {
        assertEquals("movie_603", DownloadKeys.of(MediaType.MOVIE, 603, 3, 4))
        assertEquals("tv_1399_s1e2", DownloadKeys.of(MediaType.TV, 1399, 1, 2))
    }

    @Test
    fun `subtitle format comes from the text`() {
        assertEquals("vtt", SubtitleFiles.extensionFor("﻿WEBVTT\n\n00:00.000 --> 00:01.000\nHi"))
        assertEquals("srt", SubtitleFiles.extensionFor("1\n00:00:01,000 --> 00:00:02,000\nHi"))
        assertNull(SubtitleFiles.extensionFor("<html>Not found</html>"))
    }

    @Test
    fun `gzip is recognised by its first bytes`() {
        assertTrue(SubtitleFiles.isGzip(byteArrayOf(0x1f, 0x8b.toByte(), 8)))
        assertFalse(SubtitleFiles.isGzip("1\n00".toByteArray()))
    }

    @Test
    fun `whole size from content range`() {
        assertEquals(12345L, HttpRanges.totalFromContentRange("bytes 0-0/12345"))
        assertNull(HttpRanges.totalFromContentRange("bytes 0-0/*"))
        assertNull(HttpRanges.totalFromContentRange(null))
    }
}
