package com.pokerlanka.mixflix.ui.viewmodel

import android.app.Application
import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.download.DownloadEntity
import com.pokerlanka.mixflix.core.download.DownloadKeys
import com.pokerlanka.mixflix.core.download.DownloadKind
import com.pokerlanka.mixflix.core.download.DownloadRepository
import com.pokerlanka.mixflix.core.download.DownloadStatus
import com.pokerlanka.mixflix.core.download.PendingEpisode
import com.pokerlanka.mixflix.core.download.DownloadRequest
import com.pokerlanka.mixflix.core.download.HlsDownloader
import com.pokerlanka.mixflix.core.download.Mp4Downloader
import com.pokerlanka.mixflix.core.download.QualityOption
import com.pokerlanka.mixflix.core.download.QualityPicker
import com.pokerlanka.mixflix.core.download.UnsupportedStreamException
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.StreamResult
import com.pokerlanka.mixflix.core.model.SubtitleTrack
import com.pokerlanka.mixflix.core.network.SubtitleRepository
import com.pokerlanka.mixflix.core.network.TmdbRepository
import com.pokerlanka.mixflix.core.player.DirectStreams
import com.pokerlanka.mixflix.core.player.StreamKind
import com.pokerlanka.mixflix.core.player.StreamProbe
import com.pokerlanka.mixflix.core.servers.PlayerServer
import com.pokerlanka.mixflix.core.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The movie or episode the viewer asked to download. */
data class DownloadTarget(
    val mediaId: Int,
    val mediaType: MediaType,
    val title: String,
    val season: Int = 1,
    val episode: Int = 1,
    val episodeTitle: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val totalEpisodesInSeason: Int = 1
) {
    val key: String get() = DownloadKeys.of(mediaType, mediaId, season, episode)
}

/** Space kept free after a download, so the phone does not run out. */
const val DOWNLOAD_SPACE_MARGIN_BYTES = 300L * 1024 * 1024

/** In a season download: this is episode [number] of the [total] that are being added. */
data class SeasonStep(val number: Int, val total: Int)

/** A toast: a string, or a plural for [quantity], with its format arguments. */
data class DownloadMessage(
    @StringRes val res: Int = 0,
    @PluralsRes val plural: Int = 0,
    val quantity: Int = 0,
    val args: List<Any> = emptyList()
) {
    fun text(context: Context): String = when {
        plural != 0 -> context.resources.getQuantityString(plural, quantity, *args.toTypedArray())
        else -> context.getString(res, *args.toTypedArray())
    }
}

/** The steps before a download is queued, each shown as a dialog. */
sealed interface PrepareState {
    val target: DownloadTarget

    /** Hidden pages look for the video on [servers], as the player does. */
    data class Finding(
        override val target: DownloadTarget,
        val servers: List<PlayerServer>,
        val replacing: Boolean,
        val step: SeasonStep? = null
    ) : PrepareState

    data class Checking(override val target: DownloadTarget, val step: SeasonStep? = null) : PrepareState

    data class ChooseQuality(
        override val target: DownloadTarget,
        val stream: StreamResult,
        val serverId: String?,
        val kind: DownloadKind,
        val options: List<QualityOption>,
        val selected: QualityOption,
        val freeBytes: Long,
        val subtitles: List<SubtitleTrack>,
        /** How many episodes this choice is for: more than 1 in a season download. */
        val episodeCount: Int = 1
    ) : PrepareState

    data class Failed(override val target: DownloadTarget, @StringRes val messageRes: Int, val detail: String? = null) : PrepareState
}

class DownloadsViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = DownloadRepository.get(application)
    private val tmdb = TmdbRepository(isTv = false)
    private val subtitleRepo = SubtitleRepository(application)

    val downloads: StateFlow<List<DownloadEntity>> =
        repo.downloads.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val byKey: StateFlow<Map<String, DownloadEntity>> =
        repo.downloads.map { list -> list.associateBy { it.key } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val wifiOnly: StateFlow<Boolean> = repo.wifiOnly

    private val _usedBytes = MutableStateFlow(0L)
    val usedBytes: StateFlow<Long> = _usedBytes.asStateFlow()
    private val _freeBytes = MutableStateFlow(0L)
    val freeBytes: StateFlow<Long> = _freeBytes.asStateFlow()

    private val _prepare = MutableStateFlow<PrepareState?>(null)
    val prepare: StateFlow<PrepareState?> = _prepare.asStateFlow()

    /** Short messages to show as a toast. */
    private val _messages = MutableSharedFlow<DownloadMessage>(extraBufferCapacity = 4)
    val messages: SharedFlow<DownloadMessage> = _messages.asSharedFlow()

    private var subtitleSearch: Deferred<List<SubtitleTrack>>? = null
    private var checkJob: Job? = null

    /**
     * A season download while its quality is chosen. The episodes are looked for in order
     * until one is found and the viewer picks a quality; the rest are then added to
     * Downloads and found in the background, at that quality, on the same server first.
     */
    private class SeasonBatch(val items: List<Pair<DownloadTarget, List<PlayerServer>>>) {
        var next = 0
        /** Episodes looked for before the quality was chosen, without luck. */
        val notFound = mutableListOf<DownloadTarget>()
        val remaining: Int get() = items.size - next
    }
    private var batch: SeasonBatch? = null

    private val _findAttempt = MutableStateFlow(0)
    /** Goes up to look again for an episode that could not be found while offline. */
    val findAttempt: StateFlow<Int> = _findAttempt.asStateFlow()

    /** The servers for a download, best first; null until the screen that owns the server list gives them. */
    private val serverSource = MutableStateFlow<((DownloadEntity) -> List<PlayerServer>)?>(null)

    /** Sets how the servers for a download are listed, best first, as the player ranks them. */
    fun setServers(source: (DownloadEntity) -> List<PlayerServer>) {
        serverSource.value = source
    }

    fun serversFor(item: DownloadEntity): List<PlayerServer> = serverSource.value?.invoke(item).orEmpty()

    /** The episode whose video is being found or checked in the background, if any. */
    private val backgroundChecking = MutableStateFlow<String?>(null)

    /** Episodes whose server could not give the video directly this session: their pages are loaded instead. */
    private val directFailed = MutableStateFlow<Set<String>>(emptySet())

    /** Online subtitles looked for ahead, for the next episodes to find. */
    private val subtitlesAhead = mutableMapOf<String, Deferred<List<SubtitleTrack>>>()
    private var directJob: Job? = null

    /**
     * The episode of a season download whose server pages load in the background now, out
     * of sight: the first one still to find, when its server could not give the video
     * directly, and once nothing else waits in the queue. So a page-found link, which
     * expires soon, is found only when its turn is near.
     */
    val toFind: StateFlow<DownloadEntity?> = combine(repo.downloads, backgroundChecking, directFailed) { list, checking, failed ->
        val next = list.filter { it.statusValue == DownloadStatus.FINDING }.minByOrNull { it.createdAt }
        when {
            next == null || checking != null -> null
            next.key !in failed -> null
            list.any { it.statusValue == DownloadStatus.QUEUED } -> null
            else -> next
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The episode whose video is being found or checked in the background now. */
    val findingKey: StateFlow<String?> = combine(toFind, backgroundChecking) { item, checking -> checking ?: item?.key }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        // Episodes of a season download are found one at a time, in episode order. A server
        // that gives the video directly answers in about a second, with a link that lasts:
        // those join the queue at once, one after another.
        viewModelScope.launch {
            combine(repo.downloads, backgroundChecking, directFailed, serverSource) { list, checking, failed, servers ->
                if (checking != null || servers == null) null
                else list.filter { it.statusValue == DownloadStatus.FINDING }.minByOrNull { it.createdAt }
                    ?.takeIf { it.key !in failed }
                    ?.let { next -> next to list.filter { it.statusValue == DownloadStatus.FINDING }.sortedBy { it.createdAt } }
            }.collect { pair -> pair?.let { (next, findingInOrder) -> findDirectly(next, findingInOrder) } }
        }
    }

    private fun findDirectly(item: DownloadEntity, findingInOrder: List<DownloadEntity>) {
        if (!backgroundChecking.compareAndSet(null, item.key)) return
        // Subtitles for this episode and the next few, searched side by side.
        findingInOrder.take(SUBTITLES_AHEAD).forEach { next ->
            subtitlesAhead.getOrPut(next.key) { viewModelScope.async { searchSubtitles(next.toTarget()) } }
        }
        viewModelScope.launch {
            try {
                val server = serversFor(item).firstOrNull { DirectStreams.supports(it) }
                val stream = server?.let { DirectStreams.resolve(it) }
                if (server != null && stream != null) addFound(item, stream, server.id)
                else directFailed.value = directFailed.value + item.key
            } finally {
                backgroundChecking.value = null
            }
        }
    }

    fun refreshStorage() {
        viewModelScope.launch {
            _usedBytes.value = repo.usedBytes()
            _freeBytes.value = repo.freeBytes()
        }
    }

    /** From a title's page: find the video on [servers] first. */
    fun findAndDownload(target: DownloadTarget, servers: List<PlayerServer>) {
        if (servers.isEmpty()) {
            _prepare.value = PrepareState.Failed(target, R.string.download_prepare_not_found)
            return
        }
        startSubtitleSearch(target)
        startFinding(PrepareState.Finding(target, servers, replacing = false))
    }

    /**
     * Asks a server that gives the video directly first, which takes about a second, and
     * loads the server pages only when that does not work.
     */
    private fun startFinding(finding: PrepareState.Finding) {
        val direct = finding.servers.firstOrNull { DirectStreams.supports(it) }
        if (direct == null) {
            _prepare.value = finding
            return
        }
        directJob?.cancel()
        val asking = PrepareState.Checking(finding.target, finding.step)
        _prepare.value = asking
        directJob = viewModelScope.launch {
            val stream = DirectStreams.resolve(direct)
            if (_prepare.value !== asking) return@launch
            if (stream == null) _prepare.value = finding
            else handleFound(finding, stream, direct.id)
        }
    }

    /**
     * From a series page: every episode of a season in [items] (each with its servers),
     * in the order they download. Episodes already downloaded or queued are left out.
     */
    fun downloadSeason(items: List<Pair<DownloadTarget, List<PlayerServer>>>) {
        val todo = items.filter { (target, _) ->
            when (byKey.value[target.key]?.statusValue) {
                null, DownloadStatus.FAILED, DownloadStatus.CANCELLED -> true
                else -> false
            }
        }
        if (todo.isEmpty()) {
            _messages.tryEmit(DownloadMessage(R.string.download_season_nothing_new))
            return
        }
        batch = SeasonBatch(todo)
        findNextInBatch()
    }

    /** The background finder found the video of [item], an episode of a season download, on its server pages. */
    fun onBackgroundFound(item: DownloadEntity, stream: StreamResult, serverId: String?) {
        if (!backgroundChecking.compareAndSet(null, item.key)) return
        viewModelScope.launch {
            try {
                addFound(item, stream, serverId)
            } finally {
                backgroundChecking.value = null
            }
        }
    }

    /** Checks the video found for [item] and puts the episode in the queue, in its place. */
    private suspend fun addFound(item: DownloadEntity, stream: StreamResult, serverId: String?) {
        val target = item.toTarget()
        try {
            val online = subtitlesAhead.remove(item.key) ?: viewModelScope.async { searchSubtitles(target) }
            val (kind, options) = inspect(stream)
            val option = QualityPicker.pick(options, item.qualityHeight, item.bandwidth) ?: options.first()
            // Space the queue still needs, so the queue as a whole fits.
            val waiting = byKey.value.values
                .filter { it.statusValue == DownloadStatus.QUEUED || it.statusValue == DownloadStatus.DOWNLOADING }
                .sumOf { (it.estimatedBytes - it.bytesDownloaded).coerceAtLeast(0) }
            if (option.estimatedBytes > 0 && option.estimatedBytes + waiting + DOWNLOAD_SPACE_MARGIN_BYTES > repo.freeBytes()) {
                AppLog.w("Season download: no space for ${item.key}")
                repo.failFinding(item.key, DownloadRepository.NO_SPACE)
            } else {
                val subtitles = (stream.subtitles + online.await()).distinctBy { it.url }
                if (repo.enqueueFound(request(target, stream, kind, option, serverId, subtitles))) {
                    AppLog.i("Season download: found ${item.key} on $serverId")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logCheckFailure(target, e)
            repo.failFinding(item.key, e.message ?: DownloadRepository.NOT_FOUND)
        }
    }

    /**
     * The background finder tried every server for [item] without luck. Without internet
     * that says nothing about the servers: it tries again a little later instead.
     */
    fun onBackgroundFailed(item: DownloadEntity, online: Boolean) {
        if (!online) {
            AppLog.w("Season download: offline while finding ${item.key}; trying again later")
            viewModelScope.launch {
                delay(OFFLINE_RETRY_MS)
                _findAttempt.value++
            }
            return
        }
        AppLog.w("Season download: no video for ${item.key}")
        viewModelScope.launch { repo.failFinding(item.key, DownloadRepository.NOT_FOUND) }
    }

    /** From Downloads: the video's link expired. Find it again, the last server first, and go on. */
    fun findAgain(item: DownloadEntity, servers: List<PlayerServer>) {
        val target = item.toTarget()
        if (servers.isEmpty()) {
            _prepare.value = PrepareState.Failed(target, R.string.download_prepare_not_found)
            return
        }
        startFinding(PrepareState.Finding(target, servers.sortedByDescending { it.id == item.serverId }, replacing = true))
    }

    /** From the player: the video is already found. */
    fun downloadFromPlayer(target: DownloadTarget, stream: StreamResult, serverId: String?, subtitles: List<SubtitleTrack>) {
        check(target, stream, serverId, subtitles)
    }

    fun onStreamFound(stream: StreamResult, serverId: String?) {
        val state = _prepare.value as? PrepareState.Finding ?: return
        handleFound(state, stream, serverId)
    }

    private fun handleFound(state: PrepareState.Finding, stream: StreamResult, serverId: String?) {
        if (state.replacing) {
            _prepare.value = null
            viewModelScope.launch {
                repo.replaceSource(state.target.key, stream, serverId)
                _messages.tryEmit(DownloadMessage(R.string.download_prepare_found_again))
            }
            return
        }
        check(state.target, stream, serverId, stream.subtitles, state.step)
    }

    fun onFindFailed() {
        val state = _prepare.value as? PrepareState.Finding ?: return
        batch?.let { season ->
            AppLog.w("Season download: no video for ${state.target.key}")
            season.notFound += state.target
            findNextInBatch()
            return
        }
        _prepare.value = PrepareState.Failed(state.target, R.string.download_prepare_not_found)
    }

    fun selectQuality(option: QualityOption) {
        val state = _prepare.value as? PrepareState.ChooseQuality ?: return
        _prepare.value = state.copy(selected = option)
    }

    fun confirm() {
        val s = _prepare.value as? PrepareState.ChooseQuality ?: return
        _prepare.value = null
        val season = batch
        batch = null
        viewModelScope.launch {
            // Queued first, so it is first in line; the rest follow in episode order.
            repo.enqueue(request(s.target, s.stream, s.kind, s.selected, s.serverId, s.subtitles))
            if (season == null) {
                _messages.tryEmit(DownloadMessage(R.string.download_queued_toast))
                return@launch
            }
            val rest = season.items.drop(season.next).map { it.first }
            repo.addToFind(
                episodes = season.notFound.map { it.pending(notFound = true) } + rest.map { it.pending() },
                serverId = s.serverId,
                height = s.selected.height,
                bandwidth = s.selected.bandwidth
            )
            val added = 1 + rest.size
            _messages.tryEmit(
                if (season.notFound.isEmpty()) {
                    DownloadMessage(plural = R.plurals.download_season_queued_all, quantity = added, args = listOf(added))
                } else {
                    DownloadMessage(
                        plural = R.plurals.download_season_queued_some,
                        quantity = season.items.size,
                        args = listOf(added, season.items.size)
                    )
                }
            )
        }
    }

    fun dismissPrepare() {
        directJob?.cancel()
        checkJob?.cancel()
        subtitleSearch?.cancel()
        subtitleSearch = null
        _prepare.value = null
        // Cancelled before a quality was chosen: nothing of the season is added.
        batch = null
    }

    fun pause(key: String) = viewModelScope.launch { repo.pause(key) }
    fun resume(key: String) = viewModelScope.launch { repo.resume(key) }
    fun cancel(key: String) = viewModelScope.launch { repo.cancel(key) }
    fun pauseAll() = viewModelScope.launch { repo.pauseAll() }
    fun resumeAll() = viewModelScope.launch { repo.resumeAll() }
    fun delete(key: String) = viewModelScope.launch { repo.delete(key); refreshStorage() }
    fun deleteAll() = viewModelScope.launch { repo.deleteAll(); refreshStorage() }
    fun setWifiOnly(on: Boolean) = repo.setWifiOnly(on)
    fun localStream(item: DownloadEntity): StreamResult? = repo.localStream(item)
    fun posterFile(item: DownloadEntity) = repo.posterFile(item)

    private fun check(
        target: DownloadTarget,
        stream: StreamResult,
        serverId: String?,
        subtitles: List<SubtitleTrack>,
        step: SeasonStep? = null
    ) {
        checkJob?.cancel()
        _prepare.value = PrepareState.Checking(target, step)
        checkJob = viewModelScope.launch {
            val season = batch
            _prepare.value = try {
                val (kind, options) = inspect(stream)
                PrepareState.ChooseQuality(
                    target = target,
                    stream = stream,
                    serverId = serverId,
                    kind = kind,
                    options = options,
                    selected = QualityPicker.pick(options, DEFAULT_HEIGHT) ?: options.first(),
                    freeBytes = repo.freeBytes(),
                    subtitles = (subtitles + awaitOnlineSubtitles()).distinctBy { it.url },
                    // This episode and the ones still to be found.
                    episodeCount = if (season != null) season.remaining + 1 else 1
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logCheckFailure(target, e)
                if (season != null) {
                    // The quality is chosen on the next episode that can be downloaded.
                    season.notFound += target
                    findNextInBatch()
                    return@launch
                }
                if (e is UnsupportedStreamException) PrepareState.Failed(target, R.string.download_prepare_not_downloadable, e.message)
                else PrepareState.Failed(target, R.string.download_prepare_check_failed)
            }
        }
    }

    /** Looks for the next episode of the season download until one can be downloaded. */
    private fun findNextInBatch() {
        val season = batch ?: return
        if (season.next >= season.items.size) {
            // None was found: they are listed as failed, to retry later.
            batch = null
            val first = season.items.first().first
            viewModelScope.launch { repo.addToFind(season.notFound.map { it.pending(notFound = true) }, null, 0, 0) }
            _prepare.value = PrepareState.Failed(first, R.string.download_season_none_found)
            return
        }
        val (target, servers) = season.items[season.next]
        season.next++
        if (servers.isEmpty()) {
            season.notFound += target
            findNextInBatch()
            return
        }
        startSubtitleSearch(target)
        startFinding(PrepareState.Finding(target, servers, replacing = false, step = SeasonStep(season.next, season.items.size)))
    }

    /** What kind of video [stream] is and the qualities it comes in. */
    private suspend fun inspect(stream: StreamResult): Pair<DownloadKind, List<QualityOption>> {
        val probe = StreamProbe.probe(stream)
        AppLog.i("Download check: ${probe.kind}, HTTP ${probe.status}, ${probe.contentType}")
        return when (probe.kind) {
            StreamKind.HLS -> DownloadKind.HLS to HlsDownloader.inspect(stream.streamUrl, stream.headers).options
            StreamKind.MP4 -> DownloadKind.MP4 to listOf(
                QualityOption(0, 0, 0, estimatedBytes = Mp4Downloader.size(stream.streamUrl, stream.headers))
            )
            StreamKind.OTHER -> throw UnsupportedStreamException("not a video file (${probe.contentType ?: "unknown type"})")
        }
    }

    private suspend fun awaitOnlineSubtitles(): List<SubtitleTrack> {
        val online = subtitleSearch?.await().orEmpty()
        subtitleSearch = null
        return online
    }

    private fun logCheckFailure(target: DownloadTarget, e: Exception) {
        if (e is UnsupportedStreamException) AppLog.w("Cannot download ${target.key}: ${e.message}")
        else AppLog.w("Could not check ${target.key} for download", e)
    }

    private fun request(
        target: DownloadTarget,
        stream: StreamResult,
        kind: DownloadKind,
        quality: QualityOption,
        serverId: String?,
        subtitles: List<SubtitleTrack>
    ) = DownloadRequest(
        mediaId = target.mediaId,
        mediaType = target.mediaType,
        title = target.title,
        season = target.season,
        episode = target.episode,
        episodeTitle = target.episodeTitle,
        posterUrl = target.posterUrl,
        backdropUrl = target.backdropUrl,
        totalEpisodesInSeason = target.totalEpisodesInSeason,
        stream = stream,
        kind = kind,
        quality = quality,
        serverId = serverId,
        subtitles = limitSubtitles(subtitles)
    )

    /** Sinhala and English subtitles from the web, looked for while the video is being found. */
    private fun startSubtitleSearch(target: DownloadTarget) {
        subtitleSearch?.cancel()
        subtitleSearch = viewModelScope.async { searchSubtitles(target) }
    }

    private suspend fun searchSubtitles(target: DownloadTarget): List<SubtitleTrack> =
        withTimeoutOrNull(SUBTITLE_SEARCH_MS) {
            runCatching {
                val imdbId = tmdb.getImdbId(target.mediaId, target.mediaType)
                subtitleRepo.fetchSubtitles(imdbId, target.title, target.mediaType, target.season, target.episode)
            }.getOrNull()
        }.orEmpty()

    private fun DownloadTarget.pending(notFound: Boolean = false) = PendingEpisode(
        mediaId = mediaId,
        mediaType = mediaType,
        title = title,
        season = season,
        episode = episode,
        episodeTitle = episodeTitle,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        totalEpisodesInSeason = totalEpisodesInSeason,
        notFound = notFound
    )

    /** A few of each kind, not every English file the web has. */
    private fun limitSubtitles(all: List<SubtitleTrack>): List<SubtitleTrack> {
        val site = all.filter { it.label.startsWith("Site Sub") }.take(3)
        val rest = all - site.toSet()
        val sinhala = rest.filter { it.language.startsWith("si") }.take(3)
        val english = rest.filter { it.language.startsWith("en") }.take(2)
        return site + sinhala + english
    }

    private fun DownloadEntity.toTarget() = DownloadTarget(
        mediaId = mediaId,
        mediaType = mediaTypeValue,
        title = title,
        season = season,
        episode = episode,
        episodeTitle = episodeTitle,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        totalEpisodesInSeason = totalEpisodesInSeason
    )

    private companion object {
        const val DEFAULT_HEIGHT = 720
        const val SUBTITLE_SEARCH_MS = 20_000L
        const val OFFLINE_RETRY_MS = 30_000L
        const val SUBTITLES_AHEAD = 3
    }
}
