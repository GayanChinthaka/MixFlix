package com.pokerlanka.mixflix.ui.viewmodel

import android.app.Activity
import android.app.Application
import android.content.res.Configuration
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pokerlanka.mixflix.core.adblock.AdBlockEngine
import com.pokerlanka.mixflix.core.account.AccountRepository
import com.pokerlanka.mixflix.core.account.ActiveSession
import com.pokerlanka.mixflix.core.account.GUEST_PROFILE_ID
import com.pokerlanka.mixflix.core.account.LibraryRepository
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
import com.pokerlanka.mixflix.core.model.SearchProvider
import com.pokerlanka.mixflix.core.model.searchProvider
import com.pokerlanka.mixflix.core.model.SourceProvider
import com.pokerlanka.mixflix.core.model.StreamResult
import com.pokerlanka.mixflix.core.model.SubtitleTrack
import com.pokerlanka.mixflix.core.network.SubtitleRepository
import com.pokerlanka.mixflix.core.network.TmdbRepository
import com.pokerlanka.mixflix.core.network.YtsRepository
import com.pokerlanka.mixflix.core.player.EmbedUrlBuilder
import com.pokerlanka.mixflix.core.player.TimeoutAction
import com.pokerlanka.mixflix.core.remote.PlayOnTvRequest
import com.pokerlanka.mixflix.core.remote.PhoneRemoteClient
import com.pokerlanka.mixflix.core.remote.TvRemoteServer
import com.pokerlanka.mixflix.core.settings.AppSettingsRepository
import com.pokerlanka.mixflix.core.settings.ThemeMode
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
import kotlin.math.abs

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
    @StringRes val seasonErrorRes: Int? = null,
    /** The id the screen asked for. A YTS title asks with its YTS id and gets TMDB details. */
    val requestedId: Int = 0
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
    val error: String? = null,
    /** Whose Continue Watching this playback is saved to: a profile, or Guest. */
    val profileId: String = GUEST_PROFILE_ID
)

private const val PAIRING_TIMEOUT_MS = 10_000L
private const val TV_CHANNEL_PUBLISH_DEBOUNCE_MS = 2_000L
private const val SEARCH_DEBOUNCE_MS = 350L

/** Pages that add nothing new after filtering, in a row, before paging stops. */
private const val MAX_EMPTY_LOADS_IN_ROW = 3

