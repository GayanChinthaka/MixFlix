package com.pokerlanka.mixflix.core.player

import androidx.media3.common.MimeTypes
import com.pokerlanka.mixflix.core.model.StreamResult
import com.pokerlanka.mixflix.core.network.NetworkModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** What a stream address serves. */
enum class StreamKind { HLS, MP4, OTHER }

object StreamProbe {

    /**
     * The media type to give the player for [url]. Servers hand out HLS playlists under
     * names like master.txt or /playlist/123 as well as .m3u8; without a type the player
     * guesses from the extension, reads those as a plain file and fails. Only an .mp4
     * address is played as a file.
     */
    fun mimeTypeFor(url: String): String? {
        val path = url.lowercase().substringBefore('?')
        return if (".mp4" in path && ".m3u8" !in path) null else MimeTypes.APPLICATION_M3U8
    }

    /** What a probe saw: the kind, and for the log the HTTP status, type and first characters. */
    data class Result(val kind: StreamKind, val status: Int, val contentType: String?, val start: String)

    /**
     * Reads the start of [stream] to see whether it is a video the player can open. A server
     * can hand out an address that is not one, such as a decoy or an error page.
     */
    suspend fun probe(stream: StreamResult): Result = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(stream.streamUrl)
                .apply { stream.headers.forEach { (name, value) -> header(name, value) } }
                .header("Range", "bytes=0-1023")
                .build()
            NetworkModule.okHttpClient.newCall(request).execute().use { response ->
                val type = response.header("Content-Type")
                val source = response.body?.source() ?: return@use Result(StreamKind.OTHER, response.code, type, "")
                source.request(HEAD_BYTES.toLong())
                val head = source.buffer.snapshot(minOf(HEAD_BYTES.toLong(), source.buffer.size).toInt()).toByteArray()
                val kind = if (response.isSuccessful) classify(head, type) else StreamKind.OTHER
                Result(kind, response.code, type, String(head, Charsets.ISO_8859_1).take(40).map { if (it in ' '..'~') it else '.' }.joinToString(""))
            }
        } catch (e: java.io.IOException) {
            Result(StreamKind.OTHER, 0, null, e.toString().take(80))
        }
    }

    /** HLS when the text starts with #EXTM3U, MP4 when the file starts with an ftyp box. */
    fun classify(head: ByteArray, contentType: String?): StreamKind {
        val text = String(head, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        val type = contentType.orEmpty().lowercase()
        return when {
            text.startsWith("#EXTM3U") -> StreamKind.HLS
            head.size >= 8 && String(head, 4, 4, Charsets.ISO_8859_1) == "ftyp" -> StreamKind.MP4
            "mpegurl" in type -> StreamKind.HLS
            type.startsWith("video/mp4") -> StreamKind.MP4
            else -> StreamKind.OTHER
        }
    }

    private const val HEAD_BYTES = 64
}
