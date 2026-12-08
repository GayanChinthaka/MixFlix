package com.pokerlanka.mixflix

import android.app.PictureInPictureParams
import androidx.lifecycle.lifecycleScope
import com.pokerlanka.mixflix.core.tv.TvHomeChannelsManager
import kotlinx.coroutines.launch
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.player.VideoPlayerScreen
import com.pokerlanka.mixflix.ui.components.RemoteMiniBar
import com.pokerlanka.mixflix.ui.screens.DetailsScreen
import com.pokerlanka.mixflix.ui.screens.HomeScreen
import com.pokerlanka.mixflix.ui.screens.SearchScreen
import com.pokerlanka.mixflix.ui.screens.SettingsScreen
import com.pokerlanka.mixflix.ui.screens.MyListSection
import com.pokerlanka.mixflix.ui.screens.WatchlistScreen
import com.pokerlanka.mixflix.core.settings.ThemeMode
import com.pokerlanka.mixflix.ui.theme.AppBackground
import com.pokerlanka.mixflix.ui.theme.AppSurface
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.ui.theme.MoviepireRed
import com.pokerlanka.mixflix.ui.theme.MoviepireTheme
import com.pokerlanka.mixflix.ui.viewmodel.MainViewModel
import com.pokerlanka.mixflix.core.account.ActiveSession
import com.pokerlanka.mixflix.core.sync.SyncStatus
import com.pokerlanka.mixflix.ui.components.GuestAvatar
import com.pokerlanka.mixflix.ui.components.ProfileAvatar
import com.pokerlanka.mixflix.ui.screens.AccountHeader
import com.pokerlanka.mixflix.ui.screens.AccountSettingsHost
import com.pokerlanka.mixflix.ui.screens.ProfilePickerHost
import kotlinx.coroutines.flow.MutableStateFlow

private enum class AppTab(@StringRes val labelRes: Int, val icon: ImageVector) {
    HOME(R.string.tab_home, Icons.Default.Home),
    SEARCH(R.string.tab_search, Icons.Default.Search),
    WATCHLIST(R.string.tab_my_list, Icons.Default.Bookmark),
    SETTINGS(R.string.tab_settings, Icons.Default.Settings)
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val isInPipModeState = mutableStateOf(false)

    /** A title to open, from an Android TV home-screen channel. Cleared once shown. */
    private val deepLinkState = mutableStateOf<Pair<Int, MediaType>?>(null)

    /** TV rows still to ask about, after the viewer chose to add them in Settings. */
    private val channelQueue = ArrayDeque<Long>()