/** After the account PIN is given, account and profile changes stay open this long. */
private const val ACCOUNT_UNLOCK_MS = 5 * 60 * 1000L

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    val isTvDevice: Boolean = (application.resources.configuration.uiMode and
        Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION

    private val repo = TmdbRepository(isTv = isTvDevice)
    private val ytsRepo = YtsRepository()
    private val subtitleRepo = SubtitleRepository(application)
    private val settingsRepo = AppSettingsRepository(application)
    private val accountRepo = AccountRepository(application)
    private val library = LibraryRepository(application)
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
    private val tvRowHistory: Flow<List<WatchHistoryEntity>> =
        combine(_session, accountRepo.profiles) { session, profiles ->
            val member = (session as? ActiveSession.Member)?.profileId
            profiles.firstOrNull { it.id == member && it.pinHash == null }?.id ?: GUEST_PROFILE_ID
        }
            .distinctUntilChanged()
            .flatMapLatest { id -> library.history(id) }

    private var accountUnlockedUntil = 0L

    private val _updateState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateState: StateFlow<UpdateCheckState> = _updateState.asStateFlow()

    private val _homeState = MutableStateFlow(HomeUiState())
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFilters = MutableStateFlow(SearchFilters())
    val searchFilters: StateFlow<SearchFilters> = _searchFilters.asStateFlow()

    /** Where the catalogue comes from, following the stream source. Filter choices depend on it. */
    private val _searchProvider = MutableStateFlow(SearchProvider.TMDB)
    val searchProvider: StateFlow<SearchProvider> = _searchProvider.asStateFlow()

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

    /**
     * YTS titles seen in lists, by [ytsKey]. YTS numbers movies and series separately, so
     * one number can be both a movie and a series: the key includes the type.
     */
    private val ytsItems = mutableMapOf<String, MediaItem>()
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
        viewModelScope.launch {
            // The provider is set from this collected value, not read from [settings]: that is
            // a separate collector and may not have the new source yet.
            settingsRepo.settingsFlow
                .map { it.selectedSource.searchProvider }
                .distinctUntilChanged()
                .collect { provider ->
                    _searchProvider.value = provider
                    loadHome()
                    _searchFilters.value = _searchFilters.value.sanitizedFor(provider)
                    // Results from the old provider must go; with nothing to search, this clears them.
                    runSearch(debounce = false)
                }
        }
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
                        posterUrl = null,
                        backdropUrl = null,
                        season = req.season,
                        episode = req.episode,
                        sourceOverride = req.source,
                        resumePositionMs = req.positionMs,
                        preloadedStream = req.streamUrl?.let { url ->
                            StreamResult(streamUrl = url, headers = req.streamHeaders, sourceLabel = "Cast from Phone")
                        },
                        profileId = phoneProfile ?: activeProfileId.value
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
            val useYts = _searchProvider.value == SearchProvider.YTS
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
                tvRowHistory,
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
        val provider = _searchProvider.value
        searchJob = viewModelScope.launch {
            if (debounce) kotlinx.coroutines.delay(SEARCH_DEBOUNCE_MS)
            _isSearching.value = true
            suspendRunCatching {
                fetchSearchPage(query, filters, page = 1, provider = provider, existing = emptyList())
            }
                .onSuccess { result ->
                    rememberYtsItems(result.items)
                    _searchResults.value = result.items
                    hasMoreSearchPages = result.hasMore
                    _searchErrorRes.value = null
                }
                .onFailure { err ->
                    AppLog.w("Search failed for \"$query\" with $filters on $provider", err)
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
        val provider = _searchProvider.value
        val nextPage = currentSearchPage + 1
        val existing = _searchResults.value
        searchMoreJob?.cancel()
        searchMoreJob = viewModelScope.launch {
            _isLoadingMoreSearch.value = true
            suspendRunCatching {
                fetchSearchPage(query, filters, page = nextPage, provider = provider, existing = existing)
            }
                .onSuccess { result ->
                    rememberYtsItems(result.items)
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

    private suspend fun fetchSearchPage(
        query: String,
        filters: SearchFilters,
        page: Int,
        provider: SearchProvider,
        existing: List<MediaItem>
    ): MediaPage = when {
        provider == SearchProvider.TMDB ->
            if (query.isBlank()) repo.discover(filters, page) else repo.search(query, filters, page)
        query.isBlank() -> ytsRepo.discover(filters, page)
        YtsRepository.usesListSearch(filters) -> ytsRepo.search(query, filters, page)
        else -> searchYtsWithTmdb(query, filters, page, existing)
    }

    /**
     * Plain text on YTS: the site's own search (one page), then TMDB results for titles YTS
     * did not list. The YTS servers play TMDB ids, so those titles play too. A title already
     * shown, from either source, is not added again.
     */
    private suspend fun searchYtsWithTmdb(
        query: String,
        filters: SearchFilters,
        page: Int,
        existing: List<MediaItem>
    ): MediaPage = coroutineScope {
        val yts = async {
            if (page == 1) suspendRunCatching { ytsRepo.search(query, filters, page = 1) }
            else Result.success(MediaPage.EMPTY)
        }
        val tmdb = async { suspendRunCatching { repo.search(query, filters, page) } }
        val ytsResult = yts.await()
        val tmdbResult = tmdb.await()
        ytsResult.exceptionOrNull()?.let { AppLog.w("YTS search failed for \"$query\"", it) }
        tmdbResult.exceptionOrNull()?.let { err ->
            // Later pages come from TMDB alone; and with neither source answering there is nothing to show.
            if (page > 1 || ytsResult.isFailure) throw err
            AppLog.w("TMDB search failed for \"$query\"", err)
        }
        val ytsItems = ytsResult.getOrNull()?.items.orEmpty()
        val tmdbPage = tmdbResult.getOrNull()
        val shown = (existing + ytsItems).mapTo(HashSet()) { it.titleKey() }
        MediaPage(
            items = ytsItems + tmdbPage?.items.orEmpty().filter { it.titleKey() !in shown },
            hasMore = tmdbPage?.hasMore == true
        )
    }

    /** Type, title and year: how a YTS card and a TMDB result for the same title are matched. */
    private fun MediaItem.titleKey(): String =
        "${mediaType}_${title.lowercase().filter(Char::isLetterOrDigit)}_$releaseYear"

    private fun ytsKey(type: MediaType, id: Int) = "${type.apiPath}_$id"

    private fun rememberYtsItems(items: List<MediaItem>) {
        items.forEach { if (it.id < 0 && it.ytsUrl != null) ytsItems[ytsKey(it.mediaType, it.id)] = it }
    }

    /** A YTS title opened from outside the lists, such as an Android TV home-screen row. */
    fun rememberYtsLink(id: Int, type: MediaType, ytsUrl: String) {
        val key = ytsKey(type, id)
        if (id < 0 && key !in ytsItems) {
            ytsItems[key] = MediaItem(
                id = id, title = "", overview = "", posterUrl = null, backdropUrl = null,
                releaseYear = "", rating = 0.0, mediaType = type, ytsUrl = ytsUrl
            )
        }
    }

    /**
     * The TMDB id to load and play [mediaId] with. YTS titles (negative ids) are looked up:
     * first in their YTS page, then by title and year on TMDB. Null when not found.
     */
    private suspend fun resolveTmdbIdIfNeeded(mediaId: Int, mediaType: MediaType): Int? {
        if (mediaId > 0) return mediaId
        val item = ytsItems[ytsKey(mediaType, mediaId)] ?: return null
        item.ytsUrl?.let { url ->
            suspendRunCatching { ytsRepo.resolveTmdbId(url) }
                .onFailure { AppLog.w("Could not read the TMDB id from $url", it) }
                .getOrNull()?.let { return it }
        }
        if (item.title.isBlank()) return null
        val candidates = suspendRunCatching { repo.search(item.title).items }.getOrDefault(emptyList())
            .filter { it.mediaType == mediaType }
        val year = item.releaseYear.toIntOrNull() ?: return candidates.firstOrNull()?.id
        // A remake has the same title: only take a result from the same year, or one either side.
        return (candidates.firstOrNull { it.releaseYear.toIntOrNull() == year }
            ?: candidates.firstOrNull { c -> c.releaseYear.toIntOrNull()?.let { abs(it - year) <= 1 } == true })?.id
    }

    fun retrySearch() = runSearch(debounce = false)

    fun loadDetails(mediaId: Int, mediaType: MediaType) {
        // Opening another title cancels the previous load, so its late answer can't replace this one.
        detailsJob?.cancel()
        seasonJob?.cancel()
        detailsJob = viewModelScope.launch {
            _detailsState.value = DetailsUiState(isLoading = true, requestedId = mediaId)
            suspendRunCatching {
                val resolvedId = resolveTmdbIdIfNeeded(mediaId, mediaType)
                if (resolvedId == null) {
                    AppLog.w("No TMDB id found for YTS ${mediaType.apiPath} $mediaId")
                    return@suspendRunCatching DetailsUiState(errorRes = R.string.error_not_found, requestedId = mediaId)
                }
                val details = repo.getDetails(resolvedId, mediaType)
                val firstSeason = details.seasons.firstOrNull()?.seasonNumber ?: 1
                val episodes = if (mediaType == MediaType.TV) {
                    repo.getEpisodes(resolvedId, firstSeason)
                } else emptyList()
                DetailsUiState(
                    isLoading = false,
                    details = details,
                    episodes = episodes,
                    selectedSeason = firstSeason,
                    requestedId = mediaId
                )
            }.onSuccess {
                _detailsState.value = it
            }.onFailure { err ->
                AppLog.e("Details failed to load for ${mediaType.apiPath} $mediaId", err)
                _detailsState.value = DetailsUiState(
                    isLoading = false,
                    errorRes = ErrorMessages.from(err),
                    requestedId = mediaId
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
        preloadedStream: StreamResult? = null,
        profileId: String = activeProfileId.value
    ) {
        subtitleJob?.cancel()
        lastClosedSession = null
        viewModelScope.launch {
            val resolvedId = resolveTmdbIdIfNeeded(mediaId, mediaType)
            if (resolvedId == null) {
                // The servers need a TMDB id. Keep the YTS id, so Retry looks it up again.
                AppLog.w("No TMDB id found for YTS ${mediaType.apiPath} $mediaId; cannot play")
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
                    error = getApplication<Application>().getString(R.string.error_not_found),
                    profileId = profileId
                )
                return@launch
            }
            val savedPos = resumePositionMs ?: run {
                val key = "${mediaType.apiPath}_$resolvedId"
                val history = library.getHistory(profileId, key)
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
                preferredLabels = listOfNotNull(
                    currentSettings.preferredServers[effectiveSource.name],
                    currentSettings.lastGoodServers[effectiveSource.name]
                )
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
                isLoadingSubtitles = true,
                profileId = profileId
            )

            tvRemoteServer?.broadcastStatus(title, true)

            // Fetch online Sinhala & English subtitles while the stream is being found.
            subtitleJob?.cancel()
            subtitleJob = viewModelScope.launch {
                val startedAt = android.os.SystemClock.elapsedRealtime()
                // The TMDB id: a YTS id has no IMDb id, and the session holds the TMDB id.
                val imdbId = repo.getImdbId(resolvedId, mediaType)
                val subs = subtitleRepo.fetchSubtitles(imdbId, title, mediaType, season, episode)
                AppLog.i("Found ${subs.size} online subtitles in ${android.os.SystemClock.elapsedRealtime() - startedAt} ms")
                val current = _playerState.value
                if (current.active && current.mediaId == resolvedId &&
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
                source = currentSettings.selectedSource,
                profileId = activeProfileId.value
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
            resumePositionMs = p.initialPositionMs,
            profileId = p.profileId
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
                streamHeaders = p.streamResult?.headers ?: emptyMap(),
                profileId = p.profileId
            )
        )
    }

    fun setPipEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setPipEnabled(enabled) }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    fun setAutoCheckUpdates(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAutoCheckUpdates(enabled) }
    fun setStreamTimeoutSeconds(seconds: Int) = viewModelScope.launch { settingsRepo.setStreamTimeoutSeconds(seconds) }
    fun setTimeoutAction(action: TimeoutAction) = viewModelScope.launch { settingsRepo.setTimeoutAction(action) }
    fun setPreferredServer(source: SourceProvider, serverLabel: String?) =
        viewModelScope.launch { settingsRepo.setPreferredServer(source, serverLabel) }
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
    fun onAppForeground() = sync.resume()

    fun onAppBackground() = sync.pause()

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
            _searchFilters.value = SearchFilters().sanitizedFor(_searchProvider.value)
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
        phoneRemoteClient?.stopDiscovery()
        phoneRemoteClient?.disconnect()
    }
}
