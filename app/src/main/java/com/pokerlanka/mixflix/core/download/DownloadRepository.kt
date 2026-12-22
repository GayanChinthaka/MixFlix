package com.pokerlanka.mixflix.core.download

import android.content.Context
import android.net.Uri
import android.os.StatFs
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.pokerlanka.mixflix.core.database.AppDatabase
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.StreamResult
import com.pokerlanka.mixflix.core.model.SubtitleTrack
import com.pokerlanka.mixflix.core.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.GZIPInputStream

/** What the app knows about a title when the viewer asks to download it. */
data class DownloadRequest(
    val mediaId: Int,
    val mediaType: MediaType,
    val title: String,
    val season: Int = 1,
    val episode: Int = 1,
    val episodeTitle: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val totalEpisodesInSeason: Int = 1,
    val stream: StreamResult,
    val kind: DownloadKind,
    val quality: QualityOption,
    val serverId: String? = null,
    /** Subtitles to save with the video: site, online and Sinhala ones. */
    val subtitles: List<SubtitleTrack> = emptyList()
) {
    val key: String get() = DownloadKeys.of(mediaType, mediaId, season, episode)
}

/** An episode of a season download, added before its video is found. */
data class PendingEpisode(
    val mediaId: Int,
    val mediaType: MediaType,
    val title: String,
    val season: Int,
    val episode: Int,
    val episodeTitle: String?,
    val posterUrl: String?,
    val backdropUrl: String?,
    val totalEpisodesInSeason: Int,
    /** Looked for already without luck: added as failed. */
    val notFound: Boolean = false
)

class DownloadRepository private constructor(private val context: Context) {

    val dao: DownloadDao = AppDatabase.getInstance(context).downloadDao()
    val downloads: Flow<List<DownloadEntity>> = dao.observeAll()

    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences("downloads", Context.MODE_PRIVATE)

    private val _wifiOnly = MutableStateFlow(prefs.getBoolean(KEY_WIFI_ONLY, true))
    /** Download only on Wi-Fi (an unmetered network). On by default: videos are large. */
    val wifiOnly: StateFlow<Boolean> = _wifiOnly.asStateFlow()

