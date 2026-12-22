package com.pokerlanka.mixflix.ui.viewmodel

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.Intent
import android.content.res.Configuration
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pokerlanka.mixflix.core.adblock.AdBlockEngine
import com.pokerlanka.mixflix.core.account.AccountRepository
import com.pokerlanka.mixflix.core.account.ActiveSession
import com.pokerlanka.mixflix.core.account.GUEST_PROFILE_ID
import com.pokerlanka.mixflix.core.account.LibraryRepository
import com.pokerlanka.mixflix.core.account.MyListBackup
import com.pokerlanka.mixflix.core.account.MyListFileException
import com.pokerlanka.mixflix.core.account.SecretCheck
import com.pokerlanka.mixflix.core.database.AccountEntity
import com.pokerlanka.mixflix.core.database.ProfileEntity
import com.pokerlanka.mixflix.core.database.WatchHistoryEntity
import com.pokerlanka.mixflix.core.database.WatchedEntity
import com.pokerlanka.mixflix.core.database.WatchlistEntity
import com.pokerlanka.mixflix.core.remote.RemoteSignInResult
import com.pokerlanka.mixflix.core.sync.ConnectOutcome
import com.pokerlanka.mixflix.core.sync.GoogleSignInHelper
import com.pokerlanka.mixflix.core.sync.SyncException
import com.pokerlanka.mixflix.core.sync.SyncManager
import com.pokerlanka.mixflix.core.sync.SyncStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlin.coroutines.cancellation.CancellationException
import com.pokerlanka.mixflix.core.model.Episode
import com.pokerlanka.mixflix.core.model.MediaDetails
import com.pokerlanka.mixflix.core.model.MediaItem
import com.pokerlanka.mixflix.core.model.MediaPage
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.SearchFilters
import com.pokerlanka.mixflix.core.model.StreamResult
import com.pokerlanka.mixflix.core.model.SubtitleTrack
import com.pokerlanka.mixflix.core.network.SubtitleRepository
import com.pokerlanka.mixflix.core.network.TmdbRepository
import com.pokerlanka.mixflix.core.player.TimeoutAction
import com.pokerlanka.mixflix.core.servers.PlayerServer
import com.pokerlanka.mixflix.core.servers.ServerList
import com.pokerlanka.mixflix.core.servers.ServerMode
import com.pokerlanka.mixflix.core.servers.ServerRanker
import com.pokerlanka.mixflix.core.player.StreamSource
import com.pokerlanka.mixflix.core.download.DownloadEntity
import com.pokerlanka.mixflix.core.download.DownloadKeys
import com.pokerlanka.mixflix.core.download.DownloadLanServer
import com.pokerlanka.mixflix.core.download.DownloadRepository
import com.pokerlanka.mixflix.core.download.LanShare
import com.pokerlanka.mixflix.core.download.WatchOnTvService
import com.pokerlanka.mixflix.core.servers.ServerRepository
import com.pokerlanka.mixflix.core.servers.ServerStats
import com.pokerlanka.mixflix.core.remote.PlayOnTvRequest
import com.pokerlanka.mixflix.core.remote.PhoneRemoteClient
import com.pokerlanka.mixflix.core.remote.SavedTv
import com.pokerlanka.mixflix.core.remote.TvRemoteServer
import com.pokerlanka.mixflix.core.settings.AppSettingsRepository
import com.pokerlanka.mixflix.core.settings.ThemeMode
import com.pokerlanka.mixflix.core.settings.UserSettings
import com.pokerlanka.mixflix.core.updater.MixFlixUpdater
import com.pokerlanka.mixflix.core.updater.UpdateCheckState
import com.pokerlanka.mixflix.core.util.AppLog
import coil.imageLoader
import com.pokerlanka.mixflix.core.network.NetworkModule
import com.pokerlanka.mixflix.MainActivity
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.util.ErrorMessages
import com.pokerlanka.mixflix.core.util.suspendRunCatching
import androidx.annotation.StringRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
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
    val title: String = "",
    val subtitle: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val season: Int = 1,
    val episode: Int = 1,
    val totalEpisodesInSeason: Int = 1,
    val initialPositionMs: Long = 0L,
    /** The servers to try, best first (see [ServerRanker]). */
    val candidateServers: List<PlayerServer> = emptyList(),
    /** The server that found the video, or the one to load first. */
    val selectedServerIndex: Int = 0,
    val isLoadingStream: Boolean = false,
    val streamResult: StreamResult? = null,
    val onlineSubtitles: List<SubtitleTrack> = emptyList(),
    val isLoadingSubtitles: Boolean = false,
    val error: String? = null,
    /** Whose Continue Watching this playback is saved to: a profile, or Guest. */
    val profileId: String = GUEST_PROFILE_ID,
    /** Where [streamResult] comes from. A server switch makes it [StreamSource.ONLINE]. */
    val source: StreamSource = StreamSource.ONLINE,
    /** The phone's or the download's video this session opened with, so Retry opens it again. */
    val localStream: StreamResult? = null
)

private const val TV_CHANNEL_PUBLISH_DEBOUNCE_MS = 2_000L
private const val SEARCH_DEBOUNCE_MS = 350L

/** A My List file of thousands of titles is well under this. */
private const val MY_LIST_MAX_BYTES = 5 * 1024 * 1024

/** How long the TV waits for MixFlix to come to the front for a phone's video. */
private const val SHOW_PHONE_VIDEO_WAIT_MS = 3_000L

/** Pages that add nothing new after filtering, in a row, before paging stops. */
private const val MAX_EMPTY_LOADS_IN_ROW = 3

