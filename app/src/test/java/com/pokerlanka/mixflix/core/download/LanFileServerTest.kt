package com.pokerlanka.mixflix.core.download

import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Runs the server on this computer and asks it for files over HTTP, as a TV does. */
class LanFileServerTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val client = OkHttpClient()
    private lateinit var downloads: File
    private lateinit var server: LanFileServer
    private lateinit var base: String
    private val video = ByteArray(300_000) { (it % 251).toByte() }

    @Before
    fun setUp() {
        downloads = temp.newFolder("downloads")
        File(downloads, "movie_1").apply {
            mkdirs()
            File(this, "video.mp4").writeBytes(video)
            File(this, "subs").mkdirs()
            File(this, "subs/en_1.srt").writeText("1\n00:00:01,000 --> 00:00:02,000\nHi\n")
        }
        File(downloads, "movie_2").apply {
            mkdirs()
            File(this, "video.mp4").writeText("not finished")
        }
        File(temp.root, "secret.txt").writeText("private")
        // movie_2 is not finished, so it is not served.
        server = LanFileServer(findRoot = { key -> File(downloads, key).takeIf { key == "movie_1" } })
        base = server.start("127.0.0.1", 18766..18785)
    }

    @After
    fun tearDown() = server.stop()

    private fun get(url: String, range: String? = null, head: Boolean = false) =
        client.newCall(
            Request.Builder().url(url)
                .apply { if (range != null) header("Range", range) }
                .apply { if (head) head() }
                .build()
        ).execute()

    @Test
    fun `sends a whole file`() {
        get("$base/movie_1/video.mp4").use { response ->
            assertEquals(200, response.code)
            assertEquals("bytes", response.header("Accept-Ranges"))
            assertEquals("video/mp4", response.header("Content-Type"))
            assertEquals(video.size.toString(), response.header("Content-Length"))
            assertArrayEquals(video, response.body!!.bytes())
        }
        get("$base/movie_1/subs/en_1.srt").use { response ->
            assertEquals(200, response.code)
            assertTrue(response.body!!.string().contains("-->"))
        }
    }

    @Test
    fun `sends part of a file, for seeking`() {
        get("$base/movie_1/video.mp4", range = "bytes=1000-1999").use { response ->
            assertEquals(206, response.code)
            assertEquals("bytes 1000-1999/${video.size}", response.header("Content-Range"))
            assertArrayEquals(video.copyOfRange(1000, 2000), response.body!!.bytes())
        }
        get("$base/movie_1/video.mp4", range = "bytes=250000-").use { response ->
            assertEquals(206, response.code)
            assertArrayEquals(video.copyOfRange(250_000, video.size), response.body!!.bytes())
        }
        get("$base/movie_1/video.mp4", range = "bytes=${video.size}-").use { response ->
            assertEquals(416, response.code)
            assertEquals("bytes */${video.size}", response.header("Content-Range"))
        }
    }

    @Test
    fun `answers HEAD with the size only`() {
        get("$base/movie_1/video.mp4", head = true).use { response ->
            assertEquals(200, response.code)
            assertEquals(video.size.toString(), response.header("Content-Length"))
        }
    }

    @Test
    fun `refuses requests without the secret or outside a finished download`() {
        val wrongSecret = base.substringBeforeLast('/') + "/0123456789abcdef0123456789abcdef"
        get("$wrongSecret/movie_1/video.mp4").use { assertEquals(404, it.code) }
        get("${base.substringBeforeLast('/')}/movie_1/video.mp4").use { assertEquals(404, it.code) }
        get("$base/movie_2/video.mp4").use { assertEquals(404, it.code) }
        get("$base/movie_1/missing.ts").use { assertEquals(404, it.code) }
        get("$base/movie_1/subs").use { assertEquals(404, it.code) }
        get("$base/movie_1/%2E%2E/%2E%2E/secret.txt").use { assertEquals(404, it.code) }
        get("$base/movie_1/..%2F..%2Fsecret.txt").use { assertEquals(404, it.code) }
    }

    @Test
    fun `makes a new secret on each start`() {
        server.stop()
        assertFalse(server.isRunning)
        val again = server.start("127.0.0.1", 18766..18785)
        assertNotEquals(base.substringAfterLast('/'), again.substringAfterLast('/'))
        get("$base/movie_1/video.mp4").use { assertEquals(404, it.code) }
        get("$again/movie_1/video.mp4").use { assertEquals(200, it.code) }
    }
}
