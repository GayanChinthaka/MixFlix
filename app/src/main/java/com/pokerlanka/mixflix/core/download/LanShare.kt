package com.pokerlanka.mixflix.core.download

import java.io.File
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.security.MessageDigest

/**
 * Rules for serving a download to a TV on the same Wi-Fi (see [DownloadLanServer]). No
 * Android calls, so they are unit tested.
 */
object LanShare {

    /** The part of a byte range request the server sends. */
    sealed interface ByteRange {
        /** No range, or one the server may ignore: send the whole file. */
        data object Whole : ByteRange

        /** Bytes [first] to [last], both included. */
        data class Part(val first: Long, val last: Long) : ByteRange {
            val length: Long get() = last - first + 1
        }

        /** The range starts after the end of the file. */
        data object Unsatisfiable : ByteRange
    }

    /**
     * The file at [parts] inside [root], or null when there is none or the path leaves [root]
     * ("..", a link out of the folder). Hidden files are not served.
     */
    fun resolve(root: File, parts: List<String>): File? {
        if (parts.isEmpty()) return null
        if (parts.any { it.isEmpty() || it.startsWith('.') || '/' in it || '\\' in it || '\u0000' in it }) return null
        return runCatching {
            val base = root.canonicalFile
            val file = parts.fold(base) { dir, part -> File(dir, part) }.canonicalFile
            file.takeIf { it.path.startsWith(base.path + File.separator) && it.isFile }
        }.getOrNull()
    }

    /**
     * Reads one "Range: bytes=…" header for a file of [length] bytes. A header the server
     * does not handle (another unit, several ranges, bad numbers) is ignored, as HTTP allows.
     */
    fun parseRange(header: String?, length: Long): ByteRange {
        val value = header?.trim().orEmpty()
        if (!value.startsWith("bytes=", ignoreCase = true)) return ByteRange.Whole
        val spec = value.substring(6).trim()
        if (',' in spec) return ByteRange.Whole
        val dash = spec.indexOf('-')
        if (dash < 0) return ByteRange.Whole
        val startText = spec.substring(0, dash).trim()
        val endText = spec.substring(dash + 1).trim()
        if (startText.isEmpty()) {
            // "bytes=-500": the last 500 bytes.
            val suffix = endText.toLongOrNull()?.takeIf { it >= 0 } ?: return ByteRange.Whole
            if (suffix == 0L || length == 0L) return ByteRange.Unsatisfiable
            return ByteRange.Part((length - suffix).coerceAtLeast(0), length - 1)
        }
        val first = startText.toLongOrNull()?.takeIf { it >= 0 } ?: return ByteRange.Whole
        val last = if (endText.isEmpty()) {
            length - 1
        } else {
            endText.toLongOrNull()?.takeIf { it >= first } ?: return ByteRange.Whole
        }
        if (first >= length) return ByteRange.Unsatisfiable
        return ByteRange.Part(first, last.coerceAtMost(length - 1))
    }

    /** The Content-Type for a saved file, from its name. */
    fun contentTypeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "m3u8" -> "application/vnd.apple.mpegurl"
        "ts" -> "video/mp2t"
        "mp4", "m4s", "m4v", "cmfv" -> "video/mp4"
        "m4a", "cmfa" -> "audio/mp4"
        "aac" -> "audio/aac"
        "mp3" -> "audio/mpeg"
        "ac3" -> "audio/ac3"
        "ec3" -> "audio/eac3"
        "vtt" -> "text/vtt; charset=utf-8"
        "srt" -> "application/x-subrip; charset=utf-8"
        "jpg", "jpeg" -> "image/jpeg"
        else -> "application/octet-stream"
    }

    /** True when [given] is [expected]. Takes the same time wherever they differ. */
    fun tokenMatches(given: String?, expected: String): Boolean =
        given != null && expected.isNotEmpty() &&
            MessageDigest.isEqual(given.toByteArray(Charsets.UTF_8), expected.toByteArray(Charsets.UTF_8))

    /**
     * This device's IPv4 address on the network that reaches [peerHost] (the TV), or null.
     * Connecting a UDP socket picks the route without sending anything. Makes a network
     * call when [peerHost] is a name, so call it off the main thread.
     */
    fun addressTowards(peerHost: String): String? = runCatching {
        DatagramSocket().use { socket ->
            socket.connect(InetAddress.getByName(peerHost), DISCARD_PORT)
            (socket.localAddress as? Inet4Address)?.takeUnless { it.isAnyLocalAddress }?.hostAddress
        }
    }.getOrNull()

    private const val DISCARD_PORT = 9
}
