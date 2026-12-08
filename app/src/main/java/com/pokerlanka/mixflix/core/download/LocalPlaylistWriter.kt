package com.pokerlanka.mixflix.core.download

import java.util.Locale
import kotlin.math.ceil

/** One piece of a downloaded HLS track, with paths relative to the download's folder. */
data class LocalSegment(
    val file: String,
    val durationUs: Long,
    /** True when the original playlist had #EXT-X-DISCONTINUITY before this piece. */
    val discontinuity: Boolean = false,
    /** The fMP4 init piece (#EXT-X-MAP) this piece needs, or null. */
    val initFile: String? = null,
    /** The AES-128 key file, or null when the piece is not encrypted. */
    val keyFile: String? = null,
    /**
     * The IV as the original playlist wrote it ("0x…"), or null when it gave none. Without
     * one, the IV is the piece's media sequence number, which the local playlist keeps.
     */
    val iv: String? = null
)

/** A downloaded track: its pieces, and the media sequence number of the first one. */
data class LocalTrack(val mediaSequence: Long, val segments: List<LocalSegment>)

/** The quality that was downloaded, as the original multivariant playlist described it. */
data class LocalVariant(
    val bandwidth: Long,
    val width: Int = 0,
    val height: Int = 0,
    val codecs: String? = null
)

/**
 * Writes the playlists a download plays from. They point at the saved files by relative
 * paths, so the same folder plays from file:// on the phone and, later, over the LAN.
 */
object LocalPlaylistWriter {

    const val MASTER = "index.m3u8"
    const val VIDEO = "video.m3u8"
    const val AUDIO = "audio.m3u8"

    fun media(track: LocalTrack): String {
        val maxSeconds = track.segments.maxOfOrNull { it.durationUs } ?: 0L
        val out = StringBuilder()
            .appendLine("#EXTM3U")
            .appendLine("#EXT-X-VERSION:7")
            .appendLine("#EXT-X-TARGETDURATION:${ceil(maxSeconds / 1_000_000.0).toLong().coerceAtLeast(1)}")
            .appendLine("#EXT-X-MEDIA-SEQUENCE:${track.mediaSequence}")
            .appendLine("#EXT-X-PLAYLIST-TYPE:VOD")
        var key: Pair<String?, String?> = null to null
        var init: String? = null
        track.segments.forEachIndexed { index, seg ->
            if (seg.discontinuity && index > 0) out.appendLine("#EXT-X-DISCONTINUITY")
            val segKey = seg.keyFile to seg.iv.takeIf { seg.keyFile != null }
            if (segKey != key) {
                if (seg.keyFile == null) {
                    out.appendLine("#EXT-X-KEY:METHOD=NONE")
                } else {
                    out.append("#EXT-X-KEY:METHOD=AES-128,URI=\"").append(seg.keyFile).append('"')
                    seg.iv?.let { out.append(",IV=").append(it) }
                    out.appendLine()
                }
                key = segKey
            }
            if (seg.initFile != null && seg.initFile != init) {
                out.appendLine("#EXT-X-MAP:URI=\"${seg.initFile}\"")
                init = seg.initFile
            }
            out.appendLine("#EXTINF:${String.format(Locale.US, "%.3f", seg.durationUs / 1_000_000.0)},")
            out.appendLine(seg.file)
        }
        out.appendLine("#EXT-X-ENDLIST")
        return out.toString()
    }

    /** One quality, and its separate audio track when it has one. */
    fun master(variant: LocalVariant, hasAudio: Boolean): String {
        val out = StringBuilder().appendLine("#EXTM3U").appendLine("#EXT-X-VERSION:7")
        if (hasAudio) {
            out.appendLine("#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"aud\",NAME=\"Audio\",DEFAULT=YES,AUTOSELECT=YES,URI=\"$AUDIO\"")
        }
        out.append("#EXT-X-STREAM-INF:BANDWIDTH=").append(variant.bandwidth.coerceAtLeast(1))
        if (variant.width > 0 && variant.height > 0) out.append(",RESOLUTION=${variant.width}x${variant.height}")
        variant.codecs?.takeIf { it.isNotBlank() }?.let { out.append(",CODECS=\"").append(it).append('"') }
        if (hasAudio) out.append(",AUDIO=\"aud\"")
        out.appendLine().appendLine(VIDEO)
        return out.toString()
    }

    /**
     * The file name to save a piece under, keeping a media extension the player can use as a
     * hint. Pieces some servers disguise as images (.jpg, .png) are saved as .ts.
     */
    fun extensionFor(url: String): String {
        val path = url.substringBefore('?').substringBefore('#')
        val ext = path.substringAfterLast('/').substringAfterLast('.', "").lowercase()
        return if (ext in MEDIA_EXTENSIONS) ext else "ts"
    }

    private val MEDIA_EXTENSIONS = setOf("ts", "m4s", "mp4", "m4a", "m4v", "aac", "mp3", "ac3", "ec3", "cmfv", "cmfa")
}

/** One quality a stream offers. */
data class QualityOption(
    val height: Int,
    val width: Int,
    val bandwidth: Long,
    val codecs: String? = null,
    /** Bytes for the whole video at this quality; 0 when unknown. */
    val estimatedBytes: Long = 0
)

object QualityPicker {

    /**
     * The option to download: the one chosen before (same height and bandwidth), else the
     * one nearest [wantHeight] without going over it, else the lowest. Null for no options.
     */
    fun pick(options: List<QualityOption>, wantHeight: Int, wantBandwidth: Long = 0): QualityOption? {
        if (options.isEmpty()) return null
        options.firstOrNull { it.height == wantHeight && it.bandwidth == wantBandwidth }?.let { return it }
        if (wantHeight <= 0) return options.maxByOrNull { it.bandwidth }
        val atOrBelow = options.filter { it.height in 1..wantHeight }
        return atOrBelow.maxWithOrNull(compareBy({ it.height }, { it.bandwidth }))
            ?: options.minWithOrNull(compareBy({ it.height }, { it.bandwidth }))
    }

    /** One option per height, the highest bandwidth of each, best first. */
    fun distinct(options: List<QualityOption>): List<QualityOption> =
        options.groupBy { it.height }
            .map { (_, sameHeight) -> sameHeight.maxBy { it.bandwidth } }
            .sortedWith(compareByDescending<QualityOption> { it.height }.thenByDescending { it.bandwidth })

    /** Size of [durationUs] of video at [bandwidth] bits per second. */
    fun estimateBytes(bandwidth: Long, durationUs: Long): Long =
        if (bandwidth <= 0 || durationUs <= 0) 0 else bandwidth / 8 * (durationUs / 1_000_000)
}

object SubtitleFiles {

    fun isGzip(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()

    /**
     * "vtt" or "srt" from what the file holds, or null when it is neither (an error page,
     * for example). The player picks the format from the file name, so the name must match.
     */
    fun extensionFor(text: String): String? {
        val start = text.trimStart('﻿', ' ', '\n', '\r', '\t')
        return when {
            start.startsWith("WEBVTT") -> "vtt"
            "-->" in text -> "srt"
            else -> null
        }
    }
}

object HttpRanges {
    /** The whole size from a Content-Range header ("bytes 0-0/12345"), or null when it is not given. */
    fun totalFromContentRange(header: String?): Long? =
        header?.substringAfterLast('/', "")?.trim()?.toLongOrNull()?.takeIf { it > 0 }
}
