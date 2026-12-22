package com.pokerlanka.mixflix.core.player

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import com.pokerlanka.mixflix.core.network.NetworkModule
import com.pokerlanka.mixflix.core.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request
import java.io.File
import java.util.zip.GZIPInputStream
import kotlin.math.roundToLong

/**
 * Stretches subtitle times for a subtitle made for a different frame rate. A film released at
 * 25 frames a second runs about 4% faster than the same film at 23.976, so its subtitles drift
 * further out of step as the film goes on.
 */
enum class SubtitleSpeed(val factor: Double) {
    NORMAL(1.0),
    /** The subtitles come earlier and earlier: spread them out. */
    SLOWER(25.0 / 23.976),
    /** The subtitles come later and later: pull them together. */
    FASTER(23.976 / 25.0)
}

data class SubtitleAdjustment(
    /** Positive shows each line later, negative earlier. */
    val offsetMs: Long = 0L,
    val speed: SubtitleSpeed = SubtitleSpeed.NORMAL,
    val translateToSinhala: Boolean = false
) {
    val isNone: Boolean get() = offsetMs == 0L && speed == SubtitleSpeed.NORMAL && !translateToSinhala
    val changesTiming: Boolean get() = offsetMs != 0L || speed != SubtitleSpeed.NORMAL
}

internal data class SubtitleCue(val startMs: Long, val endMs: Long, val text: String)

private val TIMING = Regex(
    """((?:\d+:)?\d{1,2}:\d{2}[,.]\d{1,3})\s*-->\s*((?:\d+:)?\d{1,2}:\d{2}[,.]\d{1,3})"""
)

private fun parseTime(text: String): Long {
    val (clock, fraction) = text.split(',', '.')
    val parts = clock.split(':').map { it.toLong() }
    val seconds = parts.fold(0L) { acc, p -> acc * 60 + p }
    // "5" after the separator is 500 ms, not 5 ms.
    val ms = fraction.padEnd(3, '0').take(3).toLong()
    return seconds * 1000 + ms
}

/** Reads SubRip (.srt) and WebVTT text. Formatting tags in the text are kept. */
internal fun parseSubtitles(text: String): List<SubtitleCue> {
    val cues = mutableListOf<SubtitleCue>()
    val blocks = text.replace("﻿", "").replace("\r\n", "\n").replace('\r', '\n')
        .split(Regex("\n\\s*\n"))
    for (block in blocks) {
        val lines = block.trim('\n').lines()
        val timingIdx = lines.indexOfFirst { TIMING.containsMatchIn(it) }
        if (timingIdx < 0) continue
        val match = TIMING.find(lines[timingIdx]) ?: continue
        val body = lines.drop(timingIdx + 1).joinToString("\n").trim()
        if (body.isEmpty()) continue
        cues += SubtitleCue(parseTime(match.groupValues[1]), parseTime(match.groupValues[2]), body)
    }
    return cues
}

/**
 * The text of the lines on screen at [positionMs] in [this], sorted by start time. Lines that
 * overlap are joined, one under the other. Null when no line is on screen.
 */
internal fun List<SubtitleCue>.textAt(positionMs: Long): String? {
    var text: String? = null
    for (cue in this) {
        if (cue.startMs > positionMs) break
        if (positionMs < cue.endMs) text = if (text == null) cue.text else "$text\n${cue.text}"
    }
    return text
}

/**
 * The time in the subtitle file that is on screen at [positionMs] of the video, with the
 * viewer's timing: lines [offsetMs] later, and stretched by [speed]. The player applies the
 * timing as it shows the lines, so a change shows at once.
 */
internal fun subtitleTimeAt(positionMs: Long, offsetMs: Long, speed: SubtitleSpeed): Long =
    ((positionMs - offsetMs) / speed.factor).roundToLong()

/** Where in the video [cue] shows, with the viewer's timing. */
internal fun shownAt(cue: SubtitleCue, offsetMs: Long, speed: SubtitleSpeed): Long =
    (cue.startMs * speed.factor).roundToLong() + offsetMs

