package com.pokerlanka.mixflix.core.download

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsPlaylistParser
import com.pokerlanka.mixflix.core.util.AppLog
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** What an HLS address offers, read before the download starts. */
data class HlsInfo(
    val options: List<QualityOption>,
    /** True when the address is a single-quality playlist with no list of qualities. */
    val singleQuality: Boolean
)

/** Progress of one download: files done of all files, and bytes saved so far. */
typealias ProgressListener = (done: Int, total: Int, bytes: Long) -> Unit

/**
 * Saves an HLS stream as plain files: the chosen quality's pieces, its separate audio
 * track when it has one, init pieces and AES-128 keys, then local playlists that point at
 * them. Pieces already saved are skipped, so a stopped download goes on where it stopped.
 */
@OptIn(UnstableApi::class)
class HlsDownloader(
    private val headers: Map<String, String>,
    private val root: File,
    private val onProgress: ProgressListener
) {

    private data class FileTask(val url: String, val target: File, val offset: Long = 0, val length: Long = -1)

    private class Track(val dir: String, val playlist: HlsMediaPlaylist, val baseUrl: String)

    /**
     * Downloads the quality nearest [wantHeight]/[wantBandwidth]. [expectedFiles] is the file
     * count of an earlier, unfinished run (0 if none): when the stream now has a different
     * count it is not the same video file any more, so the saved pieces are thrown away.
     * Returns the number of files and bytes saved.
     */
    suspend fun download(sourceUrl: String, wantHeight: Int, wantBandwidth: Long, expectedFiles: Int): Pair<Int, Long> {
        val (sourceBase, first) = parse(sourceUrl, null)
        var multivariant: HlsMultivariantPlaylist? = null
        var variant = LocalVariant(bandwidth = 0)
        var mediaUrl = sourceUrl
        var audioUrl: String? = null
        if (first is HlsMultivariantPlaylist) {
            multivariant = first
            val options = first.variants.map { it.toOption() }
            val chosen = QualityPicker.pick(options, wantHeight, wantBandwidth)
                ?: throw UnsupportedStreamException("The stream lists no qualities")
            val v = first.variants[options.indexOf(chosen)]
            variant = LocalVariant(chosen.bandwidth, chosen.width, chosen.height, chosen.codecs)
            mediaUrl = v.url.toString()
            audioUrl = v.audioGroupId?.let { group ->
                val renditions = first.audios.filter { it.groupId == group && it.url != null }
                (renditions.firstOrNull { it.format.selectionFlags and C.SELECTION_FLAG_DEFAULT != 0 } ?: renditions.firstOrNull())
                    ?.url?.toString()
            }
        }
        val video = if (first is HlsMediaPlaylist) Track("v", first, sourceBase) else mediaTrack("v", mediaUrl, multivariant)
        val audio = audioUrl?.let { mediaTrack("a", it, multivariant) }

        val tracks = listOfNotNull(video, audio)
        val tasks = mutableListOf<FileTask>()
        val keyTasks = mutableListOf<FileTask>()
        val locals = tracks.associateWith { track -> planTrack(track, tasks, keyTasks) }

        if (expectedFiles > 0 && expectedFiles != tasks.size + keyTasks.size) {
            AppLog.w("Stream changed from $expectedFiles to ${tasks.size + keyTasks.size} files; starting this download again")
            tracks.forEach { File(root, it.dir).deleteRecursively() }
        }
        // Keys are tiny: fetch them every time. A key that differs from the saved one means
        // the pieces saved so far belong to another encode, so they are thrown away.
        for (task in keyTasks) {
            val fresh = DownloadHttp.fetchBytes(task.url, headers)
            if (task.target.exists() && !task.target.readBytes().contentEquals(fresh)) {
                AppLog.w("Encryption key changed; starting this download again")
                tracks.forEach { File(root, it.dir).deleteRecursively() }
            }
            task.target.parentFile?.mkdirs()
            task.target.writeBytes(fresh)
        }

        val total = tasks.size + keyTasks.size
        val done = AtomicInteger(keyTasks.size)
        val bytes = AtomicLong(keyTasks.sumOf { it.target.length() })
        tasks.filter { it.target.exists() }.forEach {
            done.incrementAndGet()
            bytes.addAndGet(it.target.length())
        }
        onProgress(done.get(), total, bytes.get())

        val permits = Semaphore(PARALLEL_FILES)
        coroutineScope {
            tasks.filter { !it.target.exists() }.map { task ->
                async {
                    permits.withPermit {
                        saveWithRetry(task) { n -> onProgress(done.get(), total, bytes.addAndGet(n)) }
                        onProgress(done.incrementAndGet(), total, bytes.get())
                    }
                }
            }.awaitAll()
        }

        locals.forEach { (track, local) ->
            writeAtomically(File(root, if (track.dir == "v") LocalPlaylistWriter.VIDEO else LocalPlaylistWriter.AUDIO), LocalPlaylistWriter.media(local))
        }
        writeAtomically(File(root, LocalPlaylistWriter.MASTER), LocalPlaylistWriter.master(variant, hasAudio = audio != null))
        return total to bytes.get()
    }

    /** The files [track] needs, added to [tasks] and [keyTasks], and its local playlist. */
    private fun planTrack(track: Track, tasks: MutableList<FileTask>, keyTasks: MutableList<FileTask>): LocalTrack {
        val inits = LinkedHashMap<String, String>()
        val keys = LinkedHashMap<String, String>()
        var lastDiscontinuity = track.playlist.segments.firstOrNull()?.relativeDiscontinuitySequence ?: 0
        val segments = track.playlist.segments.mapIndexed { index, seg ->
            val initFile = seg.initializationSegment?.let { init ->
                val url = resolve(track.baseUrl, init.url)
                inits.getOrPut("$url|${init.byteRangeOffset}|${init.byteRangeLength}") {
                    val path = "${track.dir}/init_${inits.size}.${LocalPlaylistWriter.extensionFor(init.url).takeIf { it != "ts" } ?: "mp4"}"
                    tasks += FileTask(url, File(root, path), init.byteRangeOffset, init.byteRangeLength.orUnset())
                    path
                }
            }
            val keyFile = seg.fullSegmentEncryptionKeyUri?.let { keyUri ->
                val url = resolve(track.baseUrl, keyUri)
                keys.getOrPut(url) {
                    val path = "${track.dir}/key_${keys.size}.bin"
                    keyTasks += FileTask(url, File(root, path))
                    path
                }
            }
            val path = "${track.dir}/seg_%05d.%s".format(index, LocalPlaylistWriter.extensionFor(seg.url))
            tasks += FileTask(resolve(track.baseUrl, seg.url), File(root, path), seg.byteRangeOffset, seg.byteRangeLength.orUnset())
            val discontinuity = seg.relativeDiscontinuitySequence != lastDiscontinuity
            lastDiscontinuity = seg.relativeDiscontinuitySequence
            LocalSegment(
                file = path,
                durationUs = seg.durationUs,
                discontinuity = discontinuity,
                initFile = initFile,
                keyFile = keyFile,
                // Media3 fills in the sequence number when the playlist gives no IV; keep only a real one.
                iv = seg.encryptionIV?.takeIf { keyFile != null && it.startsWith("0x", ignoreCase = true) }
            )
        }
        return LocalTrack(track.playlist.mediaSequence, segments)
    }

    private suspend fun saveWithRetry(task: FileTask, onBytes: (Long) -> Unit) {
        var attempt = 0
        while (true) {
            var counted = 0L
            try {
                DownloadHttp.downloadToFile(task.url, headers, task.target, task.offset, task.length) { n ->
                    counted += n
                    onBytes(n)
                }
                return
            } catch (e: SourceExpiredException) {
                throw e
            } catch (e: IOException) {
                onBytes(-counted)
                if (++attempt >= RETRIES) throw e
                delay(1_000L * attempt * attempt)
            }
        }
    }

    private suspend fun mediaTrack(dir: String, url: String, multivariant: HlsMultivariantPlaylist?): Track {
        val (base, playlist) = parse(url, multivariant)
        val media = playlist as? HlsMediaPlaylist ?: throw UnsupportedStreamException("Expected a media playlist at $url")
        return Track(dir, media.checkSavable(), base)
    }

    private suspend fun parse(url: String, multivariant: HlsMultivariantPlaylist?): Pair<String, HlsPlaylist> =
        Companion.parse(url, headers, multivariant)

    private fun writeAtomically(file: File, text: String) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) throw IOException("Could not save ${file.name}")
    }

    companion object {
        private const val PARALLEL_FILES = 4
        private const val RETRIES = 4

        /** Reads what [stream] offers, for the quality picker. */
        suspend fun inspect(url: String, headers: Map<String, String>): HlsInfo {
            val (base, playlist) = parse(url, headers, null)
            return when (playlist) {
                is HlsMultivariantPlaylist -> {
                    // Every quality runs as long as the video, so one media playlist gives the duration.
                    val firstMedia = playlist.variants.firstOrNull()?.url?.toString()
                    val durationUs = firstMedia?.let {
                        runCatching { (parse(it, headers, playlist).second as? HlsMediaPlaylist)?.durationUs }.getOrNull()
                    } ?: 0L
                    val options = playlist.variants.map { v ->
                        v.toOption().let { it.copy(estimatedBytes = QualityPicker.estimateBytes(it.bandwidth, durationUs)) }
                    }
                    HlsInfo(QualityPicker.distinct(options), singleQuality = false)
                }
                is HlsMediaPlaylist -> {
                    playlist.checkSavable()
                    // No bitrate is given: estimate from the size of the first piece.
                    val first = playlist.segments.firstOrNull()
                    val firstSize = first?.let { pieceSize(resolve(base, it.url), headers) } ?: 0L
                    val estimate = if (first != null && first.durationUs > 0) {
                        firstSize * (playlist.durationUs / first.durationUs)
                    } else 0L
                    HlsInfo(listOf(QualityOption(0, 0, 0, estimatedBytes = estimate)), singleQuality = true)
                }
                else -> throw UnsupportedStreamException("Unknown playlist")
            }
        }

        private suspend fun parse(url: String, headers: Map<String, String>, multivariant: HlsMultivariantPlaylist?): Pair<String, HlsPlaylist> {
            val (finalUrl, text) = DownloadHttp.fetchText(url, headers)
            val parser = if (multivariant != null) HlsPlaylistParser(multivariant, null) else HlsPlaylistParser()
            return finalUrl to parser.parse(Uri.parse(finalUrl), text.byteInputStream())
        }

        private suspend fun pieceSize(url: String, headers: Map<String, String>): Long = withContext(Dispatchers.IO) {
            runCatching {
                DownloadHttp.execute(DownloadHttp.client.newCall(DownloadHttp.request(url, headers, "bytes=0-0"))).use { r ->
                    HttpRanges.totalFromContentRange(r.header("Content-Range")) ?: r.body?.contentLength()?.takeIf { it > 1 } ?: 0L
                }
            }.getOrDefault(0L)
        }

        private fun HlsMediaPlaylist.checkSavable(): HlsMediaPlaylist {
            if (!hasEndTag) throw UnsupportedStreamException("This is a live stream")
            if (protectionSchemes != null || segments.any { it.drmInitData != null }) {
                throw UnsupportedStreamException("This video is copy-protected")
            }
            if (segments.isEmpty()) throw UnsupportedStreamException("The playlist has no video")
            return this
        }

        private fun HlsMultivariantPlaylist.Variant.toOption() = QualityOption(
            height = format.height.coerceAtLeast(0),
            width = format.width.coerceAtLeast(0),
            bandwidth = format.bitrate.toLong().coerceAtLeast(0),
            codecs = format.codecs
        )

        private fun resolve(base: String, ref: String): String =
            base.toHttpUrlOrNull()?.resolve(ref)?.toString() ?: ref

        private fun Long.orUnset(): Long = if (this == C.LENGTH_UNSET.toLong()) -1 else this
    }
}
