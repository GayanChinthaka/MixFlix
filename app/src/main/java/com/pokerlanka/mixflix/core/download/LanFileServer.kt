package com.pokerlanka.mixflix.core.download

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.engine.ApplicationEngine
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.head
import io.ktor.server.routing.routing
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.SecureRandom

/**
 * A small HTTP server for download folders: GET and HEAD of /dl/<secret>/<key>/<path>, with
 * byte ranges. [findRoot] gives the folder of a finished download by its key, or null. Each
 * start makes a new secret that every address must hold, and only files inside the folder
 * are served (see [LanShare.resolve]). No Android calls, so it is tested on the computer.
 */
class LanFileServer(
    private val findRoot: suspend (key: String) -> File?,
    private val log: (String) -> Unit = {},
    /** Milliseconds on a clock that does not jump, for [lastRequestAt]. */
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 }
) {

    private var engine: ApplicationEngine? = null
    private var boundHost: String? = null
    private var port = 0
    private var token = ""

    /** When a file was last asked for, on [clock]. */
    @Volatile
    var lastRequestAt = 0L
        private set

    val isRunning: Boolean
        @Synchronized get() = engine != null

    /**
     * Starts serving on [host] at the first free port of [ports], and returns the address the
     * download folders are under, such as http://192.168.1.5:8766/dl/<secret>. Already running
     * on [host]: returns the same address. Blocks; call it off the main thread.
     */
    @Synchronized
    fun start(host: String, ports: IntRange): String {
        if (engine != null && boundHost == host) {
            lastRequestAt = clock()
            return baseUrl()
        }
        stopLocked()
        val secret = newToken()
        var lastError: Exception? = null
        for (candidate in ports) {
            val server = embeddedServer(CIO, port = candidate, host = host) {
                routing {
                    get("/dl/{token}/{key}/{path...}") { serve(call, headOnly = false) }
                    head("/dl/{token}/{key}/{path...}") { serve(call, headOnly = true) }
                }
            }
            try {
                server.start(wait = false)
            } catch (e: Exception) {
                // The port is taken: try the next one.
                lastError = e
                runCatching { server.stop(0, 0) }
                continue
            }
            engine = server
            boundHost = host
            port = candidate
            token = secret
            lastRequestAt = clock()
            log("Serving downloads to the TV at $host:$candidate")
            return baseUrl()
        }
        throw IOException("Could not open a port for the TV on $host", lastError)
    }

    @Synchronized
    fun stop() = stopLocked()

    private fun stopLocked() {
        val server = engine ?: return
        engine = null
        boundHost = null
        token = ""
        // Stopping waits for open requests to end, so it runs off the caller's thread.
        Thread({ runCatching { server.stop(GRACE_MS, TIMEOUT_MS) } }, "lan-server-stop").start()
        log("Stopped serving downloads to the TV")
    }

    private fun baseUrl(): String = "http://$boundHost:$port/dl/$token"

    private suspend fun serve(call: ApplicationCall, headOnly: Boolean) {
        lastRequestAt = clock()
        if (!LanShare.tokenMatches(call.parameters["token"], token)) {
            log("TV server: refused a request without the right secret")
            call.respond(HttpStatusCode.NotFound)
            return
        }
        val key = call.parameters["key"].orEmpty()
        val parts = call.parameters.getAll("path").orEmpty()
        val file = findRoot(key)?.let { LanShare.resolve(it, parts) }
        if (file == null) {
            log("TV server: no file $key/${parts.joinToString("/")}")
            call.respond(HttpStatusCode.NotFound)
            return
        }
        if (file.extension == "m3u8" || parts.firstOrNull() == "subs") log("TV server: sending $key/${parts.joinToString("/")}")

        val length = file.length()
        val type = ContentType.parse(LanShare.contentTypeFor(file.name))
        call.response.header(HttpHeaders.AcceptRanges, "bytes")
        when (val range = LanShare.parseRange(call.request.headers[HttpHeaders.Range], length)) {
            LanShare.ByteRange.Unsatisfiable -> {
                call.response.header(HttpHeaders.ContentRange, "bytes */$length")
                call.respond(HttpStatusCode.RequestedRangeNotSatisfiable)
            }
            LanShare.ByteRange.Whole -> call.respond(
                if (headOnly) FileHead(length, type, HttpStatusCode.OK) else FileBody(file, 0, length, type, HttpStatusCode.OK)
            )
            is LanShare.ByteRange.Part -> {
                call.response.header(HttpHeaders.ContentRange, "bytes ${range.first}-${range.last}/$length")
                val status = HttpStatusCode.PartialContent
                call.respond(
                    if (headOnly) FileHead(range.length, type, status) else FileBody(file, range.first, range.length, type, status)
                )
            }
        }
    }

    /** The headers of a HEAD answer, without the bytes. */
    private class FileHead(
        override val contentLength: Long,
        override val contentType: ContentType,
        override val status: HttpStatusCode
    ) : OutgoingContent.NoContent()

    /** [length] bytes of [file] from [offset]. */
    private class FileBody(
        private val file: File,
        private val offset: Long,
        private val length: Long,
        override val contentType: ContentType,
        override val status: HttpStatusCode
    ) : OutgoingContent.WriteChannelContent() {
        override val contentLength: Long get() = length

        override suspend fun writeTo(channel: ByteWriteChannel) {
            withContext(Dispatchers.IO) {
                RandomAccessFile(file, "r").use { input ->
                    input.seek(offset)
                    val buffer = ByteArray(BUFFER_BYTES)
                    var left = length
                    while (left > 0) {
                        val read = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                        if (read < 0) break
                        channel.writeFully(buffer, 0, read)
                        left -= read
                    }
                }
            }
        }
    }

    private companion object {
        const val GRACE_MS = 200L
        const val TIMEOUT_MS = 1_000L
        const val BUFFER_BYTES = 64 * 1024

        fun newToken(): String {
            val bytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
