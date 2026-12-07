package com.pokerlanka.mixflix.ui.viewmodel

import android.app.Application
import android.content.res.Configuration
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pokerlanka.mixflix.core.adblock.AdBlockEngine
import com.pokerlanka.mixflix.core.database.AppDatabase
import com.pokerlanka.mixflix.core.database.WatchHistoryEntity
import com.pokerlanka.mixflix.core.database.WatchlistEntity
import com.pokerlanka.mixflix.core.model.Episode
import com.pokerlanka.mixflix.core.model.MediaDetails
import com.pokerlanka.mixflix.core.model.MediaItem
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.SearchFilters
import com.pokerlanka.mixflix.core.model.SourceProvider
import com.pokerlanka.mixflix.core.model.StreamResult
import com.pokerlanka.mixflix.core.model.SubtitleTrack
import com.pokerlanka.mixflix.core.network.SubtitleRepository
import com.pokerlanka.mixflix.core.network.TmdbRepository
import com.pokerlanka.mixflix.core.network.YtsRepository
import com.pokerlanka.mixflix.core.player.EmbedUrlBuilder
import com.pokerlanka.mixflix.core.remote.PlayOnTvRequest
import com.pokerlanka.mixflix.core.remote.PhoneRemoteClient
import com.pokerlanka.mixflix.core.remote.TvRemoteServer
import com.pokerlanka.mixflix.core.settings.AppSettingsRepository
import com.pokerlanka.mixflix.core.settings.UserSettings
import com.pokerlanka.mixflix.core.updater.MixFlixUpdater
import com.pokerlanka.mixflix.core.updater.UpdateCheckState
import com.pokerlanka.mixflix.core.util.AppLog
import coil.imageLoader
import com.pokerlanka.mixflix.core.network.NetworkModule
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.util.ErrorMessages
import com.pokerlanka.mixflix.core.util.suspendRunCatching
import kotlinx.coroutines.withTimeoutOrNull
import androidx.annotation.StringRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = true,
    @StringRes val errorRes: Int? = null,
    val heroItem: MediaItem? = null,
    val trendingMovies: List<MediaItem> = emptyList(),
    val trendingTv: List<MediaItem> = emptyList(),
    val popularMovies: List<MediaItem> = emptyList(),
    val popularTv: List<MediaItem> = emptyList(),
    val topRatedMovies: List<MediaItem> = emptyList(),
    /** Rows that failed to load while others loaded; the screen offers a retry. */
    val failedRowCount: Int = 0
)

data class DetailsUiState(
    val isLoading: Boolean = false,
    val details: MediaDetails? = null,
    val episodes: List<Episode> = emptyList(),
    val selectedSeason: Int = 1,
    @StringRes val errorRes: Int? = null,
    @StringRes val seasonErrorRes: Int? = null
)

data class PlayerSessionState(
    val active: Boolean = false,
    val mediaId: Int = 0,
    val mediaType: MediaType = MediaType.MOVIE,
    val source: SourceProvider = SourceProvider.FILMPIRE,
    val title: String = "",
    val subtitle: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val season: Int = 1,
    val episode: Int = 1,
    val totalEpisodesInSeason: Int = 1,
    val initialPositionMs: Long = 0L,
    val candidateServers: List<Pair<String, String>> = emptyList(),
    val selectedServerIndex: Int = 0,
    val isLoadingStream: Boolean = false,
    val streamResult: StreamResult? = null,
    val onlineSubtitles: List<SubtitleTrack> = emptyList(),
    val isLoadingSubtitles: Boolean = false,
    val error: String? = null
)

