package com.pokerlanka.mixflix.core.player

import android.os.SystemClock
import com.pokerlanka.mixflix.core.model.StreamResult
import com.pokerlanka.mixflix.core.network.NetworkModule
import com.pokerlanka.mixflix.core.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.IOException

/**
 * Measures how fast a server's video downloads, for the server test in Settings. It downloads
 * the start of the video as the player would: for HLS the first pieces of the best version up
 * to 1080p, for an MP4 file its first megabytes.
 */
object StreamSpeed {

    /** Stop after this much video, or after [MAX_MS], whichever comes first. */
    private const val TARGET_BYTES = 3L * 1024 * 1024
    private const val MAX_MS = 8_000L
    private const val MAX_SEGMENTS = 4

    /** Less than this says nothing about speed: the time is mostly waiting for the server. */
    private const val MIN_BYTES = 200L * 1024

    // One measurement at a time, so servers tested side by side do not share the connection.
    private val oneAtATime = Mutex()

    /** Kilobits a second, or null when the video could not be read or too little of it came. */
    suspend fun measureKbps(stream: StreamResult, kind: StreamKind): Long? = oneAtATime.withLock {
        withContext(Dispatchers.IO) {
            try {
                when (kind) {
                    StreamKind.MP4 -> timeDownloads(stream, listOf(stream.streamUrl))
                    StreamKind.HLS -> segmentsOf(stream)?.let { timeDownloads(stream, it) }
                    StreamKind.OTHER -> null
                }
            } catch (e: IOException) {
                AppLog.w("Could not measure the video's speed: ${e.message}")
                null
            }
        }
    }

    /** The first segment addresses of the version to measure, or null when the playlists cannot be read. */
    private fun segmentsOf(stream: StreamResult): List<String>? {
        var url = stream.streamUrl
        var text = fetchText(stream, url) ?: return null
        // A master playlist lists versions; follow the one to measure to its own playlist.
        bestVariant(text, url)?.let { variant ->
            url = variant
            text = fetchText(stream, url) ?: return null
        }
        return segments(text, url, MAX_SEGMENTS).takeIf { it.isNotEmpty() }
    }

    private fun fetchText(stream: StreamResult, url: String): String? {
        val request = Request.Builder().url(url).apply { stream.headers.forEach { (k, v) -> header(k, v) } }.build()
        return NetworkModule.okHttpClient.newCall(request).execute().use { r ->
            if (r.isSuccessful) r.body?.string() else null
        }
    }

    /** Downloads [urls] in turn until [TARGET_BYTES] or [MAX_MS], and returns the speed. */
    private fun timeDownloads(stream: StreamResult, urls: List<String>): Long? {
        val started = SystemClock.elapsedRealtime()
        var bytes = 0L
        val buffer = ByteArray(64 * 1024)
        for (url in urls) {
            val request = Request.Builder().url(url)
                .apply { stream.headers.forEach { (k, v) -> header(k, v) } }
                .header("Range", "bytes=0-${TARGET_BYTES - 1}")
                .build()
            NetworkModule.okHttpClient.newCall(request).execute().use { r ->
                if (!r.isSuccessful) return null
                val input = r.body?.byteStream() ?: return null
                while (bytes < TARGET_BYTES && SystemClock.elapsedRealtime() - started < MAX_MS) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    bytes += n
                }
            }
            if (bytes >= TARGET_BYTES || SystemClock.elapsedRealtime() - started >= MAX_MS) break
        }
        val ms = (SystemClock.elapsedRealtime() - started).coerceAtLeast(1L)
        return if (bytes < MIN_BYTES) null else bytes * 8 / ms
    }

    /**
     * From an HLS master playlist, the address of the version with the most bits a second that
     * is no taller than 1080 lines (or the tallest if all are). Null when [text] is not a
     * master playlist.
     */
    internal fun bestVariant(text: String, baseUrl: String): String? {
        data class Variant(val bandwidth: Long, val height: Int?, val uri: String)
        val variants = mutableListOf<Variant>()
        val lines = text.lines().map { it.trim() }
        lines.forEachIndexed { i, line ->
            if (!line.startsWith("#EXT-X-STREAM-INF")) return@forEachIndexed
            val uri = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: return@forEachIndexed
            val bandwidth = Regex("""(?<![A-Z-])BANDWIDTH=(\d+)""").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            val height = Regex("""RESOLUTION=\d+x(\d+)""").find(line)?.groupValues?.get(1)?.toIntOrNull()
            variants += Variant(bandwidth, height, uri)
        }
        if (variants.isEmpty()) return null
        val upTo1080 = variants.filter { (it.height ?: 0) <= 1080 }.ifEmpty { variants }
        return resolve(baseUrl, upTo1080.maxBy { it.bandwidth }.uri)
    }

    /** The first [count] segment addresses of an HLS media playlist. */
    internal fun segments(text: String, baseUrl: String, count: Int): List<String> =
        text.lines().map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .take(count)
            .mapNotNull { resolve(baseUrl, it) }

    private fun resolve(baseUrl: String, ref: String): String? =
        baseUrl.toHttpUrlOrNull()?.resolve(ref)?.toString()
}