/** The offset that shows [cue] from [positionMs] of the video: the viewer hears it now. */
internal fun offsetToShowNow(cue: SubtitleCue, positionMs: Long, speed: SubtitleSpeed): Long =
    positionMs - (cue.startMs * speed.factor).roundToLong()

/**
 * The lines a viewer may be hearing at [timeMs] of the subtitle file: up to [before] that
 * started by then (the one on screen among them) and up to [after] still to come, with their
 * place in [this], which is sorted by start time.
 */
internal fun List<SubtitleCue>.linesAround(timeMs: Long, before: Int = 2, after: Int = 3): List<IndexedValue<SubtitleCue>> {
    var next = binarySearch { if (it.startMs <= timeMs) -1 else 1 }
    if (next < 0) next = -next - 1
    return (maxOf(0, next - before) until minOf(size, next + after)).map { IndexedValue(it, this[it]) }
}

/** Moves and stretches every line. Lines that would end before the film starts are dropped. */
internal fun List<SubtitleCue>.retimed(offsetMs: Long, speed: SubtitleSpeed): List<SubtitleCue> =
    mapNotNull { cue ->
        val start = (cue.startMs * speed.factor).roundToLong() + offsetMs
        val end = (cue.endMs * speed.factor).roundToLong() + offsetMs
        if (end <= 0L) null else cue.copy(startMs = start.coerceAtLeast(0L), endMs = end)
    }

private fun formatTime(ms: Long): String =
    "%02d:%02d:%02d,%03d".format(ms / 3_600_000, ms / 60_000 % 60, ms / 1000 % 60, ms % 1000)

internal fun List<SubtitleCue>.toSrt(): String = buildString {
    this@toSrt.forEachIndexed { i, cue ->
        append(i + 1).append('\n')
        append(formatTime(cue.startMs)).append(" --> ").append(formatTime(cue.endMs)).append('\n')
        append(cue.text).append("\n\n")
    }
}

private const val ADJUSTED_FILE_PREFIX = "sub_adj_"
private const val TRANSLATE_URL = "https://translate.googleapis.com/translate_a/t?client=gtx&sl=auto&tl=si"
private const val TRANSLATE_BATCH_CHARS = 4000
private const val TRANSLATE_PARALLEL = 3

class SubtitleAdjuster(private val context: Context) {
    private val gson = Gson()

    // Translating a film takes several seconds, so keep the result while the player is open:
    // a later timing change then reuses it. Keyed by the original subtitle's address.
    private val translations = mutableMapOf<String, List<String>>()