    // The system prompt refuses to open unless started for a result.
    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_SHOW_CHANNEL) {
            if (channelQueue.isNotEmpty()) askToShowNextTvChannel()
            else lifecycleScope.launch { TvHomeChannelsManager.refreshHidden(this@MainActivity) }
        }
    }

    /** Asks the viewer, one row at a time, to add the app's hidden rows to the TV home screen. */
    fun showHiddenTvChannels() {
        channelQueue.clear()
        channelQueue.addAll(TvHomeChannelsManager.hiddenChannels.value.map { it.second })
        askToShowNextTvChannel()
    }

    private fun askToShowNextTvChannel() {
        val channelId = channelQueue.removeFirstOrNull() ?: return
        runCatching {
            @Suppress("DEPRECATION")
            startActivityForResult(
                Intent(androidx.tvprovider.media.tv.TvContractCompat.ACTION_REQUEST_CHANNEL_BROWSABLE)
                    .putExtra(androidx.tvprovider.media.tv.TvContractCompat.EXTRA_CHANNEL_ID, channelId),
                REQUEST_SHOW_CHANNEL
            )
        }.onFailure {
            com.pokerlanka.mixflix.core.util.AppLog.w("Could not ask to show TV channel $channelId", it)
            askToShowNextTvChannel()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) deepLinkState.value = intent.toDeepLink()
        setContent {
            val settings by viewModel.settings.collectAsState()
            val systemDark = isSystemInDarkTheme()
            // Android TV stays dark: TVs are watched in dim rooms and TV apps are dark.
            val darkTheme = viewModel.isTvDevice || when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            DisposableEffect(darkTheme) {
                val style = if (darkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            MoviepireTheme(darkTheme = darkTheme) {
                MoviepireRoot(
                    viewModel = viewModel,
                    isInPipMode = isInPipModeState.value,
                    deepLink = deepLinkState.value,
                    onDeepLinkHandled = { deepLinkState.value = null }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForeground()
    }

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackground()
    }

    // The activity is singleTop: a channel click while the app is open arrives here, not in onCreate.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.toDeepLink()?.let { deepLinkState.value = it }
    }

    private fun Intent?.toDeepLink(): Pair<Int, MediaType>? {
        val intent = this ?: return null
        val id = intent.getIntExtra(EXTRA_MEDIA_ID, 0)
        val type = if (intent.getStringExtra(EXTRA_MEDIA_TYPE) == "tv") MediaType.TV else MediaType.MOVIE
        // A YTS title (negative id) carries its page, which the app needs to find its TMDB id.
        val ytsUrl = intent.getStringExtra(EXTRA_YTS_URL)
        return when {
            id > 0 -> id to type
            id < 0 && !ytsUrl.isNullOrBlank() -> {
                viewModel.rememberYtsLink(id, type, ytsUrl)
                id to type
            }
            else -> null
        }
    }

    companion object {
        private const val REQUEST_SHOW_CHANNEL = 4201
        const val EXTRA_MEDIA_ID = "extra_media_id"
        const val EXTRA_MEDIA_TYPE = "extra_media_type"
        const val EXTRA_YTS_URL = "extra_yts_url"
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState.value = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !viewModel.isTvDevice &&
            viewModel.settings.value.pipEnabled &&
            viewModel.playerState.value.active
        ) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }
}

@Composable
private fun MoviepireRoot(
    viewModel: MainViewModel,
    isInPipMode: Boolean,
    deepLink: Pair<Int, MediaType>?,
    onDeepLinkHandled: () -> Unit
) {
    val isTv = viewModel.isTvDevice
    // Saved across process death, so the app reopens where the viewer left it.
    var currentTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    var selectedDetail by rememberSaveable { mutableStateOf<Pair<Int, MediaType>?>(null) }
    // Kept here so coming back from a title shows the same list.
    var myListSection by rememberSaveable { mutableStateOf(MyListSection.WATCHLIST) }
    androidx.compose.runtime.LaunchedEffect(deepLink) {
        val link = deepLink ?: return@LaunchedEffect
        if (viewModel.playerState.value.active) viewModel.closePlayer()
        selectedDetail = link
        viewModel.loadDetails(link.first, link.second)
        onDeepLinkHandled()
    }

    val homeState by viewModel.homeState.collectAsState()
    val history by viewModel.watchHistory.collectAsState()
    val watchlist by viewModel.watchlist.collectAsState()
    val watched by viewModel.watched.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val isLoadingMoreSearch by viewModel.isLoadingMoreSearch.collectAsState()
    val searchErrorRes by viewModel.searchErrorRes.collectAsState()
    val searchFilters by viewModel.searchFilters.collectAsState()
    val searchProvider by viewModel.searchProvider.collectAsState()
    val loadMoreFailed by viewModel.loadMoreFailed.collectAsState()
    val detailsState by viewModel.detailsState.collectAsState()
    val playerState by viewModel.playerState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsState()
    val profilePickerOpen by viewModel.profilePickerOpen.collectAsState()
    val session by viewModel.session.collectAsState()
    val activeProfile by viewModel.activeProfile.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()

    val discoveredTvs by (viewModel.phoneRemoteClient?.discoveredTvs
        ?: remember { MutableStateFlow(emptyList()) }).collectAsState()
    val pairedTvName by (viewModel.phoneRemoteClient?.pairedTvName
        ?: remember { MutableStateFlow(null) }).collectAsState()
    val pairingError by (viewModel.phoneRemoteClient?.connectionError
        ?: remember { MutableStateFlow(null) }).collectAsState()
    val tvNowPlaying by (viewModel.phoneRemoteClient?.tvNowPlaying
        ?: remember { MutableStateFlow(null) }).collectAsState()
    val tvClients by (viewModel.tvRemoteServer?.connectedClients
        ?: remember { MutableStateFlow(0) }).collectAsState()

    val context = androidx.compose.ui.platform.LocalContext.current
    val hiddenTvRows by TvHomeChannelsManager.hiddenChannels.collectAsState()

    // Messages from outside a button press: a phone signed this TV in, or a TV answered this phone.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        viewModel.notices.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        viewModel.tvSignInResults.collect { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
    }

    // Someone else took over: start them on Home, not on the last person's title or tab.
    var lastSession by remember { mutableStateOf<ActiveSession?>(null) }
    androidx.compose.runtime.LaunchedEffect(session) {
        val before = lastSession
        if (before != null && before != session) {
            selectedDetail = null
            currentTab = AppTab.HOME
            myListSection = MyListSection.WATCHLIST
        }
        lastSession = session
    }

    // Kept here, above the screens, so opening a title and coming back keeps the place in
    // the results. A new search (text, filters or source) starts again at the top.
    val searchGridState = rememberLazyGridState()
    var lastSearchKey by rememberSaveable { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(searchQuery, searchFilters, searchProvider) {
        val key = "$searchQuery|$searchFilters|$searchProvider"
        if (lastSearchKey != null && lastSearchKey != key) searchGridState.scrollToItem(0)
        lastSearchKey = key
    }

    if (playerState.active) {
        BackHandler { viewModel.closePlayer() }
        // The player is always dark, whatever theme the rest of the app uses.
        MoviepireTheme(darkTheme = true) {
        VideoPlayerScreen(
            title = playerState.title,
            subtitleText = playerState.subtitle,
            candidateServers = playerState.candidateServers,
            selectedServerIndex = playerState.selectedServerIndex,
            streamResult = playerState.streamResult,
            onlineSubtitles = playerState.onlineSubtitles,
            isLoadingSubtitles = playerState.isLoadingSubtitles,
            isLoadingStream = playerState.isLoadingStream,
            errorMessage = playerState.error,
            initialPositionMs = playerState.initialPositionMs,
            hasNextEpisode = playerState.mediaType == MediaType.TV &&
                playerState.episode < playerState.totalEpisodesInSeason,
            isInPipMode = isInPipMode,
            streamTimeoutSeconds = if (isTv) maxOf(settings.streamTimeoutSeconds, 20) else settings.streamTimeoutSeconds,
            timeoutAction = settings.timeoutAction,
            defaultQualityHeight = settings.defaultQuality,
            defaultSubtitleLang = settings.defaultSubtitleLang,
            hasPairedTv = !pairedTvName.isNullOrBlank(),
            info = remember(playerState.mediaId, playerState.season, playerState.episode, playerState.title, detailsState) {
                // Details are shown when the loaded title matches what is playing.
                val d = detailsState.details?.takeIf { it.id == playerState.mediaId && it.mediaType == playerState.mediaType }
                val ep = if (playerState.mediaType == MediaType.TV) {
                    detailsState.episodes.firstOrNull {
                        it.seasonNumber == playerState.season && it.episodeNumber == playerState.episode
                    }
                } else null
                com.pokerlanka.mixflix.core.player.PlayerInfo(
                    title = d?.title ?: playerState.title,
                    episodeLabel = listOfNotNull(playerState.subtitle, ep?.name).joinToString(" · ").ifBlank { null },
                    overview = ep?.overview?.takeIf { it.isNotBlank() } ?: d?.overview.orEmpty(),
                    year = d?.releaseYear.orEmpty(),
                    rating = d?.rating ?: 0.0,
                    runtimeMinutes = ep?.runtimeMinutes ?: d?.runtimeMinutes,
                    genres = d?.genres.orEmpty()
                )
            },
            enableSwipeGestures = !isTv,
            remoteControlEvents = viewModel.tvRemoteServer?.controlRequests,
            onStreamExtracted = { viewModel.onStreamExtracted(it) },
            onSwitchServer = { index, resumeAt -> viewModel.switchPlayerServer(index, resumeAt) },
            onCastToTv = { pos ->
                val sent = viewModel.castActivePlayerToTv(pos)
                Toast.makeText(
                    context,
                    if (sent) context.getString(R.string.cast_casting_to, pairedTvName.orEmpty())
                    else context.getString(R.string.cast_not_connected),
                    Toast.LENGTH_SHORT
                ).show()
                if (sent) viewModel.closePlayer()
            },
            onProgressUpdate = { pos, dur -> viewModel.saveProgress(pos, dur) },
            onNextEpisode = { viewModel.playNextEpisode() },
            onRetry = { viewModel.retryPlayer() },
            onBack = { viewModel.closePlayer() }
        )
        }
        return
    }

    // "Who's watching?", opened from the app. Back closes it. Playback above still shows,
    // so a phone can cast to a TV that has it open.
    if (profilePickerOpen) {
        ProfilePickerHost(viewModel = viewModel, isTv = isTv)
        return
    }

    if (selectedDetail != null) {
        val (detailId, detailType) = selectedDetail!!
        // After the app is restored, the screen comes back before its data: load it again.
        androidx.compose.runtime.LaunchedEffect(detailId, detailType) {
            val loaded = detailsState.details
            if (!detailsState.isLoading && (loaded == null || loaded.id != detailId)) {
                viewModel.loadDetails(detailId, detailType)
            }
        }
        // A YTS title opens with its YTS id (negative). Once its TMDB details arrive, use the
        // TMDB id: the watchlist, watch history and season lists all use it.
        androidx.compose.runtime.LaunchedEffect(detailsState.details, detailsState.requestedId) {
            val loaded = detailsState.details ?: return@LaunchedEffect
            if (detailId < 0 && detailsState.requestedId == detailId && loaded.mediaType == detailType) {
                selectedDetail = loaded.id to detailType
            }
        }
        val isSavedFlow = remember(detailId, detailType) { viewModel.isInWatchlist(detailId, detailType) }
        val isSaved by isSavedFlow.collectAsState(initial = false)
        val isWatchedFlow = remember(detailId, detailType) { viewModel.isWatched(detailId, detailType) }
        val isWatched by isWatchedFlow.collectAsState(initial = false)
        val savedHistory = remember(history, detailId, detailType) {
            history.firstOrNull { it.key == "${detailType.apiPath}_$detailId" }
        }
        BackHandler { selectedDetail = null }
        DetailsScreen(
            state = detailsState,
            isSaved = isSaved,
            isWatched = isWatched,
            isTv = isTv,
            savedHistory = savedHistory,
            pairedTvName = pairedTvName,
            onBack = { selectedDetail = null },
            onRetry = { viewModel.loadDetails(detailId, detailType) },
            // A title is on the watchlist or watched, not both: say when one clears the other.
            onToggleWatchlist = {
                val message = when {
                    isSaved -> R.string.toast_removed_from_watchlist
                    isWatched -> R.string.toast_added_to_watchlist_was_watched
                    else -> R.string.toast_added_to_watchlist
                }
                viewModel.toggleWatchlist(it)
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            },
            onToggleWatched = {
                val message = when {
                    isWatched -> R.string.toast_removed_from_watched
                    isSaved -> R.string.toast_marked_watched_was_listed
                    else -> R.string.toast_marked_watched
                }
                viewModel.toggleWatched(it)
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            },
            onSelectSeason = { seasonNum -> viewModel.selectSeason(detailId, seasonNum) },
            onPlayLocal = { details, season, ep, epLabel, resumePosMs ->
                viewModel.playOnThisDevice(
                    mediaId = details.id,
                    mediaType = details.mediaType,
                    title = details.title,
                    subtitle = epLabel,
                    posterUrl = details.posterUrl,
                    backdropUrl = details.backdropUrl,
                    season = season,
                    episode = ep,
                    totalEpisodesInSeason = detailsState.episodes.size.coerceAtLeast(1),
                    resumePositionMs = resumePosMs
                )
            },
            onPlayOnTv = { details, season, ep ->
                val sent = viewModel.sendToPairedTv(
                    mediaId = details.id,
                    mediaType = details.mediaType,
                    title = details.title,
                    season = season,
                    episode = ep
                )
                Toast.makeText(
                    context,
                    if (sent) context.getString(R.string.cast_playing_on, pairedTvName.orEmpty())
                    else context.getString(R.string.cast_not_connected),
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
        return
    }

    val openDetails: (Int, MediaType) -> Unit = { id, type ->
        selectedDetail = id to type
        viewModel.loadDetails(id, type)
    }

    val contentBody: @Composable (Modifier) -> Unit = { mod ->
        Box(modifier = mod.background(AppBackground)) {
            when (currentTab) {
                AppTab.HOME -> HomeScreen(
                    state = homeState,
                    history = history,
                    isTv = isTv,
                    onMediaClick = openDetails,
                    onPlayMovie = { item ->
                        viewModel.playOnThisDevice(
                            mediaId = item.id,
                            mediaType = MediaType.MOVIE,
                            title = item.title,
                            subtitle = null,
                            posterUrl = item.posterUrl,
                            backdropUrl = item.backdropUrl
                        )
                    },
                    onRemoveFromHistory = { viewModel.removeFromHistory(it) },
                    onRetry = { viewModel.loadHome() }
                )
                AppTab.SEARCH -> SearchScreen(
                    query = searchQuery,
                    results = searchResults,
                    isSearching = isSearching,
                    isLoadingMore = isLoadingMoreSearch,
                    loadMoreFailed = loadMoreFailed,
                    isTv = isTv,
                    errorRes = searchErrorRes,
                    filters = searchFilters,
                    provider = searchProvider,
                    gridState = searchGridState,
                    onFiltersChange = { viewModel.onSearchFiltersChanged(it) },
                    onQueryChange = { viewModel.onSearchQueryChanged(it) },
                    onRetry = { viewModel.retrySearch() },
                    onLoadMore = { viewModel.loadMoreSearchResults() },
                    onRetryLoadMore = { viewModel.retryLoadMore() },
                    onMediaClick = openDetails
                )
                AppTab.WATCHLIST -> WatchlistScreen(
                    watchlist = watchlist,
                    watched = watched,
                    section = myListSection,
                    isTv = isTv,
                    onSectionChange = { myListSection = it },
                    onMediaClick = openDetails,
                    onRemoveFromWatchlist = { viewModel.removeFromWatchlist(it) },
                    onRemoveFromWatched = { viewModel.removeFromWatched(it) }
                )
                AppTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    isTv = isTv,
                    accountHeader = AccountHeader(
                        profileName = activeProfile?.name,
                        avatar = activeProfile?.avatar ?: 0,
                        syncSummary = when (val status = syncStatus) {
                            SyncStatus.NotConfigured -> stringResource(R.string.sync_summary_unavailable)
                            SyncStatus.Off -> stringResource(R.string.sync_summary_off)
                            SyncStatus.Connecting -> stringResource(R.string.sync_connecting)
                            is SyncStatus.On -> stringResource(R.string.sync_on, status.email)
                            is SyncStatus.SignInAgain -> stringResource(R.string.sync_summary_sign_in_again)
                        }
                    ),
                    onSwitchProfile = { viewModel.openProfilePicker() },
                    accountScreen = { onBack ->
                        AccountSettingsHost(viewModel = viewModel, isTv = isTv, pairedTvName = pairedTvName, onBack = onBack)
                    },
                    tvPairingPin = viewModel.tvRemoteServer?.pairingPin,
                    tvName = viewModel.tvRemoteServer?.tvDisplayName,
                    tvIpAddress = viewModel.tvRemoteServer?.getLocalIpAddress(),
                    tvConnectedClients = tvClients,
                    discoveredTvs = discoveredTvs,
                    pairedTvName = pairedTvName,
                    pairingError = pairingError,
                    cacheSizeBytes = cacheSizeBytes,
                    updateState = updateState,
                    onSelectSource = { viewModel.setSource(it) },
                    onSetDefaultQuality = { viewModel.setDefaultQuality(it) },
                    onSetDefaultSubtitleLang = { viewModel.setDefaultSubtitleLang(it) },
                    onSetPipEnabled = { viewModel.setPipEnabled(it) },
                    onSetStreamTimeoutSeconds = { viewModel.setStreamTimeoutSeconds(it) },
                    onSetTimeoutAction = { viewModel.setTimeoutAction(it) },
                    onSetPreferredServer = { source, label -> viewModel.setPreferredServer(source, label) },
                    onSetThemeMode = { viewModel.setThemeMode(it) },
                    onSetAutoCheckUpdates = { viewModel.setAutoCheckUpdates(it) },
                    onRefreshTvs = { viewModel.phoneRemoteClient?.startDiscovery() },
                    onStopTvDiscovery = { viewModel.phoneRemoteClient?.stopDiscovery() },
                    onPairTv = { host, port, pin -> viewModel.pairWithTv(host, port, pin) },
                    onDisconnectTv = { viewModel.disconnectFromTv() },
                    onDisconnectAllPhones = { viewModel.disconnectTvClients() },
                    onRefreshCacheSize = { viewModel.refreshCacheSize() },
                    hiddenTvRows = hiddenTvRows.size,
                    onShowTvRows = { (context as? MainActivity)?.showHiddenTvChannels() },
                    onClearCache = { viewModel.clearAppCache() },
                    onClearHistory = { viewModel.clearHistory() },
                    onCheckUpdates = { viewModel.checkForUpdates() }
                )
            }
            // Phone: who is watching, in the corner of Home; tap to switch.
            if (!isTv && currentTab == AppTab.HOME) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { viewModel.openProfilePicker() }
                ) {
                    val profile = activeProfile
                    if (profile == null) GuestAvatar(34.dp) else ProfileAvatar(profile.name, profile.avatar, 34.dp)
                }
            }
        }
    }

    if (isTv) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(AppBackground)
        ) {
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .fillMaxHeight()
                    .background(AppSurface),
                contentAlignment = Alignment.Center
            ) {
                TvProfileButton(
                    name = activeProfile?.name,
                    avatar = activeProfile?.avatar ?: 0,
                    onClick = { viewModel.openProfilePicker() },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp)
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AppTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        var isFocused by remember { mutableStateOf(false) }
                        val circleColor = when {
                            selected -> MoviepireRed
                            isFocused -> Color(0xFF343442)
                            else -> Color.Transparent
                        }
                        Surface(
                            color = circleColor,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(42.dp)
                                .onFocusChanged { isFocused = it.isFocused }
                                .focusable()
                                .clickable { currentTab = tab }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = stringResource(tab.labelRes),
                                    tint = if (selected) Color.White else if (isFocused) TextPrimary else TextMuted,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
            }
            contentBody(Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        Scaffold(
            containerColor = AppBackground,
            bottomBar = {
                Column(modifier = Modifier.background(AppSurface)) {
                    if (!pairedTvName.isNullOrBlank() && !tvNowPlaying.isNullOrBlank()) {
                        RemoteMiniBar(
                            tvName = pairedTvName!!,
                            nowPlayingTitle = tvNowPlaying,
                            onControl = { ctrl -> viewModel.phoneRemoteClient?.sendControl(ctrl) }
                        )
                    }
                    NavigationBar(containerColor = AppSurface) {
                        AppTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MoviepireRed,
                                    selectedTextColor = TextPrimary,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted,
                                    indicatorColor = MoviepireRed.copy(alpha = 0.18f)
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            contentBody(
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        }
    }
}

/** TV: who is watching, at the foot of the side rail (null name: Guest). Opens "Who's watching?". */
@Composable
private fun TvProfileButton(
    name: String?,
    avatar: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .size(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isFocused) TextPrimary else Color.Transparent)
            .padding(3.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (name == null) GuestAvatar(36.dp) else ProfileAvatar(name, avatar, 36.dp)
    }
}
