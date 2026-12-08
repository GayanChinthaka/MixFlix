package com.pokerlanka.mixflix.ui.viewmodel

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.download.DownloadEntity
import com.pokerlanka.mixflix.core.download.DownloadKeys
import com.pokerlanka.mixflix.core.download.DownloadKind
import com.pokerlanka.mixflix.core.download.DownloadRepository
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
import com.pokerlanka.mixflix.core.player.StreamKind
import com.pokerlanka.mixflix.core.player.StreamProbe
import com.pokerlanka.mixflix.core.servers.PlayerServer
import com.pokerlanka.mixflix.core.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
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

/** The steps before a download is queued, each shown as a dialog. */
sealed interface PrepareState {
    val target: DownloadTarget

    /** Hidden pages look for the video on [servers], as the player does. */
    data class Finding(override val target: DownloadTarget, val servers: List<PlayerServer>, val replacing: Boolean) : PrepareState

    data class Checking(override val target: DownloadTarget) : PrepareState

    data class ChooseQuality(
        override val target: DownloadTarget,
        val stream: StreamResult,
        val serverId: String?,
        val kind: DownloadKind,
        val options: List<QualityOption>,
        val selected: QualityOption,
        val freeBytes: Long,
        val subtitles: List<SubtitleTrack>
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

    /** Short messages to show as a toast (string resources). */
    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val messages: SharedFlow<Int> = _messages.asSharedFlow()

    private var subtitleSearch: Deferred<List<SubtitleTrack>>? = null
    private var checkJob: Job? = null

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
        _prepare.value = PrepareState.Finding(target, servers, replacing = false)
    }

    /** From Downloads: the video's link expired. Find it again, the last server first, and go on. */
    fun findAgain(item: DownloadEntity, servers: List<PlayerServer>) {
        val target = item.toTarget()
        if (servers.isEmpty()) {
            _prepare.value = PrepareState.Failed(target, R.string.download_prepare_not_found)
            return
        }
        _prepare.value = PrepareState.Finding(target, servers.sortedByDescending { it.id == item.serverId }, replacing = true)
    }

    /** From the player: the video is already found. */
    fun downloadFromPlayer(target: DownloadTarget, stream: StreamResult, serverId: String?, subtitles: List<SubtitleTrack>) {
        check(target, stream, serverId, subtitles)
    }

    fun onStreamFound(stream: StreamResult, serverId: String?) {
        val state = _prepare.value as? PrepareState.Finding ?: return
        if (state.replacing) {
            _prepare.value = null
            viewModelScope.launch {
                repo.replaceSource(state.target.key, stream, serverId)
                _messages.tryEmit(R.string.download_prepare_found_again)
            }
            return
        }
        check(state.target, stream, serverId, stream.subtitles)
    }

    fun onFindFailed() {
        val state = _prepare.value as? PrepareState.Finding ?: return
        _prepare.value = PrepareState.Failed(state.target, R.string.download_prepare_not_found)
    }

    fun selectQuality(option: QualityOption) {
        val state = _prepare.value as? PrepareState.ChooseQuality ?: return
        _prepare.value = state.copy(selected = option)
    }

    fun confirm() {
        val s = _prepare.value as? PrepareState.ChooseQuality ?: return
        _prepare.value = null
        viewModelScope.launch {
            repo.enqueue(
                DownloadRequest(
                    mediaId = s.target.mediaId,
                    mediaType = s.target.mediaType,
                    title = s.target.title,
                    season = s.target.season,
                    episode = s.target.episode,
                    episodeTitle = s.target.episodeTitle,
                    posterUrl = s.target.posterUrl,
                    backdropUrl = s.target.backdropUrl,
                    totalEpisodesInSeason = s.target.totalEpisodesInSeason,
                    stream = s.stream,
                    kind = s.kind,
                    quality = s.selected,
                    serverId = s.serverId,
                    subtitles = limitSubtitles(s.subtitles)
                )
            )
            _messages.tryEmit(R.string.download_queued_toast)
        }
    }

    fun dismissPrepare() {
        checkJob?.cancel()
        subtitleSearch?.cancel()
        subtitleSearch = null
        _prepare.value = null
    }

    fun pause(key: String) = viewModelScope.launch { repo.pause(key) }
    fun resume(key: String) = viewModelScope.launch { repo.resume(key) }
    fun delete(key: String) = viewModelScope.launch { repo.delete(key); refreshStorage() }
    fun deleteAll() = viewModelScope.launch { repo.deleteAll(); refreshStorage() }
    fun setWifiOnly(on: Boolean) = repo.setWifiOnly(on)
    fun localStream(item: DownloadEntity): StreamResult? = repo.localStream(item)
    fun posterFile(item: DownloadEntity) = repo.posterFile(item)

    private fun check(target: DownloadTarget, stream: StreamResult, serverId: String?, subtitles: List<SubtitleTrack>) {
        checkJob?.cancel()
        _prepare.value = PrepareState.Checking(target)
        checkJob = viewModelScope.launch {
            _prepare.value = try {
                val probe = StreamProbe.probe(stream)
                AppLog.i("Download check: ${probe.kind}, HTTP ${probe.status}, ${probe.contentType}")
                val (kind, options) = when (probe.kind) {
                    StreamKind.HLS -> DownloadKind.HLS to HlsDownloader.inspect(stream.streamUrl, stream.headers).options
                    StreamKind.MP4 -> DownloadKind.MP4 to listOf(
                        QualityOption(0, 0, 0, estimatedBytes = Mp4Downloader.size(stream.streamUrl, stream.headers))
                    )
                    StreamKind.OTHER -> throw UnsupportedStreamException("not a video file (${probe.contentType ?: "unknown type"})")
                }
                val online = subtitleSearch?.await().orEmpty()
                subtitleSearch = null
                PrepareState.ChooseQuality(
                    target = target,
                    stream = stream,
                    serverId = serverId,
                    kind = kind,
                    options = options,
                    selected = QualityPicker.pick(options, DEFAULT_HEIGHT) ?: options.first(),
                    freeBytes = repo.freeBytes(),
                    subtitles = (subtitles + online).distinctBy { it.url }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: UnsupportedStreamException) {
                AppLog.w("Cannot download ${target.key}: ${e.message}")
                PrepareState.Failed(target, R.string.download_prepare_not_downloadable, e.message)
            } catch (e: Exception) {
                AppLog.w("Could not check ${target.key} for download", e)
                PrepareState.Failed(target, R.string.download_prepare_check_failed)
            }
        }
    }

    /** Sinhala and English subtitles from the web, looked for while the video is being found. */
    private fun startSubtitleSearch(target: DownloadTarget) {
        subtitleSearch?.cancel()
        subtitleSearch = viewModelScope.async {
            withTimeoutOrNull(SUBTITLE_SEARCH_MS) {
                runCatching {
                    val imdbId = tmdb.getImdbId(target.mediaId, target.mediaType)
                    subtitleRepo.fetchSubtitles(imdbId, target.title, target.mediaType, target.season, target.episode)
                }.getOrNull()
            }.orEmpty()
        }
    }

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
    }
}