    /**
     * Writes a copy of the subtitle at [sourceUrl] with [adjustment] applied, and returns its
     * file:// address. Null when the subtitle cannot be read or translated.
     */
    suspend fun adjust(
        sourceUrl: String,
        adjustment: SubtitleAdjustment,
        headers: Map<String, String> = emptyMap()
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val text = readText(sourceUrl, headers) ?: return@runCatching null
            var cues = parseSubtitles(text)
            if (cues.isEmpty()) {
                AppLog.w("No subtitle lines found in $sourceUrl")
                return@runCatching null
            }
            if (adjustment.translateToSinhala) {
                val translated = translations[sourceUrl] ?: translate(cues.map { it.text })
                    ?.also { translations[sourceUrl] = it }
                    ?: return@runCatching null
                cues = cues.mapIndexed { i, cue -> cue.copy(text = translated[i]) }
            }
            cues = cues.retimed(adjustment.offsetMs, adjustment.speed)
            val name = "$ADJUSTED_FILE_PREFIX${sourceUrl.hashCode()}_${adjustment.hashCode()}.srt"
            val out = File(context.cacheDir, name)
            out.writeText(cues.toSrt(), Charsets.UTF_8)
            AppLog.i("Adjusted subtitle: ${cues.size} lines, $adjustment")
            Uri.fromFile(out).toString()
        }.onFailure { AppLog.w("Could not adjust the subtitle $sourceUrl", it) }.getOrNull()
    }

    /**
     * Reads the subtitle at [url] (http, file or content address) and returns its lines in time
     * order. [headers] go with an http request, as the video's server may want them. Null when
     * it cannot be read or has no lines.
     */
    internal suspend fun loadCues(url: String, headers: Map<String, String> = emptyMap()): List<SubtitleCue>? =
        withContext(Dispatchers.IO) {
            runCatching {
                val text = readText(url, headers) ?: return@runCatching null
                parseSubtitles(text).sortedBy { it.startMs }.takeIf { it.isNotEmpty() }
                    .also { if (it == null) AppLog.w("No subtitle lines found in $url") }
            }.onFailure { AppLog.w("Could not read the subtitle $url", it) }.getOrNull()
        }

    private fun readText(url: String, headers: Map<String, String> = emptyMap()): String? {
        val uri = Uri.parse(url)
        val bytes = when (uri.scheme?.lowercase()) {
            "http", "https" -> {
                val req = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()
                NetworkModule.okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return null
                    resp.body?.bytes()
                }
            }
            "file" -> uri.path?.let { File(it).readBytes() }
            else -> context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } ?: return null
        val raw = if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
            GZIPInputStream(bytes.inputStream()).use { it.readBytes() }
        } else bytes
        // Most subtitles are UTF-8; some older ones are UTF-16, marked at the start.
        val charset = when {
            raw.size >= 2 && raw[0] == 0xFF.toByte() && raw[1] == 0xFE.toByte() -> Charsets.UTF_16LE
            raw.size >= 2 && raw[0] == 0xFE.toByte() && raw[1] == 0xFF.toByte() -> Charsets.UTF_16BE
            else -> Charsets.UTF_8
        }
        return raw.toString(charset)
    }

    /** Translates each line to Sinhala, keeping the order. Null if any part fails. */
    private suspend fun translate(lines: List<String>): List<String>? = coroutineScope {
        // Tags such as <i> are not words to translate.
        val plain = lines.map { it.replace(Regex("<[^>]+>|\\{\\\\[^}]*\\}"), "") }
        val batches = mutableListOf<List<String>>()
        var current = mutableListOf<String>()
        var size = 0
        for (line in plain) {
            if (size + line.length > TRANSLATE_BATCH_CHARS && current.isNotEmpty()) {
                batches += current
                current = mutableListOf()
                size = 0
            }
            current += line
            size += line.length
        }
        if (current.isNotEmpty()) batches += current

        val slots = Semaphore(TRANSLATE_PARALLEL)
        val results = batches.map { batch ->
            async { slots.withPermit { translateBatch(batch) } }
        }.awaitAll()
        if (results.any { it == null }) null else results.flatMap { it!! }
    }

    private fun translateBatch(lines: List<String>): List<String>? {
        val form = FormBody.Builder().apply { lines.forEach { add("q", it) } }.build()
        val req = Request.Builder().url(TRANSLATE_URL).post(form).build()
        val body = NetworkModule.okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                AppLog.w("Translation failed: HTTP ${resp.code}")
                return null
            }
            resp.body?.string()
        } ?: return null
        // With sl=auto each item is ["translated text", "detected language"].
        val items = gson.fromJson(body, Array<Any>::class.java) ?: return null
        val texts = items.map { item ->
            when (item) {
                is String -> item
                is List<*> -> item.firstOrNull() as? String ?: ""
                else -> ""
            }
        }
        return if (texts.size == lines.size) texts else null
    }

    companion object {
        /** Removes adjusted copies left from earlier viewing. */
        fun deleteOldFiles(context: Context) {
            context.cacheDir.listFiles { f -> f.name.startsWith(ADJUSTED_FILE_PREFIX) }?.forEach { it.delete() }
        }
    }
}