/** After the account PIN is given, account and profile changes stay open this long. */
private const val ACCOUNT_UNLOCK_MS = 5 * 60 * 1000L

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    val isTvDevice: Boolean = (application.resources.configuration.uiMode and
        Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION

    private val repo = TmdbRepository(isTv = isTvDevice)
    private val subtitleRepo = SubtitleRepository(application)
    private val serverRepo = ServerRepository(application)
    private val settingsRepo = AppSettingsRepository(application)
    private val accountRepo = AccountRepository(application)
    private val library = LibraryRepository(application)
    private val downloadRepo = DownloadRepository.get(application)
    private val sync = SyncManager.get(application)
    private val googleSignIn = GoogleSignInHelper(application)

    val tvRemoteServer: TvRemoteServer? = if (isTvDevice) TvRemoteServer(application) else null
    val phoneRemoteClient: PhoneRemoteClient? = if (!isTvDevice) PhoneRemoteClient(application) else null

    val settings: StateFlow<UserSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())

    val account: StateFlow<AccountEntity?> = accountRepo.account
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val profiles: StateFlow<List<ProfileEntity>> = accountRepo.profiles
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _session = MutableStateFlow<ActiveSession>(ActiveSession.Guest)

    /** Who is using the app: Guest (where it starts) or a profile. */
    val session: StateFlow<ActiveSession> = _session.asStateFlow()

    private val _profilePickerOpen = MutableStateFlow(false)

    /** "Who's watching?" is open over the app. */
    val profilePickerOpen: StateFlow<Boolean> = _profilePickerOpen.asStateFlow()

    /** The id the open lists are saved under: the profile's, or Guest's. */
    private val activeProfileId: StateFlow<String> = _session
        .map { it.listId }
        .stateIn(viewModelScope, SharingStarted.Eagerly, GUEST_PROFILE_ID)

    /** The profile in use; null for Guest. */
    val activeProfile: StateFlow<ProfileEntity?> = combine(_session, accountRepo.profiles) { session, profiles ->
        (session as? ActiveSession.Member)?.let { member -> profiles.firstOrNull { it.id == member.profileId } }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val syncStatus: StateFlow<SyncStatus> = sync.status

    /** False when this build has no Google set-up (google-services.json). */
    val isGoogleSignInAvailable: Boolean get() = googleSignIn.isAvailable

    /** Messages that come from outside a button press, such as a phone signing this TV in. */
    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val notices: SharedFlow<String> = _notices.asSharedFlow()

    /** The paired TV's answer after this phone asked it to sign in to Google. */
    val tvSignInResults: Flow<RemoteSignInResult> = phoneRemoteClient?.signInResults ?: emptyFlow()

    val watchlist: StateFlow<List<WatchlistEntity>> = activeProfileId
        .flatMapLatest { id -> library.watchlist(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val watched: StateFlow<List<WatchedEntity>> = activeProfileId
        .flatMapLatest { id -> library.watched(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val watchHistory: StateFlow<List<WatchHistoryEntity>> = activeProfileId
        .flatMapLatest { id -> library.history(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Continue Watching for the Android TV home row: the profile in use, or Guest's. A
     * profile with a PIN shows Guest's instead, so the row doesn't show what the PIN hides.
     */
    private val tvRowProfileId: Flow<String> =
        combine(_session, accountRepo.profiles) { session, profiles ->
            val member = (session as? ActiveSession.Member)?.profileId
            profiles.firstOrNull { it.id == member && it.pinHash == null }?.id ?: GUEST_PROFILE_ID
        }.distinctUntilChanged()

    private val tvRowHistory: Flow<List<WatchHistoryEntity>> = tvRowProfileId.flatMapLatest { id -> library.history(id) }

    /** What that same profile marked as watched, left out of the Android TV home rows. */
    private val tvRowWatched: Flow<Set<String>> =
        tvRowProfileId.flatMapLatest { id -> library.watched(id) }.map { list -> list.map { it.key }.toSet() }

    /** Keys ("movie_603") of the titles the profile in use marked as watched. */
    private val watchedKeys: Flow<Set<String>> =
        activeProfileId.flatMapLatest { id -> library.watched(id) }.map { list -> list.map { it.key }.toSet() }

    /** Continue Watching on Home: the watch history without the titles marked as watched. */
    val continueWatching: StateFlow<List<WatchHistoryEntity>> =
        combine(watchHistory, watchedKeys) { history, watched -> WatchedFilter.history(history, watched) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var accountUnlockedUntil = 0L

    private val _updateState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateState: StateFlow<UpdateCheckState> = _updateState.asStateFlow()

    private val _homeState = MutableStateFlow(HomeUiState())

    /** The Home rows, without the titles marked as watched. Search still finds those. */
    val homeState: StateFlow<HomeUiState> = combine(_homeState, watchedKeys) { home, watched -> WatchedFilter.home(home, watched) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, HomeUiState())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFilters = MutableStateFlow(SearchFilters())
    val searchFilters: StateFlow<SearchFilters> = _searchFilters.asStateFlow()

    /** The servers the player may use, from servers.json. */
    val serverList: StateFlow<ServerList> = serverRepo.list

    /** What each server did on this device, by server id. */
    val serverStats: StateFlow<Map<String, ServerStats>> = serverRepo.stats

    private val _searchResults = MutableStateFlow<List<MediaItem>>(emptyList())
    val searchResults: StateFlow<List<MediaItem>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _isLoadingMoreSearch = MutableStateFlow(false)
    val isLoadingMoreSearch: StateFlow<Boolean> = _isLoadingMoreSearch.asStateFlow()

    /** The next page failed to load; it waits for the viewer to retry. */
    private val _loadMoreFailed = MutableStateFlow(false)
    val loadMoreFailed: StateFlow<Boolean> = _loadMoreFailed.asStateFlow()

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
    private var emptyLoadsInRow: Int = 0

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
            // The open profile was deleted, here or on another device: back to Guest.
            combine(_session, accountRepo.profiles) { s, p -> s to p }.collect { (session, profiles) ->
                if (session is ActiveSession.Member && profiles.none { it.id == session.profileId }) selectGuest()
            }
        }
        viewModelScope.launch {
            // Quietly look for a new release once per start; the Updater page shows the result.
            if (settingsRepo.settingsFlow.first().autoCheckUpdates) checkForUpdates()
        }
        loadHome()
        viewModelScope.launch { fillMissingPosters() }
        // Servers move often: pick up a newer list from GitHub, at most every few hours.
        viewModelScope.launch { serverRepo.refresh() }
        if (isTvDevice) {
            publishTvHomeChannels()
            tvRemoteServer?.onGoogleSignIn = { token -> signInFromPhone(token) }
            tvRemoteServer?.start()
            viewModelScope.launch {
                tvRemoteServer?.playRequests?.collect { req ->
                    // Save progress to the phone's profile (or Guest) when this TV has it too
                    // (they sync); else to whoever is using the TV. The TV's screens stay as they are.
                    val phoneProfile = req.profileId?.takeIf { id ->
                        id == GUEST_PROFILE_ID || profiles.value.any { it.id == id }
                    }
                    playOnThisDevice(
                        mediaId = req.mediaId,
                        mediaType = req.mediaType,
                        title = req.title,
                        subtitle = if (req.mediaType == MediaType.TV) {
                            application.getString(R.string.season_episode_short, req.season, req.episode)
                        } else null,
                        posterUrl = req.posterUrl,
                        backdropUrl = req.backdropUrl,
                        season = req.season,
                        episode = req.episode,
                        resumePositionMs = req.positionMs,
                        preloadedStream = req.streamUrl?.let { url ->
                            StreamResult(
                                streamUrl = url,
                                headers = req.streamHeaders,
                                subtitles = req.subtitles,
                                sourceLabel = "Cast from Phone"
                            )
                        },
                        source = StreamSource.PHONE,
                        profileId = phoneProfile ?: activeProfileId.value
                    )
                    showPhoneVideo()
                }
            }
        } else {
            downloadRepo.onAppStart()
            // The TV says why it stopped a video, such as MixFlix not being open on it.
            viewModelScope.launch {
                phoneRemoteClient?.tvNotices?.collect { _notices.tryEmit(it) }
            }
            // The TV closed the video (or this phone disconnected): stop sending downloads to it.
            viewModelScope.launch {
                var before: String? = null
                phoneRemoteClient?.tvNowPlaying?.collect { now ->
                    if (before != null && now == null && DownloadLanServer.get(application).isRunning) {
                        AppLog.i("The TV closed the video; this phone stops sending it")
                        WatchOnTvService.stop(application)
                    }
                    before = now
                }
            }
            // TV discovery runs only while the Connect Device screen is open.
            // The saved TV: the client stays connected to it while the app is open.
            viewModelScope.launch {
                settingsRepo.settingsFlow
                    .map { s ->
                        if (s.savedTvHost.isNotBlank() && s.savedTvPin.length == 6) {
                            SavedTv(s.savedTvHost, s.savedTvPort, s.savedTvPin, s.savedTvName, s.savedTvId.ifBlank { null })
                        } else null
                    }
                    .distinctUntilChanged()
                    .collect { phoneRemoteClient?.setSavedTv(it) }
            }
            // A TV accepted the PIN: save it, or its new address. However long it took to answer.
            viewModelScope.launch {
                phoneRemoteClient?.paired?.collect { tv ->
                    val s = settingsRepo.settingsFlow.first()
                    val unchanged = s.savedTvHost == tv.host && s.savedTvPort == tv.port && s.savedTvPin == tv.pin &&
                        s.savedTvName == tv.name && s.savedTvId == tv.tvId.orEmpty()
                    if (!unchanged) {
                        AppLog.i("Saved the TV ${tv.name} at ${tv.host}:${tv.port}")
                        settingsRepo.savePairedTv(tv.host, tv.port, tv.pin, tv.name, tv.tvId)
                    }
                }
            }
        }
    }

    fun loadHome() {
        homeJob?.cancel()
        homeJob = viewModelScope.launch {
            _homeState.value = _homeState.value.copy(isLoading = true, errorRes = null)
            val startedAt = android.os.SystemClock.elapsedRealtime()
            val rows = loadTmdbHomeRows()
            AppLog.i("Home rows loaded in ${android.os.SystemClock.elapsedRealtime() - startedAt} ms")
            rows.mapNotNull { it.exceptionOrNull() }.forEach { AppLog.w("Home row failed to load", it) }
            val firstError = rows.firstNotNullOfOrNull { it.exceptionOrNull() }
            if (rows.all { it.isFailure } && firstError != null) {
                Result.failure<HomeUiState>(firstError)
            } else {
                val (trendingM, trendingT, popularM, popularT) = rows.take(4).map { it.getOrDefault(emptyList()) }
                val topRatedM = rows[4].getOrDefault(emptyList())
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

    // The five Home rows are independent: load them at the same time. One failed row
    // is shown as missing; the screen only shows an error if every row failed.
    private suspend fun loadTmdbHomeRows(): List<Result<List<MediaItem>>> = coroutineScope {
        listOf(
            async { suspendRunCatching { repo.getTrendingMovies() } },
            async { suspendRunCatching { repo.getTrendingTv() } },
            async { suspendRunCatching { repo.getPopularMovies() } },
            async { suspendRunCatching { repo.getPopularTv() } },
            async { suspendRunCatching { repo.getTopRatedMovies() } }
        ).awaitAll()
    }

    /**
     * Keeps the Android TV home-screen rows up to date. Reads watch history straight from
     * the database, so Continue Watching is filled even before any screen shows it.
     */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun publishTvHomeChannels() {
        viewModelScope.launch {
            combine(
                tvRowHistory,
                _homeState,
                tvRowWatched
            ) { history, home, watched -> WatchedFilter.history(history, watched) to WatchedFilter.home(home, watched) }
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
        // Tapping the chip that is already chosen changes nothing; don't search again.
        if (filters == _searchFilters.value) return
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
        emptyLoadsInRow = 0
        _isLoadingMoreSearch.value = false
        _loadMoreFailed.value = false
        if (query.isBlank() && !filters.isActive) {
            _searchResults.value = emptyList()
            _isSearching.value = false
            return
        }
        searchJob = viewModelScope.launch {
            if (debounce) kotlinx.coroutines.delay(SEARCH_DEBOUNCE_MS)
            _isSearching.value = true
            suspendRunCatching {
                fetchSearchPage(query, filters, page = 1)
            }
                .onSuccess { result ->
                    _searchResults.value = result.items
                    hasMoreSearchPages = result.hasMore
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
        if (_isSearching.value || _isLoadingMoreSearch.value || _loadMoreFailed.value || !hasMoreSearchPages) return
        if (query.isBlank() && !filters.isActive) return
        val nextPage = currentSearchPage + 1
        val existing = _searchResults.value
        searchMoreJob?.cancel()
        searchMoreJob = viewModelScope.launch {
            _isLoadingMoreSearch.value = true
            suspendRunCatching {
                fetchSearchPage(query, filters, page = nextPage)
            }
                .onSuccess { result ->
                    val merged = (existing + result.items).distinctBy { "${it.mediaType}_${it.id}" }
                    _searchResults.value = merged
                    currentSearchPage = nextPage
                    // After filtering, a page can add nothing new. The screen then asks for the
                    // next one by itself; stop if that keeps happening.
                    emptyLoadsInRow = if (merged.size > existing.size) 0 else emptyLoadsInRow + 1
                    hasMoreSearchPages = result.hasMore && emptyLoadsInRow < MAX_EMPTY_LOADS_IN_ROW
                }
                .onFailure { err ->
                    AppLog.w("Load more search failed on page $nextPage", err)
                    _loadMoreFailed.value = true
                }
            _isLoadingMoreSearch.value = false
        }
    }

    fun retryLoadMore() {
        _loadMoreFailed.value = false
        loadMoreSearchResults()
    }

    private suspend fun fetchSearchPage(query: String, filters: SearchFilters, page: Int): MediaPage =
        if (query.isBlank()) repo.discover(filters, page) else repo.search(query, filters, page)

    fun retrySearch() = runSearch(debounce = false)

    fun loadDetails(mediaId: Int, mediaType: MediaType) {
        // Opening another title cancels the previous load, so its late answer can't replace this one.
        detailsJob?.cancel()
        seasonJob?.cancel()
        detailsJob = viewModelScope.launch {
            _detailsState.value = DetailsUiState(isLoading = true)
            suspendRunCatching {
                val details = repo.getDetails(mediaId, mediaType)
                val firstSeason = details.seasons.firstOrNull()?.seasonNumber ?: 1
                val episodes = if (mediaType == MediaType.TV) {
                    repo.getEpisodes(mediaId, firstSeason)
                } else emptyList()
                DetailsUiState(
                    isLoading = false,
                    details = details,
                    episodes = episodes,
                    selectedSeason = firstSeason
                )
            }.onSuccess {
                _detailsState.value = it
                it.details?.let { details -> findTrailerInOwnLanguage(details) }
            }.onFailure { err ->
                AppLog.e("Details failed to load for ${mediaType.apiPath} $mediaId", err)
                _detailsState.value = DetailsUiState(
                    isLoading = false,
                    errorRes = ErrorMessages.from(err)
                )
            }
        }
    }

    /**
     * A title with no English trailer, such as a Sinhala or Hindi film, may have one in its
     * own language. The details show at once; the Trailer button comes when one is found.
     */
    private suspend fun findTrailerInOwnLanguage(details: MediaDetails) {
        val language = details.originalLanguage
        if (details.trailer != null || language.isBlank() || language == "en") return
        val trailer = repo.getTrailer(details.id, details.mediaType, language) ?: return
        val now = _detailsState.value
        if (now.details?.id == details.id && now.details.mediaType == details.mediaType) {
            _detailsState.value = now.copy(details = now.details.copy(trailer = trailer))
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

    fun isInWatchlist(mediaId: Int, mediaType: MediaType): Flow<Boolean> = activeProfileId.flatMapLatest { id ->
        library.isInWatchlist(id, "${mediaType.apiPath}_$mediaId")
    }

    fun isWatched(mediaId: Int, mediaType: MediaType): Flow<Boolean> = activeProfileId.flatMapLatest { id ->
        library.isWatched(id, "${mediaType.apiPath}_$mediaId")
    }

    /** Adds the title to the watchlist, or takes it off. Adding it clears its Watched mark. */
    fun toggleWatchlist(details: MediaDetails) {
        val profileId = activeProfileId.value
        viewModelScope.launch {
            suspendRunCatching { library.toggleWatchlist(profileId, details) }
                .onFailure { AppLog.e("Could not update the watchlist for ${details.mediaType.apiPath} ${details.id}", it) }
        }
    }

    /** Marks the title as watched, or clears the mark. Marking it takes it off the watchlist. */
    fun toggleWatched(details: MediaDetails) {
        val profileId = activeProfileId.value
        viewModelScope.launch {
            suspendRunCatching { library.toggleWatched(profileId, details) }
                .onFailure { AppLog.e("Could not update the Watched list for ${details.mediaType.apiPath} ${details.id}", it) }
        }
    }

    fun removeFromWatchlist(key: String) {
        val profileId = activeProfileId.value
        viewModelScope.launch {
            suspendRunCatching { library.removeFromWatchlist(profileId, key) }
                .onFailure { AppLog.e("Could not remove $key from the watchlist", it) }
        }
    }

    fun removeFromWatched(key: String) {
        val profileId = activeProfileId.value
        viewModelScope.launch {
            suspendRunCatching { library.removeFromWatched(profileId, key) }
                .onFailure { AppLog.e("Could not remove $key from the Watched list", it) }
        }
    }

    /** Saves the profile's Watchlist and Watched lists to [uri], a file the viewer chose. */
    fun exportMyList(uri: android.net.Uri) {
        val profileId = activeProfileId.value
        val app = getApplication<Application>()
        viewModelScope.launch {
            suspendRunCatching {
                val (text, watchlistCount, watchedCount) = library.exportLists(profileId)
                withContext(Dispatchers.IO) {
                    app.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                        ?: throw java.io.IOException("could not open the file")
                }
                watchlistCount to watchedCount
            }.onSuccess { (watchlistCount, watchedCount) ->
                AppLog.i("My List exported: $watchlistCount on the watchlist, $watchedCount watched")
                _notices.tryEmit(app.getString(R.string.my_list_exported, watchlistCount, watchedCount))
            }.onFailure {
                AppLog.e("Could not export My List", it)
                _notices.tryEmit(app.getString(R.string.my_list_export_failed))
            }
        }
    }

    /** Adds the titles of the My List file at [uri] to the profile's lists. */
    fun importMyList(uri: android.net.Uri) {
        val profileId = activeProfileId.value
        val app = getApplication<Application>()
        viewModelScope.launch {
            suspendRunCatching {
                val text = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        // A My List file is small: anything this large is not one.
                        val bytes = input.readNBytesCompat(MY_LIST_MAX_BYTES + 1)
                        if (bytes.size > MY_LIST_MAX_BYTES) throw MyListFileException("the file is too large")
                        bytes.toString(Charsets.UTF_8)
                    } ?: throw java.io.IOException("could not open the file")
                }
                library.importLists(profileId, MyListBackup.decode(text))
            }.onSuccess { result ->
                AppLog.i("My List imported: ${result.watchlist.size} to the watchlist, ${result.watched.size} watched, ${result.alreadyListed} already listed")
                _notices.tryEmit(
                    app.getString(R.string.my_list_imported, result.watchlist.size, result.watched.size, result.alreadyListed)
                )
            }.onFailure {
                AppLog.e("Could not import My List", it)
                _notices.tryEmit(
                    app.getString(if (it is MyListFileException) R.string.my_list_import_not_a_list else R.string.my_list_import_failed)
                )
            }
        }
    }

    /** Reads at most [limit] bytes. */
    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (out.size() < limit) {
            val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    /**
     * A video sent from the phone shows on the TV at once, also when another app (a TV channel
     * app, the home screen) is in front: MixFlix keeps running behind it and comes to the
     * front. Where Android does not let it (Android 10 and later can refuse), the video stops
     * and the phone says to open MixFlix on the TV, rather than playing where no one sees it.
     */
    private fun showPhoneVideo() {
        if (isInFront()) return
        val app = getApplication<Application>()
        try {
            // MainActivity is singleTop: this brings the open one forward, not a second one.
            app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            AppLog.i("Brought MixFlix to the front for the phone's video")
        } catch (e: Exception) {
            AppLog.w("Could not bring MixFlix to the front for the phone's video", e)
        }
        viewModelScope.launch {
            delay(SHOW_PHONE_VIDEO_WAIT_MS)
            if (isInFront() || !_playerState.value.active) return@launch
            AppLog.w("MixFlix is still behind another app: the phone's video stops")
            closePlayer()
            tvRemoteServer?.broadcastStatus(null, false, app.getString(R.string.remote_open_app_on_tv))
        }
    }

    /** True while one of this app's screens is in front. */
    private fun isInFront(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    /**
     * Continue Watching entries saved without a poster (a TV played a cast from an older
     * phone) get it from TMDB, here and, through sync, on the other devices. Each entry is
     * tried once per start, so a title TMDB has no poster for is not asked for again and again.
     */
    private suspend fun fillMissingPosters() {
        val tried = HashSet<String>()
        library.historyWithoutPoster().collect { entries ->
            for (entry in entries) {
                if (!tried.add("${entry.profileId}/${entry.key}")) continue
                val type = if (entry.mediaType == MediaType.TV.apiPath) MediaType.TV else MediaType.MOVIE
                val details = suspendRunCatching { repo.getDetails(entry.mediaId, type) }
                    .onFailure { AppLog.w("Could not look up the poster of ${entry.key}", it) }
                    .getOrNull() ?: continue
                val poster = details.posterUrl ?: continue
                if (library.fillArtwork(entry.profileId, entry.key, poster, details.backdropUrl)) {
                    AppLog.i("Added the missing poster of ${entry.key} to Continue Watching")
                }
            }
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
        resumePositionMs: Long? = null,
        preloadedStream: StreamResult? = null,
        /** Where [preloadedStream] comes from; ignored without one. */
        source: StreamSource = StreamSource.PHONE,
        profileId: String = activeProfileId.value
    ) {
        subtitleJob?.cancel()
        lastClosedSession = null
        val playsDownload = preloadedStream != null && source == StreamSource.DOWNLOAD
        viewModelScope.launch {
            val savedPos = resumePositionMs ?: run {
                val key = "${mediaType.apiPath}_$mediaId"
                val history = library.getHistory(profileId, key)
                if (history != null && (mediaType == MediaType.MOVIE ||
                        (history.seasonNumber == season && history.episodeNumber == episode))) {
                    history.positionMs
                } else 0L
            }

            val candidates = serversFor(mediaType, mediaId, season, episode)
            AppLog.i("Server order (${settings.value.serverMode}): ${candidates.joinToString { it.name }}")

            _playerState.value = PlayerSessionState(
                active = true,
                mediaId = mediaId,
                mediaType = mediaType,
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
                isLoadingSubtitles = !playsDownload,
                profileId = profileId,
                source = if (preloadedStream != null) source else StreamSource.ONLINE,
                localStream = preloadedStream
            )

            tvRemoteServer?.broadcastStatus(title, true)
            // A download has its subtitles saved with it, and may be watched without internet.
            if (playsDownload) return@launch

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

    /** The servers to look for a title on, best first, as the player and downloads use them. */
    fun serversFor(mediaType: MediaType, mediaId: Int, season: Int = 1, episode: Int = 1): List<PlayerServer> {
        val currentSettings = settings.value
        return ServerRanker.rank(
            servers = serverRepo.list.value.servers.filter { it.supports(mediaType) },
            stats = serverRepo.stats.value,
            mode = currentSettings.serverMode,
            manualId = currentSettings.manualServerId
        ).mapNotNull { it.forTitle(mediaType, mediaId, season, episode) }
    }

    /** Plays a finished download from its files. False when it is not there any more. */
    fun playDownload(item: DownloadEntity, resumePositionMs: Long? = null): Boolean {
        val local = downloadRepo.localStream(item) ?: return false
        playOnThisDevice(
            mediaId = item.mediaId,
            mediaType = item.mediaTypeValue,
            title = item.title,
            subtitle = item.episodeTitle,
            posterUrl = item.posterUrl,
            backdropUrl = item.backdropUrl,
            season = item.season,
            episode = item.episode,
            totalEpisodesInSeason = item.totalEpisodesInSeason,
            resumePositionMs = resumePositionMs,
            preloadedStream = local,
            source = StreamSource.DOWNLOAD
        )
        return true
    }

    /**
     * A server found the video. Up to three servers load at once; the first to answer wins
     * and the others are stopped, so a later answer from one of them is ignored here.
     */
    fun onStreamExtracted(result: StreamResult, serverIndex: Int, elapsedMs: Long) {
        val p = _playerState.value
        if (p.streamResult != null) return
        _playerState.value = p.copy(
            isLoadingStream = false,
            streamResult = result,
            selectedServerIndex = serverIndex,
            error = null
        )
        p.candidateServers.getOrNull(serverIndex)?.let { server ->
            viewModelScope.launch { serverRepo.recordSuccess(server.id, elapsedMs) }
        }
    }

    /** A server did not find the video in time, failed to load, or found one that would not play. */
    fun onServerFailed(serverIndex: Int) {
        val server = _playerState.value.candidateServers.getOrNull(serverIndex) ?: return
        viewModelScope.launch { serverRepo.recordFailure(server.id) }
    }

    fun switchPlayerServer(index: Int, resumePositionMs: Long) {
        val p = _playerState.value
        if (index !in p.candidateServers.indices) return
        _playerState.value = p.copy(
            selectedServerIndex = index,
            initialPositionMs = resumePositionMs,
            streamResult = null,
            isLoadingStream = true,
            error = null,
            source = StreamSource.ONLINE
        )
    }

    fun sendToPairedTv(
        mediaId: Int,
        mediaType: MediaType,
        title: String,
        posterUrl: String?,
        backdropUrl: String?,
        season: Int = 1,
        episode: Int = 1
    ): Boolean {
        val client = phoneRemoteClient ?: return false
        return client.sendPlayToTv(
            PlayOnTvRequest(
                mediaId = mediaId,
                mediaType = mediaType,
                title = title,
                season = season,
                episode = episode,
                profileId = activeProfileId.value,
                posterUrl = posterUrl,
                backdropUrl = backdropUrl
            )
        )
    }

    /** What happened when a download was sent to the TV. */
    enum class SendToTvResult { SENT, NOT_CONNECTED, NOT_AVAILABLE, FAILED }

    /**
     * Plays a finished download on the paired TV, from this phone over the Wi-Fi, then says
     * how it went. [positionMs]: where to start; null goes on from Continue Watching.
     * [closePlayerWhenSent]: the phone's player hands the video over to the TV.
     */
    fun playDownloadOnTv(item: DownloadEntity, positionMs: Long? = null, closePlayerWhenSent: Boolean = false) {
        viewModelScope.launch {
            val result = sendDownloadToTv(item, positionMs)
            val app = getApplication<Application>()
            val tvName = phoneRemoteClient?.pairedTvName?.value.orEmpty()
            _notices.tryEmit(
                when (result) {
                    SendToTvResult.SENT -> app.getString(R.string.cast_download_playing_on, tvName)
                    SendToTvResult.NOT_CONNECTED -> app.getString(R.string.cast_not_connected)
                    SendToTvResult.NOT_AVAILABLE -> app.getString(R.string.player_error_download)
                    SendToTvResult.FAILED -> app.getString(R.string.cast_download_failed)
                }
            )
            if (result == SendToTvResult.SENT && closePlayerWhenSent) closePlayer()
        }
    }

    private suspend fun sendDownloadToTv(item: DownloadEntity, positionMs: Long?): SendToTvResult {
        val client = phoneRemoteClient ?: return SendToTvResult.NOT_CONNECTED
        val tvHost = client.pairedTvHost ?: return SendToTvResult.NOT_CONNECTED
        val app = getApplication<Application>()
        // Checked first, so the server does not start for a download that is not there.
        if (withContext(Dispatchers.IO) { downloadRepo.localStream(item) } == null) return SendToTvResult.NOT_AVAILABLE
        val stream = try {
            withContext(Dispatchers.IO) {
                val phoneAddress = LanShare.addressTowards(tvHost)
                    ?: throw java.io.IOException("This phone has no address on the TV's network")
                downloadRepo.lanStream(item, DownloadLanServer.get(app).start(phoneAddress))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Could not serve ${item.key} to the TV at $tvHost", e)
            return SendToTvResult.FAILED
        } ?: return SendToTvResult.NOT_AVAILABLE

        val profileId = activeProfileId.value
        val startAt = positionMs ?: library.getHistory(profileId, "${item.mediaType}_${item.mediaId}")
            ?.takeIf { item.mediaTypeValue == MediaType.MOVIE || (it.seasonNumber == item.season && it.episodeNumber == item.episode) }
            ?.positionMs ?: 0L
        WatchOnTvService.start(app, item.episodeTitle?.let { "${item.title} · $it" } ?: item.title)
        val sent = client.sendPlayToTv(
            PlayOnTvRequest(
                mediaId = item.mediaId,
                mediaType = item.mediaTypeValue,
                title = item.title,
                season = item.season,
                episode = item.episode,
                positionMs = startAt,
                streamUrl = stream.streamUrl,
                subtitles = stream.subtitles,
                profileId = profileId,
                posterUrl = item.posterUrl,
                backdropUrl = item.backdropUrl
            )
        )
        if (!sent) {
            WatchOnTvService.stop(app)
            return SendToTvResult.NOT_CONNECTED
        }
        AppLog.i("Sent download ${item.key} to the TV from ${startAt / 1000}s with ${stream.subtitles.size} subtitles")
        return SendToTvResult.SENT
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
            resumePositionMs = p.initialPositionMs,
            preloadedStream = p.localStream.takeIf { p.source != StreamSource.ONLINE },
            source = p.source,
            profileId = p.profileId
        )
    }

    fun playNextEpisode() {
        val p = _playerState.value
        val nextEp = p.episode + 1
        viewModelScope.launch {
            val download = downloadRepo.get(DownloadKeys.of(MediaType.TV, p.mediaId, p.season, nextEp))
            if (download != null && playDownload(download, resumePositionMs = 0L)) return@launch
            playNextEpisodeOnline(p, nextEp)
        }
    }

    private fun playNextEpisodeOnline(p: PlayerSessionState, nextEp: Int) {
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
            resumePositionMs = 0L,
            profileId = p.profileId
        )
    }

    fun saveProgress(positionMs: Long, durationMs: Long) {
        val active = _playerState.value.takeIf { it.active }
        val p = active ?: lastClosedSession ?: return
        if (p.mediaId <= 0 || durationMs <= 0L) return
        val key = "${p.mediaType.apiPath}_${p.mediaId}"
        val entry = WatchHistoryEntity(
            profileId = p.profileId,
            key = key,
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
        viewModelScope.launch {
            // The save after the player closed is the last one: the cloud gets it at once.
            suspendRunCatching { library.saveProgress(entry, final = active == null) }
                .onFailure { AppLog.w("Could not save progress for ${p.mediaType.apiPath} ${p.mediaId}", it) }
        }
    }

    fun closePlayer() {
        subtitleJob?.cancel()
        _playerState.value.takeIf { it.active }?.let { lastClosedSession = it }
        _playerState.value = PlayerSessionState(active = false)
        tvRemoteServer?.broadcastStatus(null, false)
    }

    // Settings actions
    fun setServerMode(mode: ServerMode) = viewModelScope.launch { settingsRepo.setServerMode(mode) }

    /** Plays [serverId] first from now on. */
    fun chooseServer(serverId: String) = viewModelScope.launch { settingsRepo.chooseServer(serverId) }

    /**
     * A result from the server test in Settings: the time to find the video, or null when none
     * was found, and how fast the video downloaded, when that was measured.
     */
    fun recordServerTest(serverId: String, foundAfterMs: Long?, kbps: Long?) = viewModelScope.launch {
        if (foundAfterMs != null) serverRepo.recordSuccess(serverId, foundAfterMs) else serverRepo.recordFailure(serverId)
        if (kbps != null) serverRepo.recordSpeed(serverId, kbps)
    }

    fun clearServerStats() = viewModelScope.launch { serverRepo.clearStats() }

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
                positionMs = currentPositionMs,
                streamUrl = p.streamResult?.streamUrl,
                streamHeaders = p.streamResult?.headers ?: emptyMap(),
                profileId = p.profileId,
                posterUrl = p.posterUrl,
                backdropUrl = p.backdropUrl
            )
        )
    }

    fun setPipEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setPipEnabled(enabled) }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    fun setAutoCheckUpdates(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAutoCheckUpdates(enabled) }
    fun setStreamTimeoutSeconds(seconds: Int) = viewModelScope.launch { settingsRepo.setStreamTimeoutSeconds(seconds) }
    fun setTimeoutAction(action: TimeoutAction) = viewModelScope.launch { settingsRepo.setTimeoutAction(action) }
    fun disconnectTvClients() { tvRemoteServer?.disconnectAll() }

    /** Pairs with a TV. It is saved when it accepts the PIN (see the [PhoneRemoteClient.paired] collector). */
    fun pairWithTv(host: String, port: Int, pin: String) {
        phoneRemoteClient?.pair(host, port, pin)
    }

    /** Forgets the saved TV: the phone disconnects and stops trying to reach it. */
    fun disconnectFromTv() {
        phoneRemoteClient?.setSavedTv(null)
        viewModelScope.launch { settingsRepo.clearPairedTv() }
    }

    /** Tries the saved TV again now. */
    fun retryTv() {
        phoneRemoteClient?.retryNow()
    }
    /** Clears Continue Watching for the profile in use. */
    fun clearHistory() {
        val profileId = activeProfileId.value
        viewModelScope.launch {
            suspendRunCatching { library.clearHistory(profileId) }
                .onFailure { AppLog.e("Could not clear the watch history", it) }
        }
    }

    fun removeFromHistory(key: String) {
        val profileId = activeProfileId.value
        viewModelScope.launch {
            suspendRunCatching { library.removeFromHistory(profileId, key) }
                .onFailure { AppLog.e("Could not remove $key from Continue Watching", it) }
        }
    }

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
        if (_updateState.value == UpdateCheckState.Checking) return
        viewModelScope.launch {
            _updateState.value = UpdateCheckState.Checking
            _updateState.value = MixFlixUpdater.checkForUpdates()
        }
    }

    // ---- Account and profiles ---------------------------------------------------------------

    /** The app came to the front: pick up changes from other devices. */
    fun onAppForeground() {
        sync.resume()
        phoneRemoteClient?.setForeground(true)
    }

    fun onAppBackground() {
        sync.pause()
        phoneRemoteClient?.setForeground(false)
    }

    fun openProfilePicker() {
        _profilePickerOpen.value = true
    }

    fun closeProfilePicker() {
        _profilePickerOpen.value = false
    }

    fun selectProfile(profileId: String) {
        switchTo(ActiveSession.Member(profileId))
    }

    fun selectGuest() {
        switchTo(ActiveSession.Guest)
    }

    private fun switchTo(next: ActiveSession) {
        _profilePickerOpen.value = false
        if (_session.value == next) return
        // What one person did must not show to the next: their search, and the account unlock.
        accountUnlockedUntil = 0L
        if (_playerState.value.active) closePlayer()
        lastClosedSession = null
        if (_searchQuery.value.isNotEmpty() || _searchFilters.value.isActive) {
            _searchQuery.value = ""
            _searchFilters.value = SearchFilters()
            runSearch(debounce = false)
        }
        _session.value = next
    }

    suspend fun checkPin(profileId: String, pin: String): SecretCheck = accountRepo.checkPin(profileId, pin)

    /** True when there is no account PIN, or it was given in the last few minutes. */
    fun isAccountUnlocked(): Boolean =
        account.value?.pinHash == null || SystemClock.elapsedRealtime() < accountUnlockedUntil

    suspend fun unlockAccount(pin: String): SecretCheck =
        accountRepo.checkAccountPin(pin).also { if (it == SecretCheck.Ok) markAccountUnlocked() }

    private fun markAccountUnlocked() {
        accountUnlockedUntil = SystemClock.elapsedRealtime() + ACCOUNT_UNLOCK_MS
    }

    /** Creates the household account, with an optional account PIN. */
    suspend fun createAccount(name: String, pin: String?) = inViewModel {
        accountRepo.createAccount(name, pin)
        markAccountUnlocked()
    }

    suspend fun createProfile(name: String, avatar: Int, pin: String?): ProfileEntity =
        inViewModel { accountRepo.createProfile(name, avatar, pin) }

    suspend fun updateProfile(id: String, name: String, avatar: Int) =
        inViewModel { accountRepo.updateProfile(id, name, avatar) }

    suspend fun setProfilePin(id: String, pin: String?) = inViewModel { accountRepo.setProfilePin(id, pin) }

    suspend fun deleteProfile(id: String): Boolean = inViewModel { accountRepo.deleteProfile(id) }

    suspend fun renameAccount(name: String) = inViewModel { accountRepo.renameAccount(name) }

    /** Sets or removes the account PIN. Whoever set it stays unlocked for a while. */
    suspend fun setAccountPin(pin: String?) = inViewModel {
        accountRepo.setAccountPin(pin)
        markAccountUnlocked()
    }

    /** Connects this device to a Google account and starts syncing. */
    suspend fun connectGoogle(activity: Activity): ConnectOutcome = inViewModel {
        val identity = googleSignIn.signIn(activity)
        connectWithToken(identity.idToken, identity.givenName ?: identity.displayName)
    }

    suspend fun disconnectGoogle() = inViewModel {
        sync.disconnect()
        googleSignIn.clear()
    }

    /** False when the cloud did not answer. */
    suspend fun syncNow(): Boolean = inViewModel { sync.syncNow() }

    /**
     * Forgot the account PIN: the owner proves it is them by signing in with the Google
     * account this device syncs with. Then the account PIN can be set again.
     */
    suspend fun verifyAccountOwner(activity: Activity): Boolean = inViewModel {
        val email = accountRepo.getAccount()?.googleEmail ?: return@inViewModel false
        val identity = googleSignIn.signIn(activity, preferSignedIn = true)
        identity.email.equals(email, ignoreCase = true).also { if (it) markAccountUnlocked() }
    }

    /**
     * Phone: signs the paired TV in to this phone's Google account, so it syncs too. The TV
     * answers through [tvSignInResults]. Returns false when the TV is not connected.
     */
    suspend fun signInPairedTv(activity: Activity): Boolean = inViewModel {
        val client = phoneRemoteClient ?: return@inViewModel false
        val email = accountRepo.getAccount()?.googleEmail
        val identity = googleSignIn.signIn(activity, preferSignedIn = true)
        if (email != null && !identity.email.equals(email, ignoreCase = true)) {
            throw SyncException(R.string.sync_error_choose_same_account)
        }
        client.sendGoogleSignIn(identity.idToken)
    }

    /** Creates the account if needed, connects, and keeps the open profile open if its lists moved. */
    private suspend fun connectWithToken(idToken: String, suggestedName: String?): ConnectOutcome {
        if (accountRepo.getAccount() == null) {
            val name = suggestedName?.takeIf { it.isNotBlank() }
                ?: getApplication<Application>().getString(R.string.account_default_name)
            accountRepo.createAccount(name, null)
        }
        val outcome = sync.connect(idToken)
        (_session.value as? ActiveSession.Member)?.let { member ->
            val targetId = outcome.profileTarget[member.profileId]
            val target = targetId?.let { accountRepo.getProfile(it) }
            when {
                target == null -> selectGuest()
                target.id == member.profileId -> Unit
                // Its lists joined a profile with a PIN: that PIN must be given first.
                target.pinHash != null -> selectGuest()
                else -> selectProfile(target.id)
            }
        }
        return outcome
    }

    /** TV: a paired phone sent a Google ID token for this TV to sync with. */
    private suspend fun signInFromPhone(idToken: String): RemoteSignInResult {
        val app = getApplication<Application>()
        if (!sync.isConfigured) return RemoteSignInResult(false, app.getString(R.string.sync_error_not_configured))
        val account = accountRepo.getAccount()
        val email = GoogleSignInHelper.emailInToken(idToken).orEmpty()
        if (account?.googleUid != null && sync.status.value !is SyncStatus.SignInAgain) {
            return if (email.equals(account.googleEmail, ignoreCase = true)) {
                RemoteSignInResult(true, app.getString(R.string.remote_sign_in_already, account.googleEmail))
            } else {
                RemoteSignInResult(false, app.getString(R.string.remote_sign_in_other_account, account.googleEmail.orEmpty()))
            }
        }
        return try {
            inViewModel { connectWithToken(idToken, GoogleSignInHelper.givenNameInToken(idToken)) }
            _notices.tryEmit(app.getString(R.string.sync_signed_in_by_phone, email))
            RemoteSignInResult(true, app.getString(R.string.remote_sign_in_done, tvRemoteServer?.tvDisplayName.orEmpty(), email))
        } catch (e: CancellationException) {
            throw e
        } catch (e: SyncException) {
            RemoteSignInResult(false, app.getString(e.messageRes))
        } catch (e: Throwable) {
            AppLog.w("A phone could not sign this TV in", e)
            RemoteSignInResult(false, app.getString(R.string.sync_error_sign_in))
        }
    }

    /**
     * Runs [block] in the view model, so leaving the screen that asked for it doesn't stop it
     * half-way (a merge must finish). The caller still gets the answer while it waits.
     */
    private suspend fun <T> inViewModel(block: suspend () -> T): T = viewModelScope.async { block() }.await()

    override fun onCleared() {
        super.onCleared()
        tvRemoteServer?.stop()
        phoneRemoteClient?.release()
    }
}
