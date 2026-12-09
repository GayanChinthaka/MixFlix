package com.pokerlanka.mixflix.core.download

import com.pokerlanka.mixflix.core.download.LanShare.ByteRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class LanShareTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun download(): File {
        val root = temp.newFolder("downloads", "tv_1_s1e1")
        File(root, "index.m3u8").writeText("#EXTM3U")
        File(root, "v").mkdirs()
        File(root, "v/seg_00000.ts").writeBytes(ByteArray(10))
        File(root, "subs").mkdirs()
        File(root, "subs/si_1.srt").writeText("1\n00:00:01,000 --> 00:00:02,000\nHi")
        File(root, ".nomedia").writeText("")
        return root
    }

    @Test
    fun `serves files inside the download`() {
        val root = download()
        assertEquals(File(root, "index.m3u8").canonicalFile, LanShare.resolve(root, listOf("index.m3u8")))
        assertEquals(File(root, "v/seg_00000.ts").canonicalFile, LanShare.resolve(root, listOf("v", "seg_00000.ts")))
        assertEquals(File(root, "subs/si_1.srt").canonicalFile, LanShare.resolve(root, listOf("subs", "si_1.srt")))
    }

    @Test
    fun `refuses paths out of the download`() {
        val root = download()
        File(root.parentFile, "tv_2_s1e1").mkdirs()
        File(root.parentFile, "tv_2_s1e1/index.m3u8").writeText("#EXTM3U")
        assertNull(LanShare.resolve(root, listOf("..", "tv_2_s1e1", "index.m3u8")))
        assertNull(LanShare.resolve(root, listOf("v", "..", "..", "tv_2_s1e1", "index.m3u8")))
        assertNull(LanShare.resolve(root, listOf("../tv_2_s1e1/index.m3u8")))
        assertNull(LanShare.resolve(root, listOf("..\\tv_2_s1e1\\index.m3u8")))
        assertNull(LanShare.resolve(root, listOf(root.parentFile.absolutePath, "tv_2_s1e1", "index.m3u8")))
        assertNull(LanShare.resolve(root, listOf("index.m3u8\u0000.jpg")))
    }

    @Test
    fun `refuses a link that leads out of the download`() {
        val root = download()
        val secret = temp.newFile("secret.txt").apply { writeText("private") }
        val link = File(root, "link.ts")
        val made = runCatching { Files.createSymbolicLink(link.toPath(), secret.toPath()) }.isSuccess
        if (made) assertNull(LanShare.resolve(root, listOf("link.ts")))
    }

    @Test
    fun `refuses folders, missing and hidden files, and empty paths`() {
        val root = download()
        assertNull(LanShare.resolve(root, emptyList()))
        assertNull(LanShare.resolve(root, listOf("v")))
        assertNull(LanShare.resolve(root, listOf("v", "")))
        assertNull(LanShare.resolve(root, listOf("missing.ts")))
        assertNull(LanShare.resolve(root, listOf(".nomedia")))
        assertNull(LanShare.resolve(root, listOf(".")))
    }

    @Test
    fun `reads byte ranges`() {
        assertEquals(ByteRange.Whole, LanShare.parseRange(null, 1000))
        assertEquals(ByteRange.Whole, LanShare.parseRange("", 1000))
        assertEquals(ByteRange.Part(0, 999), LanShare.parseRange("bytes=0-", 1000))
        assertEquals(ByteRange.Part(100, 199), LanShare.parseRange("bytes=100-199", 1000))
        assertEquals(ByteRange.Part(500, 999), LanShare.parseRange("bytes=500-5000", 1000))
        assertEquals(ByteRange.Part(900, 999), LanShare.parseRange("bytes=-100", 1000))
        assertEquals(ByteRange.Part(0, 999), LanShare.parseRange("bytes=-5000", 1000))
        assertEquals(ByteRange.Part(999, 999), LanShare.parseRange("BYTES= 999 - ", 1000))
        assertEquals(100L, ByteRange.Part(100, 199).length)
    }

    @Test
    fun `refuses ranges past the end`() {
        assertEquals(ByteRange.Unsatisfiable, LanShare.parseRange("bytes=1000-", 1000))
        assertEquals(ByteRange.Unsatisfiable, LanShare.parseRange("bytes=2000-3000", 1000))
        assertEquals(ByteRange.Unsatisfiable, LanShare.parseRange("bytes=-0", 1000))
        assertEquals(ByteRange.Unsatisfiable, LanShare.parseRange("bytes=0-", 0))
    }

    @Test
    fun `ignores ranges it does not handle`() {
        assertEquals(ByteRange.Whole, LanShare.parseRange("items=0-10", 1000))
        assertEquals(ByteRange.Whole, LanShare.parseRange("bytes=0-10,20-30", 1000))
        assertEquals(ByteRange.Whole, LanShare.parseRange("bytes=20-10", 1000))
        assertEquals(ByteRange.Whole, LanShare.parseRange("bytes=abc-", 1000))
        assertEquals(ByteRange.Whole, LanShare.parseRange("bytes=-", 1000))
        assertEquals(ByteRange.Whole, LanShare.parseRange("bytes=10", 1000))
    }

    @Test
    fun `names content types by extension`() {
        assertEquals("application/vnd.apple.mpegurl", LanShare.contentTypeFor("index.m3u8"))
        assertEquals("video/mp2t", LanShare.contentTypeFor("seg_00001.ts"))
        assertEquals("video/mp4", LanShare.contentTypeFor("video.mp4"))
        assertEquals("video/mp4", LanShare.contentTypeFor("init_0.M4S"))
        assertTrue(LanShare.contentTypeFor("si_1.srt").startsWith("application/x-subrip"))
        assertTrue(LanShare.contentTypeFor("en_2.vtt").startsWith("text/vtt"))
        assertEquals("application/octet-stream", LanShare.contentTypeFor("key_0.bin"))
    }

    @Test
    fun `checks the secret`() {
        assertTrue(LanShare.tokenMatches("abc123", "abc123"))
        assertFalse(LanShare.tokenMatches("abc124", "abc123"))
        assertFalse(LanShare.tokenMatches(null, "abc123"))
        assertFalse(LanShare.tokenMatches("", ""))
    }

    @Test
    fun `finds the address that reaches another device`() {
        assertEquals("127.0.0.1", LanShare.addressTowards("127.0.0.1"))
    }
}
