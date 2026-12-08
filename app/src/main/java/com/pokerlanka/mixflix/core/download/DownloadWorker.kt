package com.pokerlanka.mixflix.core.download

import android.content.Context
import android.os.SystemClock
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.pokerlanka.mixflix.core.network.ConnectivityCheck
import com.pokerlanka.mixflix.core.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Downloads the queue, one item at a time, until it is empty. Pausing or deleting an item
 * changes its status; the worker sees that within a second and moves on to the next one.
 */
class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val repo = DownloadRepository.get(context)
    private val dao = repo.dao

    override suspend fun doWork(): Result {
        AppLog.i("Download work started")
        // Only one download worker runs at a time, so a download still marked as running was
        // cut off (the app was killed or updated): it goes back in the queue. One deleted
        // then is removed now.
        dao.requeueInterrupted()
        dao.getAll().filter { it.statusValue == DownloadStatus.REMOVING }.forEach {
            File(it.rootPath).deleteRecursively()
            dao.delete(it.key)
        }
        setForegroundSafely(null, null)
        var retryLater = false
        while (!isStopped) {
            val item = dao.nextQueued() ?: break
            if (dao.changeStatus(item.key, DownloadStatus.QUEUED.name, DownloadStatus.DOWNLOADING.name) == 0) continue
            if (!runOne(item)) {
                retryLater = true
                break
            }
        }
        AppLog.i("Download work finished${if (retryLater) "; will try again when the network is back" else ""}")
        return if (retryLater) Result.retry() else Result.success()
    }

    /** Downloads [item]. False when the network went away and the work should run again later. */
    private suspend fun runOne(item: DownloadEntity): Boolean = coroutineScope {
        var networkLost = false
        val title = item.episodeTitle?.let { "${item.title} · $it" } ?: item.title
        val done = AtomicInteger(item.segmentsDone)
        val total = AtomicInteger(item.segmentsTotal)
        val bytes = AtomicLong(item.bytesDownloaded)
        val listener: ProgressListener = { d, t, b ->
            if (t > 0) {
                done.set(d)
                total.set(t)
            }
            bytes.set(b)
        }
        val job = launch(Dispatchers.IO) {
            networkLost = download(item, listener)
        }
        // Saves progress, updates the notification, and stops the download when it was
        // paused or deleted from the app.
        val watcher = launch {
            var lastNotified = 0L
            while (job.isActive) {
                delay(1_000)
                dao.setProgress(item.key, done.get(), total.get(), bytes.get())
                val status = dao.statusOf(item.key)
                if (status != DownloadStatus.DOWNLOADING.name) {
                    AppLog.i("Download of ${item.key} stopped: now $status")
                    job.cancel()
                    break
                }
                val now = SystemClock.elapsedRealtime()
                if (now - lastNotified >= 2_000) {
                    lastNotified = now
                    val percent = when {
                        total.get() > 0 -> done.get() * 100 / total.get()
                        item.estimatedBytes > 0 -> (bytes.get() * 100 / item.estimatedBytes).toInt().coerceAtMost(99)
                        else -> null
                    }
                    setForegroundSafely(title, percent)
                }
            }
        }
        try {
            job.join()
        } finally {
            watcher.cancel()
            withContext(NonCancellable) {
                dao.setProgress(item.key, done.get(), total.get(), bytes.get())
                // Stopped by Android (no network the settings allow, or the time limit): back
                // in the queue, so it goes on when the work runs again.
                if (isStopped) dao.changeStatus(item.key, DownloadStatus.DOWNLOADING.name, DownloadStatus.QUEUED.name)
                if (dao.statusOf(item.key) == DownloadStatus.REMOVING.name) {
                    File(item.rootPath).deleteRecursively()
                    dao.delete(item.key)
                    AppLog.i("Deleted download ${item.key}")
                }
            }
        }
        !networkLost
    }

    /** Runs one download to its end. True when it stopped because the network went away. */
    private suspend fun download(item: DownloadEntity, listener: ProgressListener): Boolean {
        val root = File(item.rootPath)
        val headers: Map<String, String> = runCatching<Map<String, String>> {
            Gson().fromJson(item.headersJson, object : TypeToken<Map<String, String>>() {}.type)
        }.getOrNull().orEmpty()
        return try {
            val saved = when (item.kindValue) {
                DownloadKind.HLS -> HlsDownloader(headers, root, listener)
                    .download(item.sourceUrl, item.qualityHeight, item.bandwidth, expectedFiles = item.segmentsTotal)
                    .second
                DownloadKind.MP4 -> Mp4Downloader.download(item.sourceUrl, headers, root, listener)
            }
            if (dao.complete(item.key, saved, System.currentTimeMillis()) > 0) {
                AppLog.i("Downloaded ${item.key}: ${saved / (1024 * 1024)} MB")
                DownloadNotifications.showResult(applicationContext, item, DownloadStatus.COMPLETED)
            }
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: SourceExpiredException) {
            AppLog.w("Address of ${item.key} stopped working: ${e.message}")
            if (dao.changeStatus(item.key, DownloadStatus.DOWNLOADING.name, DownloadStatus.NEEDS_STREAM.name, e.message) > 0) {
                DownloadNotifications.showResult(applicationContext, item, DownloadStatus.NEEDS_STREAM)
            }
            false
        } catch (e: UnsupportedStreamException) {
            AppLog.w("Cannot download ${item.key}: ${e.message}")
            fail(item, e.message)
            false
        } catch (e: IOException) {
            // A pause cancels the transfer, which OkHttp reports as an IOException.
            currentCoroutineContext().ensureActive()
            if (!ConnectivityCheck.isOnline(applicationContext)) {
                AppLog.w("Network lost while downloading ${item.key}: ${e.message}")
                dao.changeStatus(item.key, DownloadStatus.DOWNLOADING.name, DownloadStatus.QUEUED.name)
                true
            } else {
                AppLog.w("Download of ${item.key} failed: ${e.message}", e)
                fail(item, e.message)
                false
            }
        }
    }

    private suspend fun fail(item: DownloadEntity, message: String?) {
        if (dao.changeStatus(item.key, DownloadStatus.DOWNLOADING.name, DownloadStatus.FAILED.name, message) > 0) {
            DownloadNotifications.showResult(applicationContext, item, DownloadStatus.FAILED)
        }
    }

    private suspend fun setForegroundSafely(title: String?, percent: Int?) {
        try {
            val queued = (dao.countActive() - 1).coerceAtLeast(0)
            setForeground(DownloadNotifications.foregroundInfo(applicationContext, title, percent, queued))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Android 12+ refuses a foreground start from the background, and Android 15
            // refuses one once the daily data-sync time is used up. The work still runs.
            AppLog.w("Could not show the download notification: ${e.message}")
        }
    }
}