    /** Where new downloads go: app storage on the phone, removed when the app is uninstalled. */
    val rootDir: File
        get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "downloads")

    fun setWifiOnly(on: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY, on).apply()
        _wifiOnly.value = on
        // The running work keeps its old network rule; start it again with the new one.
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        scope.launch { schedule() }
    }

    suspend fun get(key: String): DownloadEntity? = dao.get(key)

    /** Bytes free where downloads are saved. */
    fun freeBytes(): Long = runCatching { rootDir.apply { mkdirs() }.let { StatFs(it.path).availableBytes } }.getOrDefault(0L)

    /** Bytes all downloads use now. */
    suspend fun usedBytes(): Long = withContext(Dispatchers.IO) {
        rootDir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
    }

    /**
     * Adds [request] to the queue. Subtitles and the poster are saved alongside, in the
     * background. [createdAt] sets its place in the queue: the oldest downloads first.
     */
    suspend fun enqueue(request: DownloadRequest, createdAt: Long = System.currentTimeMillis()): DownloadEntity {
        val root = File(rootDir, request.key)
        withContext(Dispatchers.IO) {
            // A download of the same title that was deleted or failed starts clean.
            root.deleteRecursively()
            root.mkdirs()
        }
        val entity = DownloadEntity(
            createdAt = createdAt,
            key = request.key,
            mediaId = request.mediaId,
            mediaType = request.mediaType.apiPath,
            title = request.title,
            season = request.season,
            episode = request.episode,
            episodeTitle = request.episodeTitle,
            posterUrl = request.posterUrl,
            backdropUrl = request.backdropUrl,
            totalEpisodesInSeason = request.totalEpisodesInSeason,
            rootPath = root.absolutePath,
            kind = request.kind.name,
            sourceUrl = request.stream.streamUrl,
            headersJson = gson.toJson(request.stream.headers),
            serverId = request.serverId,
            qualityHeight = request.quality.height,
            bandwidth = request.quality.bandwidth,
            status = DownloadStatus.QUEUED.name,
            estimatedBytes = request.quality.estimatedBytes
        )
        dao.upsert(entity)
        AppLog.i("Queued download ${entity.key} (${request.kind}, ${request.quality.height}p)")
        schedule()
        scope.launch {
            savePoster(request.posterUrl, root)
            val saved = saveSubtitles(request.subtitles, request.stream.headers, root)
            dao.setSubtitles(entity.key, gson.toJson(saved))
        }
        return entity
    }

    /**
     * Adds episodes of a season download whose videos are not found yet, in [episodes]
     * order, after everything already in the queue. Each one is found in the background
     * on [serverId] first, and downloaded at the quality nearest [height] and [bandwidth].
     * An episode in [notFound] was looked for already: it is added as failed, to retry.
     */
    suspend fun addToFind(
        episodes: List<PendingEpisode>,
        serverId: String?,
        height: Int,
        bandwidth: Long
    ) {
        val start = System.currentTimeMillis()
        episodes.forEachIndexed { index, episode ->
            dao.upsert(
                DownloadEntity(
                    key = DownloadKeys.of(episode.mediaType, episode.mediaId, episode.season, episode.episode),
                    mediaId = episode.mediaId,
                    mediaType = episode.mediaType.apiPath,
                    title = episode.title,
                    season = episode.season,
                    episode = episode.episode,
                    episodeTitle = episode.episodeTitle,
                    posterUrl = episode.posterUrl,
                    backdropUrl = episode.backdropUrl,
                    totalEpisodesInSeason = episode.totalEpisodesInSeason,
                    rootPath = File(rootDir, DownloadKeys.of(episode.mediaType, episode.mediaId, episode.season, episode.episode)).absolutePath,
                    kind = DownloadKind.HLS.name,
                    sourceUrl = "",
                    serverId = serverId,
                    qualityHeight = height,
                    bandwidth = bandwidth,
                    status = if (episode.notFound) DownloadStatus.FAILED.name else DownloadStatus.FINDING.name,
                    errorMessage = if (episode.notFound) NOT_FOUND else null,
                    // One millisecond apart, so they download in episode order.
                    createdAt = start + index
                )
            )
        }
    }

    /**
     * The video of an episode that was [DownloadStatus.FINDING] was found: it joins the
     * queue in the place it had. False when it was paused, cancelled or deleted meanwhile.
     */
    suspend fun enqueueFound(request: DownloadRequest): Boolean {
        val item = dao.get(request.key) ?: return false
        if (item.statusValue != DownloadStatus.FINDING) return false
        enqueue(request, createdAt = item.createdAt)
        return true
    }

    /** An episode's video could not be found, or does not fit: it fails, to retry later. */
    suspend fun failFinding(key: String, message: String) {
        dao.changeStatus(key, DownloadStatus.FINDING.name, DownloadStatus.FAILED.name, message)
    }

    suspend fun pause(key: String) {
        dao.changeStatus(key, DownloadStatus.DOWNLOADING.name, DownloadStatus.PAUSED.name)
        dao.changeStatus(key, DownloadStatus.QUEUED.name, DownloadStatus.PAUSED.name)
        dao.changeStatus(key, DownloadStatus.FINDING.name, DownloadStatus.PAUSED.name)
    }

    /** Pauses every download, so none starts next. */
    suspend fun pauseAll() {
        dao.pauseAll()
    }

    suspend fun resumeAll() {
        if (dao.resumeAll() > 0) schedule()
    }

    /** Stops a download and keeps it in the list as cancelled. A running one stops within a second. */
    suspend fun cancel(key: String) {
        val item = dao.get(key) ?: return
        if (item.statusValue.isActive || item.statusValue == DownloadStatus.PAUSED) {
            dao.changeStatus(key, item.status, DownloadStatus.CANCELLED.name)
        }
    }

    /** Goes on with a paused, failed or cancelled download: from the queue, or by finding its video first. */
    suspend fun resume(key: String) {
        val item = dao.get(key) ?: return
        if (item.statusValue in setOf(DownloadStatus.PAUSED, DownloadStatus.FAILED, DownloadStatus.CANCELLED)) {
            val next = if (item.sourceUrl.isBlank()) DownloadStatus.FINDING else DownloadStatus.QUEUED
            dao.changeStatus(key, item.status, next.name)
            schedule()
        }
    }

    /** The video was found again at a new address: go on downloading from there. */
    suspend fun replaceSource(key: String, stream: StreamResult, serverId: String?) {
        dao.replaceSource(key, stream.streamUrl, gson.toJson(stream.headers), serverId)
        schedule()
    }

    suspend fun delete(key: String) {
        val item = dao.get(key) ?: return
        // While downloading, the worker stops it, then removes its files and row. Changed
        // only if still downloading, so one that just finished is not left behind.
        if (dao.changeStatus(key, DownloadStatus.DOWNLOADING.name, DownloadStatus.REMOVING.name) == 0) {
            withContext(Dispatchers.IO) { File(item.rootPath).deleteRecursively() }
            dao.delete(key)
        }
    }

    suspend fun deleteAll() {
        dao.getAll().forEach { delete(it.key) }
    }

    /** Starts the download work if anything is queued. Safe to call often. */
    suspend fun schedule() {
        if (dao.countActive() == 0) return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (_wifiOnly.value) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresStorageNotLow(true)
            .build()
        val request = OneTimeWorkRequestBuilder<DownloadWorker>().setConstraints(constraints).build()
        // A running worker picks up new items itself; this one runs after it, in case it was
        // just finishing when the item was added.
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /** At app start: a download that was running when the app was killed goes back in the queue. */
    fun onAppStart() {
        scope.launch {
            val running = WorkManager.getInstance(context).getWorkInfosForUniqueWork(WORK_NAME).get()
                .any { !it.state.isFinished }
            if (!running) {
                dao.requeueInterrupted()
                // Deleted while the app was being closed: finish removing it.
                dao.getAll().filter { it.statusValue == DownloadStatus.REMOVING }.forEach {
                    File(it.rootPath).deleteRecursively()
                    dao.delete(it.key)
                }
            }
            schedule()
        }
    }

    /** The saved video as the player opens it, or null when it is not complete. */
    fun localStream(item: DownloadEntity): StreamResult? =
        savedStream(item) { path -> Uri.fromFile(File(item.rootPath, path)).toString() }

    /**
     * The saved video as a TV on the same Wi-Fi opens it from this phone, under [baseUrl]
     * (from [DownloadLanServer.start]), or null when it is not complete.
     */
    fun lanStream(item: DownloadEntity, baseUrl: String): StreamResult? =
        savedStream(item) { path -> "$baseUrl/${Uri.encode(item.key)}/" + path.split('/').joinToString("/") { Uri.encode(it) } }

    /** The video and its subtitles, each at [address] of its path inside the download's folder. */
    private fun savedStream(item: DownloadEntity, address: (path: String) -> String): StreamResult? {
        if (item.statusValue != DownloadStatus.COMPLETED) return null
        val root = File(item.rootPath)
        val video = when (item.kindValue) {
            DownloadKind.HLS -> LocalPlaylistWriter.MASTER
            DownloadKind.MP4 -> Mp4Downloader.FILE
        }
        if (!File(root, video).exists()) return null
        val subtitles = savedSubtitles(item)
            .filter { File(root, it.file).exists() }
            .map { SubtitleTrack(url = address(it.file), label = it.label, language = it.language) }
        return StreamResult(streamUrl = address(video), subtitles = subtitles, sourceLabel = "Downloaded")
    }

    fun posterFile(item: DownloadEntity): File? = File(item.rootPath, POSTER).takeIf { it.exists() }

    private fun savedSubtitles(item: DownloadEntity): List<SavedSubtitle> = runCatching<List<SavedSubtitle>> {
        gson.fromJson(item.subtitlesJson, object : TypeToken<List<SavedSubtitle>>() {}.type)
    }.getOrNull().orEmpty()

    private suspend fun savePoster(url: String?, root: File) {
        if (url.isNullOrBlank()) return
        runCatching {
            DownloadHttp.downloadToFile(url, emptyMap(), File(root, POSTER))
        }.onFailure { AppLog.w("Could not save the poster: ${it.message}") }
    }

    /**
     * Copies each subtitle into the download's folder. Online ones are fetched (site ones with
     * the video's headers), unzipped when gzipped, and named .vtt or .srt by what they hold,
     * because the player picks the format from the name.
     */
    private suspend fun saveSubtitles(tracks: List<SubtitleTrack>, streamHeaders: Map<String, String>, root: File): List<SavedSubtitle> {
        val dir = File(root, "subs").apply { mkdirs() }
        val saved = mutableListOf<SavedSubtitle>()
        tracks.distinctBy { it.url }.forEachIndexed { index, track ->
            runCatching {
                var bytes = when {
                    track.url.startsWith("http") -> DownloadHttp.fetchBytes(track.url, streamHeaders)
                    else -> context.contentResolver.openInputStream(Uri.parse(track.url))?.use { it.readBytes() }
                } ?: return@runCatching
                if (SubtitleFiles.isGzip(bytes)) bytes = GZIPInputStream(bytes.inputStream()).use { it.readBytes() }
                val text = String(bytes, Charsets.UTF_8)
                val ext = SubtitleFiles.extensionFor(text) ?: return@runCatching
                val lang = track.language.ifBlank { "und" }.filter { it.isLetterOrDigit() }.take(8)
                val name = "${lang}_${index + 1}.$ext"
                File(dir, name).writeBytes(bytes)
                saved += SavedSubtitle(file = "subs/$name", label = track.label, language = track.language)
            }.onFailure { AppLog.w("Could not save subtitle ${track.label}: ${it.message}") }
        }
        AppLog.i("Saved ${saved.size} of ${tracks.size} subtitles with the download")
        return saved
    }

    companion object {
        private const val WORK_NAME = "downloads"
        private const val KEY_WIFI_ONLY = "wifi_only"
        private const val POSTER = "poster.jpg"

        /** Why an episode of a season download failed, shown after "Failed:". */
        const val NOT_FOUND = "the video was not found on any server"
        const val NO_SPACE = "not enough space on this phone"

        @Volatile
        private var instance: DownloadRepository? = null

        fun get(context: Context): DownloadRepository =
            instance ?: synchronized(this) {
                instance ?: DownloadRepository(context.applicationContext).also { instance = it }
            }
    }
}
