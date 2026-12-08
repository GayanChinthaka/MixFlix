package com.pokerlanka.mixflix.core.download

import com.pokerlanka.mixflix.core.network.NetworkModule
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** The video's address no longer works (it expired, or the server refuses it now). */
class SourceExpiredException(message: String) : IOException(message)

/** The stream is one the app cannot save, such as a live or DRM-protected stream. */
class UnsupportedStreamException(message: String) : IOException(message)

/** A file that came back shorter than the server said, or empty. */
class IncompleteFileException(message: String) : IOException(message)

object DownloadHttp {

    /**
     * Not the shared client: its ad blocker answers some addresses with an empty 204, which
     * would be saved as an empty piece of video. Longer read timeout for slow connections.
     */
    val client: OkHttpClient by lazy {
        NetworkModule.okHttpClient.newBuilder()
            .apply { interceptors().clear() }
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    /** Status codes that mean the address itself stopped working, not a passing fault. */
    private val EXPIRED_CODES = setOf(401, 403, 404, 410)

    fun request(url: String, headers: Map<String, String>, range: String? = null): Request =
        Request.Builder()
            .url(url)
            .apply {
                headers.forEach { (name, value) -> header(name, value) }
                if (range != null) header("Range", range)
            }
            .build()

    /**
     * Runs [call] off the main thread. Cancelling the caller (a pause) cancels the call, also
     * while its body is still being read. Read the response off the main thread too.
     */
    suspend fun execute(call: Call): Response {
        // Also runs when the caller ends normally; cancelling a finished call does nothing.
        currentCoroutineContext()[Job]?.invokeOnCompletion { call.cancel() }
        return withContext(Dispatchers.IO) { call.execute() }
    }

    /** Throws for an error status: [SourceExpiredException] when the address stopped working. */
    fun checkStatus(response: Response) {
        if (response.isSuccessful) return
        val code = response.code
        response.close()
        if (code in EXPIRED_CODES) throw SourceExpiredException("HTTP $code from ${response.request.url.host}")
        throw IOException("HTTP $code from ${response.request.url.host}")
    }

    suspend fun fetchText(url: String, headers: Map<String, String>): Pair<String, String> = withContext(Dispatchers.IO) {
        execute(client.newCall(request(url, headers))).use { response ->
            checkStatus(response)
            // Relative addresses in a playlist are relative to where it was really served from.
            response.request.url.toString() to (response.body?.string().orEmpty())
        }
    }

    suspend fun fetchBytes(url: String, headers: Map<String, String>): ByteArray = withContext(Dispatchers.IO) {
        execute(client.newCall(request(url, headers))).use { response ->
            checkStatus(response)
            response.body?.bytes() ?: ByteArray(0)
        }
    }

    /**
     * Saves [url] (or [length] bytes of it from [offset]) to [target], through a ".part" file
     * that is renamed only once it is whole. Returns the number of bytes saved.
     */
    suspend fun downloadToFile(
        url: String,
        headers: Map<String, String>,
        target: File,
        offset: Long = 0,
        length: Long = -1,
        onBytes: (Long) -> Unit = {}
    ): Long = withContext(Dispatchers.IO) {
        val part = File(target.parentFile, target.name + ".part")
        target.parentFile?.mkdirs()
        val range = when {
            length > 0 -> "bytes=$offset-${offset + length - 1}"
            offset > 0 -> "bytes=$offset-"
            else -> null
        }
        execute(client.newCall(request(url, headers, range))).use { response ->
            checkStatus(response)
            if (range != null && response.code != 206) {
                throw IOException("Server ignored the byte range for ${response.request.url.host}")
            }
            val body = response.body ?: throw IncompleteFileException("No body from ${response.request.url.host}")
            val expected = body.contentLength()
            var written = 0L
            part.outputStream().use { out ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        written += n
                        onBytes(n.toLong())
                    }
                }
            }
            if (written == 0L || (expected > 0 && written != expected)) {
                part.delete()
                throw IncompleteFileException("Got $written of $expected bytes from ${response.request.url.host}")
            }
            if (!part.renameTo(target)) {
                part.delete()
                throw IOException("Could not save ${target.name}")
            }
            written
        }
    }
}
