package com.pokerlanka.mixflix.core.download

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Saves one MP4 file. A stopped download goes on from the bytes already saved, when the
 * server supports byte ranges; otherwise it starts again.
 */
object Mp4Downloader {

    const val FILE = "video.mp4"

    /** Returns the file's size once it is whole. */
    suspend fun download(url: String, headers: Map<String, String>, root: File, onProgress: ProgressListener): Long =
        withContext(Dispatchers.IO) { downloadBlocking(url, headers, root, onProgress) }

    private suspend fun downloadBlocking(url: String, headers: Map<String, String>, root: File, onProgress: ProgressListener): Long {
        val target = File(root, FILE)
        if (target.exists()) return target.length()
        val part = File(root, "$FILE.part")
        root.mkdirs()
        var have = if (part.exists()) part.length() else 0L
        val range = if (have > 0) "bytes=$have-" else null
        DownloadHttp.execute(DownloadHttp.client.newCall(DownloadHttp.request(url, headers, range))).use { response ->
            if (response.code == 416 && have > 0) {
                // Asked for bytes past the end: the file was already whole.
                response.close()
                if (!part.renameTo(target)) throw IOException("Could not save $FILE")
                return target.length()
            }
            DownloadHttp.checkStatus(response)
            val append = response.code == 206
            if (!append) have = 0
            val body = response.body ?: throw IncompleteFileException("No body from ${response.request.url.host}")
            val total = HttpRanges.totalFromContentRange(response.header("Content-Range"))
                ?: body.contentLength().takeIf { it > 0 }?.let { it + have }
                ?: -1L
            var written = have
            onProgress(0, 0, written)
            FileOutputStream(part, append).use { out ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var lastReport = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        written += n
                        if (written - lastReport >= REPORT_EVERY_BYTES) {
                            lastReport = written
                            onProgress(0, 0, written)
                        }
                    }
                }
            }
            if (written == 0L || (total > 0 && written != total)) {
                throw IncompleteFileException("Got $written of $total bytes from ${response.request.url.host}")
            }
            if (!part.renameTo(target)) throw IOException("Could not save $FILE")
            onProgress(0, 0, written)
            return written
        }
    }

    /** The file's whole size from a one-byte request, or 0 when the server does not say. */
    suspend fun size(url: String, headers: Map<String, String>): Long = withContext(Dispatchers.IO) { sizeBlocking(url, headers) }

    private suspend fun sizeBlocking(url: String, headers: Map<String, String>): Long = runCatching {
        DownloadHttp.execute(DownloadHttp.client.newCall(DownloadHttp.request(url, headers, "bytes=0-0"))).use { r ->
            DownloadHttp.checkStatus(r)
            // Some servers ignore the range and send the whole file: then Content-Length is the size.
            HttpRanges.totalFromContentRange(r.header("Content-Range"))
                ?: r.body?.contentLength()?.takeIf { r.code == 200 && it > 0 }
                ?: 0L
        }
    }.getOrDefault(0L)

    private const val REPORT_EVERY_BYTES = 512 * 1024L
}