private const val PAIRING_TIMEOUT_MS = 10_000L
private const val TV_CHANNEL_PUBLISH_DEBOUNCE_MS = 2_000L
private const val MIN_PAGE_SIZE_FOR_PAGINATION = 15

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val isTvDevice: Boolean = (application.resources.configuration.uiMode and
        Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION

    private val repo = TmdbRepository(isTv = isTvDevice)
    private val ytsRepo = YtsRepository()
    private val subtitleRepo = SubtitleRepository(application)
    private val db = AppDatabase.getInstance(application)
    private val settingsRepo = AppSettingsRepository(application)

    val tvRemoteServer: TvRemoteServer? = if (isTvDevice) TvRemoteServer(application) else null
    val phoneRemoteClient: PhoneRemoteClient? = if (!isTvDevice) PhoneRemoteClient(application) else null

    val settings: StateFlow<UserSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())

    val watchlist: StateFlow<List<WatchlistEntity>> = db.watchlistDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val watchHistory: StateFlow<List<WatchHistoryEntity>> = db.watchHistoryDao().observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _updateState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateState: StateFlow<UpdateCheckState> = _updateState.asStateFlow()

    private val _homeState = MutableStateFlow(HomeUiState())
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFilters = MutableStateFlow(SearchFilters())
    val searchFilters: StateFlow<SearchFilters> = _searchFilters.asStateFlow()

    private val _searchResults = MutableStateFlow<List<MediaItem>>(emptyList())
    val searchResults: StateFlow<List<MediaItem>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _isLoadingMoreSearch = MutableStateFlow(false)
    val isLoadingMoreSearch: StateFlow<Boolean> = _isLoadingMoreSearch.asStateFlow()

    private val _searchErrorRes = MutableStateFlow<Int?>(null)
    val searchErrorRes: StateFlow<Int?> = _searchErrorRes.asStateFlow()

    private val _detailsState = MutableStateFlow(DetailsUiState())
    val detailsState: StateFlow<DetailsUiState> = _detailsState.asStateFlow()

    private val _playerState = MutableStateFlow(PlayerSessionState())
    val playerState: StateFlow<PlayerSessionState> = _playerState.asStateFlow()

    private var searchJob: Job? = null
    private var searchMoreJob: Job? = null
    private var currentSearchPage: Int = 1
    private var hasMoreSearchPages: Boolean = false
    private val ytsItemsById = mutableMapOf<Int, MediaItem>()
    private var homeJob: Job? = null
    private var detailsJob: Job? = null
    private var seasonJob: Job? = null

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()
    private var subtitleJob: Job? = null

    /** The session that was just closed, so the player's final position can still be saved. */
    private var lastClosedSession: PlayerSessionState? = null

    init {
        viewModelScope.launch {
            settingsRepo.settingsFlow
                .map { it.selectedSource == SourceProvider.YTS }
                .distinctUntilChanged()
                .collect {
                    loadHome()
                    if (_searchQuery.value.isNotBlank() || _searchFilters.value.isActive) {
                        runSearch(debounce = false)
                    }
                }
        }
        if (isTvDevice) {
            publishTvHomeChannels()
            tvRemoteServer?.start()
            viewModelScope.launch {
                tvRemoteServer?.playRequests?.collect { req ->
                    playOnThisDevice(
                        mediaId = req.mediaId,
                        mediaType = req.mediaType,
                        title = req.title,
                        subtitle = if (req.mediaType == MediaType.TV) {
                            application.getString(R.string.season_episode_short, req.season, req.episode)
                        } else null,
                        posterUrl = null,
                        backdropUrl = null,
                        season = req.season,
                        episode = req.episode,
                        sourceOverride = req.source,
                        resumePositionMs = req.positionMs,
                        preloadedStream = req.streamUrl?.let { url ->
                            StreamResult(streamUrl = url, headers = req.streamHeaders, sourceLabel = "Cast from Phone")
                        }
                    )
                }
            }
        } else {
            // TV discovery runs only while the Connect Device screen is open.
            // Auto-reconnect to previously paired TV on app launch
            viewModelScope.launch {
                val s = settingsRepo.settingsFlow.first()
                if (s.savedTvHost.isNotBlank() && s.savedTvPin.length == 6) {
                    phoneRemoteClient?.connectAndPair(s.savedTvHost, s.savedTvPort, s.savedTvPin)
                }
            }
        }
    }

    fun loadHome() {
        homeJob?.cancel()
        homeJob = viewModelScope.launch {
            _homeState.value = _homeState.value.copy(isLoading = true, errorRes = null)
            val startedAt = android.os.SystemClock.elapsedRealtime()
            val useYts = settings.value.selectedSource == SourceProvider.YTS
            // The five rows are independent: load them at the same time. One failed row
            // is shown as missing; the screen only shows an error if every row failed.
            val rows = coroutineScope {
                if (useYts) {
                    listOf(
                        async { suspendRunCatching { ytsRepo.getTrendingMovies() } },
                        async { suspendRunCatching { ytsRepo.getTrendingTv() } },
                        async { suspendRunCatching { ytsRepo.getPopularMovies() } },
                        async { suspendRunCatching { ytsRepo.getPopularTv() } },
                        async { suspendRunCatching { ytsRepo.getTopRatedMovies() } }
                    ).awaitAll()
                } else {
                    listOf(
                        async { suspendRunCatching { repo.getTrendingMovies() } },
                        async { suspendRunCatching { repo.getTrendingTv() } },
                        async { suspendRunCatching { repo.getPopularMovies() } },
                        async { suspendRunCatching { repo.getPopularTv() } },
                        async { suspendRunCatching { repo.getTopRatedMovies() } }
                    ).awaitAll()
                }
            }
            AppLog.i("Home rows loaded in ${android.os.SystemClock.elapsedRealtime() - startedAt} ms")
            rows.mapNotNull { it.exceptionOrNull() }.forEach { AppLog.w("Home row failed to load", it) }
            val firstError = rows.firstNotNullOfOrNull { it.exceptionOrNull() }
            if (rows.all { it.isFailure } && firstError != null) {
                Result.failure<HomeUiState>(firstError)
            } else {
                val (trendingM, trendingT, popularM, popularT) = rows.take(4).map { it.getOrDefault(emptyList()) }
                val topRatedM = rows[4].getOrDefault(emptyList())
                if (useYts) {
                    rememberYtsItems(trendingM + trendingT + popularM + popularT + topRatedM)
                }
                Result.success(
                    HomeUiState(
                        isLoading = false,
                        heroItem = trendingM.firstOrNull(),
                        trendingMovies = trendingM,
                        trendingTv = trendingT,
                        popularMovies = popularM,
                        popularTv = popularT,
                        topRatedMovies = topRatedM,
                        failedRowCount = rows.count { it.isFailure }
                    )
                )
            }.onSuccess {
                _homeState.value = it
            }.onFailure { err ->
                AppLog.e("Home screen failed to load", err)
                _homeState.value = _homeState.value.copy(
                    isLoading = false,
                    errorRes = ErrorMessages.from(err)
                )
            }
        }
    }

    /**
     * Keeps the Android TV home-screen rows up to date. Reads watch history straight from
     * the database, so Continue Watching is filled even before any screen shows it.
     */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun publishTvHomeChannels() {
        viewModelScope.launch {
            combine(
                db.watchHistoryDao().observeRecent(),
                _homeState
            ) { history, home -> history to home }
                .filter { (_, home) -> !home.isLoading }
                .debounce(TV_CHANNEL_PUBLISH_DEBOUNCE_MS)
                .collect { (history, home) ->
                    com.pokerlanka.mixflix.core.tv.TvHomeChannelsManager.publishChannels(
                        context = getApplication(),
                        continueWatching = history,
                        trendingMovies = home.trendingMovies,
                        trendingTv = home.trendingTv
                    )
                }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        runSearch(debounce = true)
    }

    fun onSearchFiltersChanged(filters: SearchFilters) {
        _searchFilters.value = filters
        runSearch(debounce = false)
    }

    /** Text search narrowed by the filters; with no text, browses by the filters alone. */
    private fun runSearch(debounce: Boolean) {
        val query = _searchQuery.value
        val filters = _searchFilters.value
        _searchErrorRes.value = null
        searchJob?.cancel()
        searchMoreJob?.cancel()
        currentSearchPage = 1
        hasMoreSearchPages = false
        _isLoadingMoreSearch.value = false
        if (query.isBlank() && !filters.isActive) {
            _searchResults.value = emptyList()
            _isSearching.value = false
            return
        }
        val useYts = settings.value.selectedSource == SourceProvider.YTS
        searchJob = viewModelScope.launch {
            if (debounce) kotlinx.coroutines.delay(350)
            _isSearching.value = true
            suspendRunCatching {
                fetchSearchPage(query, filters, page = 1, useYts = useYts)
            }
                .onSuccess { items ->
                    if (useYts) rememberYtsItems(items)
                    _searchResults.value = items
                    hasMoreSearchPages = items.size >= MIN_PAGE_SIZE_FOR_PAGINATION
                    _searchErrorRes.value = null
                }
                .onFailure { err ->
                    AppLog.w("Search failed for \"$query\" with $filters", err)
                    _searchResults.value = emptyList()
                    hasMoreSearchPages = false
                    _searchErrorRes.value = ErrorMessages.from(err)
                }
            _isSearching.value = false
        }
    }

    fun loadMoreSearchResults() {
        val query = _searchQuery.value
        val filters = _searchFilters.value
        if (_isSearching.value || _isLoadingMoreSearch.value || !hasMoreSearchPages) return
        if (query.isBlank() && !filters.isActive) return
        val useYts = settings.value.selectedSource == SourceProvider.YTS
        val nextPage = currentSearchPage + 1
        searchMoreJob?.cancel()
        searchMoreJob = viewModelScope.launch {
            _isLoadingMoreSearch.value = true
            suspendRunCatching {
                fetchSearchPage(query, filters, page = nextPage, useYts = useYts)
            }
                .onSuccess { newItems ->
                    if (useYts) rememberYtsItems(newItems)
                    val existing = _searchResults.value
                    val merged = (existing + newItems).distinctBy { "${it.mediaType}_${it.id}" }
                    if (merged.size > existing.size) {
                        _searchResults.value = merged
                        currentSearchPage = nextPage
                        hasMoreSearchPages = newItems.size >= MIN_PAGE_SIZE_FOR_PAGINATION
                    } else {
                        hasMoreSearchPages = false
                    }
                }
                .onFailure { err ->
                    AppLog.w("Load more search failed on page $nextPage", err)
                    hasMoreSearchPages = false
                }
            _isLoadingMoreSearch.value = false
        }
    }

    private suspend fun fetchSearchPage(
        query: String,
        filters: SearchFilters,
        page: Int,
        useYts: Boolean
    ): List<MediaItem> = if (useYts) {
        if (query.isBlank()) {
            ytsRepo.discover(filters, page)
        } else if (filters.category != null || filters.year != null || filters.minRating > 0 || !filters.country.isNullOrBlank()) {
            ytsRepo.search(query, filters, page)
        } else {
            coroutineScope {
                val ytsDeferred = async {
                    if (page == 1) suspendRunCatching { ytsRepo.search(query, filters, page) }.getOrDefault(emptyList())
                    else emptyList()
                }
                val tmdbDeferred = async {
                    suspendRunCatching { repo.search(query, filters, page) }.getOrDefault(emptyList())
                }
                val ytsItems = ytsDeferred.await()
                val tmdbItems = tmdbDeferred.await()
                val seenKeys = ytsItems.mapTo(HashSet()) { "${it.mediaType}_${it.title.lowercase()}_${it.releaseYear}" }
                val extraTmdb = tmdbItems.filter { "${it.mediaType}_${it.title.lowercase()}_${it.releaseYear}" !in seenKeys }
                ytsItems + extraTmdb
            }
        }
    } else {
        if (query.isBlank()) repo.discover(filters, page) else repo.search(query, filters, page)
    }

    private fun rememberYtsItems(items: List<MediaItem>) {
        items.forEach { if (it.id < 0 && it.ytsUrl != null) ytsItemsById[it.id] = it }
    }

    private suspend fun resolveTmdbIdIfNeeded(mediaId: Int, mediaType: MediaType): Int {
        if (mediaId > 0) return mediaId
        val item = ytsItemsById[mediaId] ?: return mediaId
        val ytsUrl = item.ytsUrl
        if (ytsUrl != null) {
            ytsRepo.resolveTmdbId(ytsUrl)?.let { return it }
        }
        // Fallback: look up by title on TMDB if the YTS page has no embedded TMDB ID.
        val fallback = suspendRunCatching { repo.search(item.title) }.getOrDefault(emptyList())
            .firstOrNull { it.mediaType == mediaType }
        return fallback?.id ?: mediaId
    }

    fun retrySearch() = runSearch(debounce = false)

    fun loadDetails(mediaId: Int, mediaType: MediaType) {
        // Opening another title cancels the previous load, so its late answer can't replace this one.
        detailsJob?.cancel()
        seasonJob?.cancel()
        detailsJob = viewModelScope.launch {
            _detailsState.value = DetailsUiState(isLoading = true)
            suspendRunCatching {
                val resolvedId = resolveTmdbIdIfNeeded(mediaId, mediaType)
                if (resolvedId <= 0) throw IllegalStateException("Could not resolve TMDB ID")
                val details = repo.getDetails(resolvedId, mediaType)
                val firstSeason = details.seasons.firstOrNull()?.seasonNumber ?: 1
                val episodes = if (mediaType == MediaType.TV) {
                    repo.getEpisodes(resolvedId, firstSeason)
                } else emptyList()
                DetailsUiState(
                    isLoading = false,
                    details = details,
                    episodes = episodes,
                    selectedSeason = firstSeason
                )
            }.onSuccess {
                _detailsState.value = it
            }.onFailure { err ->
                AppLog.e("Details failed to load for ${mediaType.apiPath} $mediaId", err)
                _detailsState.value = DetailsUiState(
                    isLoading = false,
                    errorRes = ErrorMessages.from(err)
                )
            }
        }
    }

    fun selectSeason(tvId: Int, seasonNumber: Int) {
        seasonJob?.cancel()
        seasonJob = viewModelScope.launch {
            val previousSeason = _detailsState.value.selectedSeason
            _detailsState.value = _detailsState.value.copy(selectedSeason = seasonNumber, seasonErrorRes = null)
            suspendRunCatching { repo.getEpisodes(tvId, seasonNumber) }
                .onSuccess { eps ->
                    _detailsState.value = _detailsState.value.copy(episodes = eps)
                }
                .onFailure { err ->
                    // Keep the season chip and the episode list in agreement.
                    AppLog.w("Season $seasonNumber of tv $tvId failed to load", err)
                    _detailsState.value = _detailsState.value.copy(
                        selectedSeason = previousSeason,
                        seasonErrorRes = ErrorMessages.from(err)
                    )
                }
        }
    }

    fun isInWatchlist(mediaId: Int, mediaType: MediaType) =
        db.watchlistDao().observeIsSaved("${mediaType.apiPath}_$mediaId")

    fun toggleWatchlist(details: MediaDetails) {
        viewModelScope.launch {
            val key = "${details.mediaType.apiPath}_${details.id}"
            val exists = watchlist.value.any { it.key == key }
            suspendRunCatching {
                if (exists) {
                    db.watchlistDao().deleteByKey(key)
                } else {
                    db.watchlistDao().insert(
                        WatchlistEntity(
                            key = key,
                            mediaId = details.id,
                            mediaType = details.mediaType.apiPath,
                            title = details.title,
                            posterUrl = details.posterUrl,
                            backdropUrl = details.backdropUrl,
                            rating = details.rating,
                            releaseYear = details.releaseYear
                        )
                    )
                }
            }.onFailure { AppLog.e("Could not update the watchlist for $key", it) }
        }
    }

    fun playOnThisDevice(
        mediaId: Int,
        mediaType: MediaType,
        title: String,
        subtitle: String?,
        posterUrl: String?,
        backdropUrl: String?,
        season: Int = 1,
        episode: Int = 1,
        totalEpisodesInSeason: Int = 1,
        sourceOverride: SourceProvider? = null,
        resumePositionMs: Long? = null,
        preloadedStream: StreamResult? = null
    ) {
        subtitleJob?.cancel()
        lastClosedSession = null
        viewModelScope.launch {
            val resolvedId = resolveTmdbIdIfNeeded(mediaId, mediaType)
            val savedPos = resumePositionMs ?: run {
                val history = db.watchHistoryDao().getByKey("${mediaType.apiPath}_$resolvedId")
                if (history != null && (mediaType == MediaType.MOVIE ||
                        (history.seasonNumber == season && history.episodeNumber == episode))) {
                    history.positionMs
                } else 0L
            }

            val currentSettings = settings.value
            val effectiveSource = sourceOverride ?: currentSettings.selectedSource

            val candidates = EmbedUrlBuilder.buildCandidateUrls(
                mediaId = resolvedId,
                mediaType = mediaType,
                season = season,
                episode = episode,
                source = effectiveSource,
                preferredLabel = currentSettings.lastGoodServers[effectiveSource.name]
            )

            _playerState.value = PlayerSessionState(
                active = true,
                mediaId = resolvedId,
                mediaType = mediaType,
                source = effectiveSource,
                title = title,
                subtitle = subtitle,
                posterUrl = posterUrl,
                backdropUrl = backdropUrl,
                season = season,
                episode = episode,
                totalEpisodesInSeason = totalEpisodesInSeason,
                initialPositionMs = savedPos,
                candidateServers = candidates,
                selectedServerIndex = 0,
                isLoadingStream = preloadedStream == null,
                streamResult = preloadedStream,
                isLoadingSubtitles = true
            )

            tvRemoteServer?.broadcastStatus(title, true)

            // Fetch online Sinhala & English subtitles while the stream is being found.
            subtitleJob?.cancel()
            subtitleJob = viewModelScope.launch {
                val startedAt = android.os.SystemClock.elapsedRealtime()
                val imdbId = repo.getImdbId(mediaId, mediaType)
                val subs = subtitleRepo.fetchSubtitles(imdbId, title, mediaType, season, episode)
                AppLog.i("Found ${subs.size} online subtitles in ${android.os.SystemClock.elapsedRealtime() - startedAt} ms")
                val current = _playerState.value
                if (current.active && current.mediaId == mediaId &&
                    current.season == season && current.episode == episode
                ) {
                    _playerState.value = current.copy(onlineSubtitles = subs, isLoadingSubtitles = false)
                }
            }
        }
    }

    fun onStreamExtracted(result: StreamResult) {
        val p = _playerState.value
        _playerState.value = p.copy(
            isLoadingStream = false,
            streamResult = result,
            error = null
        )
        p.candidateServers.getOrNull(p.selectedServerIndex)?.first?.let { label ->
            viewModelScope.launch { settingsRepo.setLastGoodServer(p.source, label) }
        }
    }

    fun switchPlayerServer(index: Int, resumePositionMs: Long) {
        val p = _playerState.value
        if (index !in p.candidateServers.indices) return
        _playerState.value = p.copy(
            selectedServerIndex = index,
            initialPositionMs = resumePositionMs,
            streamResult = null,
            isLoadingStream = true,
            error = null
        )
    }

    fun sendToPairedTv(
        mediaId: Int,
        mediaType: MediaType,
        title: String,
        season: Int = 1,
        episode: Int = 1
    ): Boolean {
        val client = phoneRemoteClient ?: return false
        val currentSettings = settings.value
        return client.sendPlayToTv(
            PlayOnTvRequest(
                mediaId = mediaId,
                mediaType = mediaType,
                title = title,
                season = season,
                episode = episode,
                source = currentSettings.selectedSource
            )
        )
    }

    fun retryPlayer() {
        val p = _playerState.value
        playOnThisDevice(
            mediaId = p.mediaId,
            mediaType = p.mediaType,
            title = p.title,
            subtitle = p.subtitle,
            posterUrl = p.posterUrl,
            backdropUrl = p.backdropUrl,
            season = p.season,
            episode = p.episode,
            totalEpisodesInSeason = p.totalEpisodesInSeason,
            resumePositionMs = p.initialPositionMs
        )
    }

    fun playNextEpisode() {
        val p = _playerState.value
        val nextEp = p.episode + 1
        playOnThisDevice(
            mediaId = p.mediaId,
            mediaType = MediaType.TV,
            title = p.title,
            subtitle = getApplication<Application>().getString(R.string.season_episode_short, p.season, nextEp),
            posterUrl = p.posterUrl,
            backdropUrl = p.backdropUrl,
            season = p.season,
            episode = nextEp,
            totalEpisodesInSeason = p.totalEpisodesInSeason,
            resumePositionMs = 0L
        )
    }

    fun saveProgress(positionMs: Long, durationMs: Long) {
        val p = _playerState.value.takeIf { it.active } ?: lastClosedSession ?: return
        if (p.mediaId <= 0 || durationMs <= 0L) return
        viewModelScope.launch {
            suspendRunCatching {
                db.watchHistoryDao().upsert(
                    WatchHistoryEntity(
                        key = "${p.mediaType.apiPath}_${p.mediaId}",
                        mediaId = p.mediaId,
                        mediaType = p.mediaType.apiPath,
                        title = p.title,
                        posterUrl = p.posterUrl,
                        backdropUrl = p.backdropUrl,
                        seasonNumber = p.season,
                        episodeNumber = p.episode,
                        episodeTitle = p.subtitle,
                        positionMs = positionMs,
                        durationMs = durationMs
                    )
                )
            }.onFailure { AppLog.w("Could not save progress for ${p.mediaType.apiPath} ${p.mediaId}", it) }
        }
    }

    fun closePlayer() {
        subtitleJob?.cancel()
        _playerState.value.takeIf { it.active }?.let { lastClosedSession = it }
        _playerState.value = PlayerSessionState(active = false)
        tvRemoteServer?.broadcastStatus(null, false)
    }

    // Settings actions
    fun setSource(provider: SourceProvider) = viewModelScope.launch {
        settingsRepo.setSource(provider)
    }
    fun setDefaultQuality(height: Int) = viewModelScope.launch { settingsRepo.setDefaultQuality(height) }
    fun setDefaultSubtitleLang(lang: String) = viewModelScope.launch { settingsRepo.setDefaultSubtitleLang(lang) }
    fun castActivePlayerToTv(currentPositionMs: Long): Boolean {
        val client = phoneRemoteClient ?: return false
        val p = _playerState.value
        val currentSettings = settings.value
        return client.sendPlayToTv(
            PlayOnTvRequest(
                mediaId = p.mediaId,
                mediaType = p.mediaType,
                title = p.title,
                season = p.season,
                episode = p.episode,
                source = currentSettings.selectedSource,
                positionMs = currentPositionMs,
                streamUrl = p.streamResult?.streamUrl,
                streamHeaders = p.streamResult?.headers ?: emptyMap()
            )
        )
    }

    fun setPipEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setPipEnabled(enabled) }
    fun setStreamTimeoutSeconds(seconds: Int) = viewModelScope.launch { settingsRepo.setStreamTimeoutSeconds(seconds) }
    fun disconnectTvClients() { tvRemoteServer?.disconnectAll() }

    fun pairWithTv(host: String, port: Int, pin: String) {
        val client = phoneRemoteClient ?: return
        client.connectAndPair(host, port, pin)
        viewModelScope.launch {
            // Save the TV only once it has accepted the PIN, however long that takes.
            val tvName = withTimeoutOrNull(PAIRING_TIMEOUT_MS) {
                client.pairedTvName.first { !it.isNullOrBlank() }
            }
            if (tvName != null) {
                settingsRepo.savePairedTv(host, port, pin, tvName)
            } else {
                AppLog.w("Pairing with $host:$port did not finish within ${PAIRING_TIMEOUT_MS / 1000}s")
            }
        }
    }

    fun disconnectFromTv() {
        phoneRemoteClient?.disconnect()
        viewModelScope.launch { settingsRepo.clearPairedTv() }
    }
    fun clearHistory() = viewModelScope.launch { db.watchHistoryDao().clearAll() }
    fun removeFromHistory(key: String) = viewModelScope.launch { db.watchHistoryDao().deleteByKey(key) }

    /** Recalculates [cacheSizeBytes] off the main thread. */
    fun refreshCacheSize() {
        viewModelScope.launch {
            _cacheSizeBytes.value = withContext(Dispatchers.IO) {
                val app = getApplication<Application>()
                listOf(app.cacheDir, app.codeCacheDir).sumOf { dir ->
                    if (dir.exists()) dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L
                }
            }
        }
    }

    fun clearAppCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val app = getApplication<Application>()
                // Caches that are open are cleared through their owners; the rest is deleted.
                val imageLoader = app.imageLoader
                imageLoader.memoryCache?.clear()
                imageLoader.diskCache?.clear()
                NetworkModule.clearHttpCache()
                val keep = setOfNotNull(imageLoader.diskCache?.directory?.toFile(), java.io.File(app.cacheDir, "http_tmdb"))
                app.cacheDir.listFiles()
                    ?.filter { it !in keep }
                    ?.forEach { runCatching { it.deleteRecursively() } }
            }
            refreshCacheSize()
        }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            _updateState.value = UpdateCheckState.Checking
            _updateState.value = MixFlixUpdater.checkForUpdates()
        }
    }

    override fun onCleared() {
        super.onCleared()
        tvRemoteServer?.stop()
        phoneRemoteClient?.stopDiscovery()
        phoneRemoteClient?.disconnect()
    }
}
