package com.pokerlanka.mixflix.core.download

import android.content.Context
import android.os.SystemClock
import com.pokerlanka.mixflix.core.util.AppLog
import java.io.File

/**
 * Serves this phone's finished downloads to a TV on the same Wi-Fi, so a download plays on
 * the TV (see [LanFileServer]). [WatchOnTvService] keeps the phone awake while it runs.
 */
class DownloadLanServer private constructor(context: Context) {

    private val repo = DownloadRepository.get(context)

    private val server = LanFileServer(
        findRoot = { key ->
            repo.get(key)?.takeIf { it.statusValue == DownloadStatus.COMPLETED }?.let { File(it.rootPath) }
        },
        log = { AppLog.i(it) },
        clock = { SystemClock.elapsedRealtime() }
    )

    /** When the TV last asked for a file ([SystemClock.elapsedRealtime]). */
    val lastRequestAt: Long get() = server.lastRequestAt

    val isRunning: Boolean get() = server.isRunning

    /**
     * Starts serving on [host], this phone's address on the TV's network, and returns the
     * address the download folders are under. Blocks; call it off the main thread.
     */
    fun start(host: String): String = server.start(host, PORTS)

    fun stop() = server.stop()

    companion object {
        /** Tried in turn; the first free one is used. */
        private val PORTS = 8766..8775

        @Volatile
        private var instance: DownloadLanServer? = null

        fun get(context: Context): DownloadLanServer =
            instance ?: synchronized(this) {
                instance ?: DownloadLanServer(context.applicationContext).also { instance = it }
            }
    }
}
