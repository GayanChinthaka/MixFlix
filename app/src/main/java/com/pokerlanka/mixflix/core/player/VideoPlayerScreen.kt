package com.pokerlanka.mixflix.core.player

import android.os.SystemClock
import com.pokerlanka.mixflix.core.servers.PlayerServer
import android.app.Activity
import android.content.pm.ActivityInfo
import android.util.TypedValue
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.ClosedCaptionDisabled
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.common.text.Cue
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import androidx.core.text.HtmlCompat
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import com.pokerlanka.mixflix.core.model.StreamResult
import com.pokerlanka.mixflix.core.model.SubtitleTrack
import com.pokerlanka.mixflix.core.network.ConnectivityCheck
import com.pokerlanka.mixflix.core.network.NetworkModule
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.util.AppLog
import com.pokerlanka.mixflix.core.util.ErrorMessages
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharedFlow

private const val PROGRESS_SAVE_INTERVAL_MS = 10_000L
private const val INFO_PANEL_TIMEOUT_MS = 8_000L
private const val GESTURE_INDICATOR_MS = 700L
private const val SUBTITLE_DELAY_STEP_MS = 500L
private const val SUBTITLE_NOTICE_MS = 3_000L

/** The result of picking a subtitle, shown to the viewer for a few seconds. */
private data class SubtitleNotice(val label: String, val failed: Boolean)
private const val SEEK_PREVIEW_MS = 2_000L

/** What the info panel shows about the video that is playing. */
data class PlayerInfo(
    val title: String,
    val episodeLabel: String? = null,
    val overview: String = "",
    val year: String = "",
    val rating: Double = 0.0,
    val runtimeMinutes: Int? = null,
    val genres: List<String> = emptyList()
)

private data class VideoQualityOption(
    val label: String,
    val height: Int,
    val width: Int
)

private data class SubtitleTrackOption(
    val label: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val language: String? = null
)

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerScreen(
    title: String,
    subtitleText: String?,
    candidateServers: List<PlayerServer>,
    selectedServerIndex: Int,
    streamResult: StreamResult?,
    /** Where [streamResult] comes from. Only an [StreamSource.ONLINE] stream counts for or against a server. */
    streamSource: StreamSource = StreamSource.ONLINE,
    onlineSubtitles: List<SubtitleTrack> = emptyList(),
    isLoadingSubtitles: Boolean = false,
    isLoadingStream: Boolean,
    errorMessage: String?,
    initialPositionMs: Long = 0L,
    hasNextEpisode: Boolean = false,
    isInPipMode: Boolean = false,
    streamTimeoutSeconds: Int = 15,
    timeoutAction: TimeoutAction = TimeoutAction.ASK,
    defaultQualityHeight: Int = 0,
    defaultSubtitleLang: String = "si",
    hasPairedTv: Boolean = false,
    info: PlayerInfo? = null,
    enableSwipeGestures: Boolean = false,
    remoteControlEvents: SharedFlow<String>? = null,
    /** How many servers load side by side. The first to find the video wins; the others stop. */
    raceSize: Int = 3,
    onStreamExtracted: (stream: StreamResult, serverIndex: Int, elapsedMs: Long) -> Unit,
    /** A server failed to load, gave no video in time, or gave one that would not play. */
    onServerFailed: (serverIndex: Int) -> Unit = {},
    onSwitchServer: (index: Int, resumePositionMs: Long) -> Unit,
    onCastToTv: (Long) -> Unit = {},
    /** Downloads the playing video with its subtitles; null hides the button (TV, or not online). */
    onDownload: ((StreamResult, List<SubtitleTrack>) -> Unit)? = null,
    onProgressUpdate: (positionMs: Long, durationMs: Long) -> Unit,
    onNextEpisode: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var showControls by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(true) }
    var currentPos by remember { mutableLongStateOf(initialPositionMs) }
    var duration by remember { mutableLongStateOf(0L) }
    // How far the video is loaded ahead, shown grey on the seek bar.
    var bufferedPos by remember { mutableLongStateOf(0L) }
    // These states are written by the player listener, which is created once. They must keep
    // the same state object for the whole screen, so they are reset in prepareStream() for a
    // new stream instead of being keyed on streamResult (a keyed remember gives the listener
    // a stale copy).
    var isBuffering by remember { mutableStateOf(true) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var retryNonce by remember { mutableIntStateOf(0) }
    // Error messages are string resources; the technical reason goes to the log.
    var allServersFailedError by remember { mutableStateOf<Int?>(null) }
    var playerError by remember(streamResult, selectedServerIndex, retryNonce) { mutableStateOf<Int?>(null) }
    var playerErrorCode by remember(streamResult, selectedServerIndex, retryNonce) { mutableStateOf<String?>(null) }
    // What happened on each server in this session, by index. A new episode starts afresh.
    val serverStatuses = remember(candidateServers) { mutableStateMapOf<Int, ServerStatus>() }
    // The current server has found no stream in time, and the viewer is asked what to do.
    var timeoutPromptVisible by remember(selectedServerIndex, retryNonce) { mutableStateOf(false) }
    // Restarts the load timer when the viewer chooses to keep waiting.
    var waitNonce by remember { mutableIntStateOf(0) }
    var showServerPicker by remember { mutableStateOf(false) }
    // The servers loading side by side, by index, and when each started (elapsed realtime).
    val racing = remember(candidateServers) { mutableStateListOf<Int>() }
    val raceStartedAt = remember(candidateServers) { mutableStateMapOf<Int, Long>() }
    // Where the next race starts, and whether that server loads alone (the viewer chose it).
    var raceRequest by remember(candidateServers) { mutableStateOf(RaceRequest(from = selectedServerIndex)) }

    var qualityOptions by remember { mutableStateOf<List<VideoQualityOption>>(emptyList()) }
    var selectedQualityHeight by remember { mutableIntStateOf(defaultQualityHeight) }
    // Subtitles inside the video stream, and the one of them the player shows (-1: none).
    var subtitleOptions by remember { mutableStateOf<List<SubtitleTrackOption>>(emptyList()) }
    var selectedSubtitleIdx by remember { mutableIntStateOf(-1) }
    // True once the player has listed this stream's tracks and the default quality is set.
    var appliedDefaultTracks by remember { mutableStateOf(false) }
    // The viewer chose a subtitle (or Off), or the default one was turned on: no default now.
    var subtitleChoiceMade by remember { mutableStateOf(false) }
    // The unlisted subtitles last written to the log, so the same list is written once.
    var loggedUnlistedSubtitles by remember { mutableStateOf("") }
    var localSubtitles by remember { mutableStateOf<List<SubtitleTrack>>(emptyList()) }

    var seekDragFraction by remember { mutableStateOf<Float?>(null) }
    var playWhenReady by remember { mutableStateOf(true) }

    var showQualityMenu by remember { mutableStateOf(false) }
    var showSubtitleMenu by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }

    // Double-tap seek feedback: -1 rewind, +1 forward; nonce restarts the hide timer.
    var seekFeedback by remember { mutableIntStateOf(0) }
    var seekFeedbackNonce by remember { mutableIntStateOf(0) }
    // A remote arrow seek shows just the progress line for a moment, not the whole controls.
    var showSeekPreview by remember { mutableStateOf(false) }
    var seekPreviewNonce by remember { mutableIntStateOf(0) }
    // Swipe feedback: which control is changing and its level (0..1).
    var swipeIndicator by remember { mutableStateOf<Pair<Boolean, Float>?>(null) }
    var swipeIndicatorNonce by remember { mutableIntStateOf(0) }

    val playPauseFocusRequester = remember { FocusRequester() }
    val rewindFocusRequester = remember { FocusRequester() }
    val forwardFocusRequester = remember { FocusRequester() }
    val speedFocusRequester = remember { FocusRequester() }
    val qualityFocusRequester = remember { FocusRequester() }
    val subtitleFocusRequester = remember { FocusRequester() }
    val nextEpFocusRequester = remember { FocusRequester() }

    val exoPlayer = remember {
        val okHttpFactory = OkHttpDataSource.Factory(NetworkModule.okHttpClient)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(okHttpFactory))
            .setLoadControl(bufferControl(context))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
    }

    // Callbacks can change between recompositions; long-running effects read the latest ones.
    val latestOnProgressUpdate by rememberUpdatedState(onProgressUpdate)
    val latestOnSwitchServer by rememberUpdatedState(onSwitchServer)
    val latestOnStreamExtracted by rememberUpdatedState(onStreamExtracted)
    val latestOnServerFailed by rememberUpdatedState(onServerFailed)
    // The stream the player is currently prepared with; null when nothing is loaded.
    var preparedStream by remember { mutableStateOf<StreamResult?>(null) }

    fun saveProgressNow() {
        val dur = exoPlayer.duration
        if (preparedStream != null && dur > 0L) {
            latestOnProgressUpdate(exoPlayer.currentPosition.coerceAtLeast(0L), dur)
        }
    }

    // Where to resume if we move to another server: the live position once playback has
    // started, otherwise the position this session was opened with.
    fun resumePositionForSwitch(): Long =
        if (preparedStream != null && exoPlayer.currentPosition > 0L) exoPlayer.currentPosition
        else initialPositionMs

    /** Adds servers not tried yet to the race until [raceSize] are loading. */
    fun topUpRace() {
        val now = SystemClock.elapsedRealtime()
        ServerFailover.fillRace(raceRequest.from, candidateServers.size, serverStatuses, racing.toList(), raceSize)
            .drop(racing.size)
            .forEach { index ->
                raceStartedAt[index] = now
                racing.add(index)
            }
    }

    /** Takes server [index] out of the race with [status], starts another in its place, and stops when none are left. */
    fun dropFromRace(index: Int, status: ServerStatus, reason: String) {
        if (index !in racing) return
        serverStatuses[index] = status
        racing.remove(index)
        latestOnServerFailed(index)
        topUpRace()
        if (racing.isEmpty()) {
            AppLog.w("All ${candidateServers.size} servers failed; last reason: $reason")
            timeoutPromptVisible = false
            allServersFailedError = R.string.player_error_not_found
        }
    }

    /**
     * Loads from server [index]: a different server, or the current one again. With [alone]
     * it loads by itself, as when the viewer picks it; otherwise a race starts from it.
     * Clears any error and the server's old status, so it counts as not tried yet.
     */
    fun switchToServer(index: Int, alone: Boolean = true) {
        val resumeAt = resumePositionForSwitch()
        showServerPicker = false
        timeoutPromptVisible = false
        allServersFailedError = null
        playerError = null
        serverStatuses.remove(index)
        retryNonce++
        raceRequest = RaceRequest(from = index, alone = alone, nonce = raceRequest.nonce + 1)
        latestOnSwitchServer(index, resumeAt)
    }

    // A stream that was found but will not play. On a dropped or slow connection, the viewer
    // chooses what to do when the setting says ask. Otherwise move on to the next server.
    val latestOnPlaybackFailed by rememberUpdatedState<(PlaybackException) -> Unit> { error ->
        when (streamSource) {
            // No server on this device gave this address, so none is marked as failed.
            StreamSource.PHONE -> {
                AppLog.w("The phone's video did not play here (${error.errorCodeName}); looking on this device's servers", error)
                serverStatuses.clear()
                switchToServer(0, alone = false)
                return@rememberUpdatedState
            }
            StreamSource.DOWNLOAD -> {
                AppLog.w("Downloaded video did not play: ${error.errorCodeName}", error)
                playerError = R.string.player_error_download
                playerErrorCode = error.errorCodeName
                return@rememberUpdatedState
            }
            StreamSource.ONLINE -> Unit
        }
        AppLog.w(
            "Playback failed on ${candidateServers.getOrNull(selectedServerIndex)?.name}: ${error.errorCodeName}",
            error
        )
        val askViewer = timeoutAction == TimeoutAction.ASK && ErrorMessages.isConnectionProblem(error)
        serverStatuses[selectedServerIndex] = ServerStatus.FAILED
        latestOnServerFailed(selectedServerIndex)
        val next = ServerFailover.nextUntried(selectedServerIndex, candidateServers.size, serverStatuses)
        if (next != null && !askViewer) {
            raceRequest = RaceRequest(from = next, nonce = raceRequest.nonce + 1)
            latestOnSwitchServer(next, resumePositionForSwitch())
        } else {
            playerError = ErrorMessages.forPlayback(error)
            playerErrorCode = error.errorCodeName
        }
    }

    DisposableEffect(Unit) {
        val activity = context as? Activity
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val insetsController = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        insetsController?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            activity?.window?.let { w ->
                w.attributes = w.attributes.apply {
                    screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = originalOrientation
        }
    }

    // Pause and save when the app leaves the screen (Home, screen off, PiP window closed).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                saveProgressNow()
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Starts a race when there is no video yet: up to [raceSize] servers load side by side.
    // Once one finds the video, the race ends and the other servers' pages are closed.
    LaunchedEffect(raceRequest, candidateServers, streamResult == null) {
        racing.clear()
        raceStartedAt.clear()
        if (streamResult != null || candidateServers.isEmpty()) return@LaunchedEffect
        val first = raceRequest.from.coerceIn(0, candidateServers.lastIndex)
        serverStatuses.remove(first)
        raceStartedAt[first] = SystemClock.elapsedRealtime()
        racing.add(first)
        if (!raceRequest.alone) topUpRace()
        AppLog.i("Loading ${racing.joinToString { candidateServers[it].name }}")
    }

    /**
     * Server [index] found no video within the load timeout. With Ask, it keeps loading and
     * can still find the video; once every loading server is slow, the viewer is asked.
     * Otherwise it is dropped and the next server takes its place.
     */
    fun onRacerTimedOut(index: Int) {
        if (index !in racing || streamResult != null) return
        AppLog.w("No stream from ${candidateServers.getOrNull(index)?.name} within ${streamTimeoutSeconds}s")
        if (timeoutAction == TimeoutAction.ASK) {
            serverStatuses[index] = ServerStatus.TIMED_OUT
            if (racing.all { serverStatuses[it] == ServerStatus.TIMED_OUT }) timeoutPromptVisible = true
        } else {
            dropFromRace(index, ServerStatus.TIMED_OUT, "no stream within ${streamTimeoutSeconds}s")
        }
    }

    LaunchedEffect(streamResult) {
        if (streamResult != null) serverStatuses[selectedServerIndex] = ServerStatus.WORKED
    }

    // A short message after a subtitle is picked: on, or failed. Shown for a few seconds.
    var subtitleNotice by remember { mutableStateOf<SubtitleNotice?>(null) }
    var subtitleNoticeNonce by remember { mutableIntStateOf(0) }
    fun showSubtitleNotice(notice: SubtitleNotice) {
        subtitleNotice = notice
        subtitleNoticeNonce++
    }

    // Subtitles the app found or the viewer picked (not inside the video stream). The app shows
    // these itself, over the video. Attaching one to the player reloaded the whole video, so
    // the picture stopped each time a subtitle was added, translated or retimed.
    val appSubtitles = (localSubtitles + onlineSubtitles + streamResult?.subtitles.orEmpty())
        .distinctBy { it.url }
        .filter { SubtitleLanguages.isShown(it.language, it.label) }
    // The app subtitle on screen (the original, not an adjusted copy), and its lines.
    var chosenAppSubtitle by remember { mutableStateOf<SubtitleTrack?>(null) }
    var appSubtitleCues by remember { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var isLoadingAppSubtitle by remember { mutableStateOf(false) }
    // Only the latest load may change what is shown.
    var appSubtitleLoadToken by remember { mutableIntStateOf(0) }
    val appSubtitleOptions = (appSubtitles + listOfNotNull(chosenAppSubtitle)).distinctBy { it.url }

    // Retimed or translated copies of subtitles, keyed by the original subtitle's address.
    val subtitleAdjuster = remember {
        SubtitleAdjuster.deleteOldFiles(context)
        SubtitleAdjuster(context)
    }
    var adjustedSubtitles by remember { mutableStateOf<Map<String, SubtitleTrack>>(emptyMap()) }
    var subtitleAdjustments by remember { mutableStateOf<Map<String, SubtitleAdjustment>>(emptyMap()) }
    var isAdjustingSubtitle by remember { mutableStateOf(false) }
    var showSubtitleOptions by remember { mutableStateOf(false) }
    var showSubtitleList by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    /**
     * A server page failed to load. When the error is one a broken connection also gives,
     * check the internet first: without it, every other server would fail the same way, so
     * stop and tell the viewer instead of marking them all as failed.
     */
    fun onServerLoadError(index: Int, reason: String) {
        if (index !in racing) return
        if (!ConnectivityCheck.isNetworkError(reason)) {
            dropFromRace(index, ServerStatus.FAILED, reason)
            return
        }
        val startedAt = raceStartedAt[index]
        coroutineScope.launch {
            val online = ConnectivityCheck.isOnline(context)
            // A check that finishes after this server was restarted or dropped must not act on it.
            if (index !in racing || raceStartedAt[index] != startedAt) return@launch
            if (online) {
                dropFromRace(index, ServerStatus.FAILED, reason)
            } else {
                AppLog.w("No internet connection while loading ${candidateServers.getOrNull(index)?.name}: $reason")
                timeoutPromptVisible = false
                playerError = R.string.player_error_offline
                playerErrorCode = reason
            }
        }
    }

    // Read by the player listener, which is created once and would otherwise see the first list.
    val latestAppSubtitleOptions by rememberUpdatedState(appSubtitleOptions)

    /** Takes the app's subtitle off the screen; a load still running is then ignored. */
    fun clearAppSubtitle() {
        appSubtitleLoadToken++
        chosenAppSubtitle = null
        appSubtitleCues = emptyList()
        isLoadingAppSubtitle = false
    }

    /** Turns off the subtitles inside the video stream. */
    fun turnStreamSubtitlesOff() {
        selectedSubtitleIdx = -1
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
    }

    /**
     * Shows [original], or its adjusted copy, over the video in place of any other subtitle.
     * The video keeps playing while the file loads. A change to the same subtitle (a
     * translation or new timing) keeps the old lines on screen until the new ones are ready.
     */
    fun showAppSubtitle(original: SubtitleTrack, announce: Boolean) {
        if (selectedSubtitleIdx >= 0) turnStreamSubtitlesOff()
        if (chosenAppSubtitle?.url != original.url) appSubtitleCues = emptyList()
        chosenAppSubtitle = original
        val token = ++appSubtitleLoadToken
        val source = adjustedSubtitles[original.url] ?: original
        // "Adding subtitle" only when the viewer asked for it, not for the default one.
        isLoadingAppSubtitle = announce
        coroutineScope.launch {
            val cues = subtitleAdjuster.loadCues(source.url, preparedStream?.headers.orEmpty())
            if (token != appSubtitleLoadToken) return@launch
            isLoadingAppSubtitle = false
            if (cues == null) {
                chosenAppSubtitle = null
                appSubtitleCues = emptyList()
                showSubtitleNotice(SubtitleNotice(original.label, failed = true))
            } else {
                appSubtitleCues = cues
                AppLog.i("Showing subtitle ${original.label}: ${cues.size} lines")
                if (announce) showSubtitleNotice(SubtitleNotice(original.label, failed = false))
            }
        }
    }

    /** Shows subtitle [idx] of those inside the video stream, in place of any other. */
    fun selectStreamSubtitle(idx: Int, announce: Boolean) {
        val opt = subtitleOptions.getOrNull(idx) ?: return
        val group = exoPlayer.currentTracks.groups.getOrNull(opt.groupIndex) ?: return
        clearAppSubtitle()
        selectedSubtitleIdx = idx
        if (announce) showSubtitleNotice(SubtitleNotice(opt.label, failed = false))
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, opt.trackIndex))
            .build()
    }

    /**
     * Turns on a subtitle in the language the settings ask for, once the player has listed the
     * stream's own subtitles: the first of those, else the first the app found. Subtitles found
     * later are checked too, until one is on or the viewer has chosen.
     */
    fun applyDefaultSubtitle() {
        if (subtitleChoiceMade || !appliedDefaultTracks || preparedStream == null) return
        if (defaultSubtitleLang == "off") {
            subtitleChoiceMade = true
            turnStreamSubtitlesOff()
            return
        }
        val streamOptions = subtitleOptions
        val appOptions = latestAppSubtitleOptions
        val idx = SubtitleLanguages.defaultIndex(
            streamOptions.map { it.language to it.label } + appOptions.map { it.language to it.label },
            defaultSubtitleLang
        )
        if (idx < 0) return
        subtitleChoiceMade = true
        if (idx < streamOptions.size) selectStreamSubtitle(idx, announce = false)
        else showAppSubtitle(appOptions[idx - streamOptions.size], announce = false)
    }

    fun prepareStream(stream: StreamResult, startAtMs: Long, play: Boolean) {
        AppLog.i("Preparing video at ${startAtMs / 1000}s")
        if (stream != preparedStream) {
            isBuffering = true
            qualityOptions = emptyList()
            selectedQualityHeight = defaultQualityHeight
            subtitleOptions = emptyList()
            selectedSubtitleIdx = -1
            appliedDefaultTracks = false
            // A new episode or server: the subtitle is chosen afresh, as when the player opened.
            subtitleChoiceMade = false
            clearAppSubtitle()
        }
        preparedStream = stream
        val okHttpFactory = OkHttpDataSource.Factory(NetworkModule.okHttpClient)
            .setDefaultRequestProperties(stream.headers)
        // OkHttp only reads http(s); a downloaded video is a file:// address.
        val dataSourceFactory = DefaultDataSource.Factory(context, okHttpFactory)

        val mediaItem = Media3Item.Builder()
            .setUri(stream.streamUrl)
            // master.txt and /playlist/ addresses are HLS too; without this they fail as files.
            .setMimeType(StreamProbe.mimeTypeFor(stream.streamUrl))
            .build()

        exoPlayer.setMediaSource(
            DefaultMediaSourceFactory(dataSourceFactory).createMediaSource(mediaItem)
        )
        exoPlayer.prepare()
        if (startAtMs > 0L) {
            exoPlayer.seekTo(startAtMs)
        }
        exoPlayer.playWhenReady = play
    }

    LaunchedEffect(streamResult) {
        if (streamResult == null) {
            // Episode change, server switch or retry: stop the old media so its audio
            // does not keep playing while the next stream is found.
            if (preparedStream != null) {
                AppLog.i("Stopped the previous video")
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                preparedStream = null
                clearAppSubtitle()
            }
        } else {
            prepareStream(streamResult, initialPositionMs, play = true)
        }
    }

    // Subtitles found after the video started can still be the default one.
    LaunchedEffect(appSubtitles) {
        applyDefaultSubtitle()
    }

    // The app's subtitle lines for the playing position, checked ten times a second.
    var appSubtitleText by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(appSubtitleCues) {
        appSubtitleText = null
        val cues = appSubtitleCues
        if (cues.isEmpty()) return@LaunchedEffect
        while (true) {
            appSubtitleText = cues.textAt(exoPlayer.currentPosition)
            delay(100L)
        }
    }

    val localSubLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val track = SubtitleTrack(
                url = uri.toString(),
                label = context.getString(R.string.player_local_subtitle_label),
                language = "si"
            )
            localSubtitles = localSubtitles + track
            subtitleChoiceMade = true
            showAppSubtitle(track, announce = true)
        }
    }

    fun refreshTracksFromPlayer(tracks: Tracks) {
        val qList = mutableListOf<VideoQualityOption>()
        val sList = mutableListOf<SubtitleTrackOption>()
        var activeSub = -1
        var unlistedSubOn = false
        val unlisted = mutableListOf<String>()

        tracks.groups.forEachIndexed { gIdx, group ->
            when (group.type) {
                C.TRACK_TYPE_VIDEO -> {
                    for (i in 0 until group.length) {
                        val fmt = group.getTrackFormat(i)
                        if (fmt.height > 0 && qList.none { it.height == fmt.height }) {
                            qList.add(VideoQualityOption(context.getString(R.string.player_quality_height, fmt.height), fmt.height, fmt.width))
                        }
                    }
                }
                C.TRACK_TYPE_TEXT -> {
                    for (i in 0 until group.length) {
                        val fmt = group.getTrackFormat(i)
                        // Sinhala and English only: a stream can carry others, such as Italian.
                        if (!SubtitleLanguages.isShown(fmt.language, fmt.label)) {
                            if (group.isTrackSelected(i)) unlistedSubOn = true
                            unlisted += fmt.label ?: fmt.language ?: "?"
                            continue
                        }
                        val label = fmt.label ?: fmt.language?.uppercase()
                            ?: context.getString(R.string.player_subtitle_fallback, sList.size + 1)
                        val idx = sList.size
                        sList.add(SubtitleTrackOption(label, gIdx, i, fmt.language))
                        if (group.isTrackSelected(i)) {
                            activeSub = idx
                        }
                    }
                }
            }
        }
        qualityOptions = qList.sortedByDescending { it.height }
        subtitleOptions = sList
        selectedSubtitleIdx = activeSub
        val unlistedText = unlisted.joinToString()
        if (unlistedText != loggedUnlistedSubtitles) {
            loggedUnlistedSubtitles = unlistedText
            if (unlisted.isNotEmpty()) AppLog.i("Not listing ${unlisted.size} subtitles in other languages: $unlistedText")
        }

        if (!appliedDefaultTracks && (qList.isNotEmpty() || sList.isNotEmpty())) {
            appliedDefaultTracks = true
            if (defaultQualityHeight > 0 && qList.isNotEmpty()) {
                val match = qList.minByOrNull { kotlin.math.abs(it.height - defaultQualityHeight) }
                if (match != null) {
                    selectedQualityHeight = match.height
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                        .setMaxVideoSize(match.width, match.height)
                        .build()
                }
            }
        }
        applyDefaultSubtitle()

        // The stream turned on one of its own subtitles that is not listed: turn it off, as the
        // list shows nothing chosen.
        if (unlistedSubOn && selectedSubtitleIdx < 0) {
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(play: Boolean, reason: Int) {
                // Kept as state so the "Buffering" overlay hides as soon as the viewer pauses.
                playWhenReady = play
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) {
                    isBuffering = false
                } else if (!exoPlayer.playWhenReady) {
                    // User paused: save where they stopped.
                    saveProgressNow()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING && !exoPlayer.isPlaying
                if (playbackState == Player.STATE_READY) {
                    isBuffering = false
                    duration = exoPlayer.duration.coerceAtLeast(0L)
                    playerError = null
                    refreshTracksFromPlayer(exoPlayer.currentTracks)
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                refreshTracksFromPlayer(tracks)
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                latestOnPlaybackFailed(error)
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            saveProgressNow()
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // UI position refresh every 500 ms; database save only every 10 s while playing.
    LaunchedEffect(exoPlayer) {
        var lastSavedAt = 0L
        while (true) {
            currentPos = exoPlayer.currentPosition.coerceAtLeast(0L)
            duration = exoPlayer.duration.coerceAtLeast(0L)
            bufferedPos = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            val now = android.os.SystemClock.elapsedRealtime()
            if (exoPlayer.isPlaying && now - lastSavedAt >= PROGRESS_SAVE_INTERVAL_MS) {
                saveProgressNow()
                lastSavedAt = now
            }
            delay(500L)
        }
    }

    // Keep the screen (and the Android TV screensaver) off while video plays, loads or buffers.
    val hostView = LocalView.current
    val keepScreenAwake = streamResult == null || isPlaying || isBuffering
    DisposableEffect(hostView, keepScreenAwake) {
        hostView.keepScreenOn = keepScreenAwake
        onDispose { hostView.keepScreenOn = false }
    }

    LaunchedEffect(showInfo) {
        if (showInfo) {
            showControls = false
            delay(INFO_PANEL_TIMEOUT_MS)
            showInfo = false
        }
    }
    LaunchedEffect(subtitleNoticeNonce) {
        if (subtitleNotice != null) {
            delay(SUBTITLE_NOTICE_MS)
            subtitleNotice = null
        }
    }
    LaunchedEffect(seekFeedbackNonce) {
        if (seekFeedback != 0) {
            delay(GESTURE_INDICATOR_MS)
            seekFeedback = 0
        }
    }
    LaunchedEffect(swipeIndicatorNonce) {
        if (swipeIndicator != null) {
            delay(GESTURE_INDICATOR_MS)
            swipeIndicator = null
        }
    }

    LaunchedEffect(showControls, isPlaying, showQualityMenu, showSubtitleMenu, showSpeedMenu, showSubtitleOptions, showSubtitleList) {
        if (showControls && isPlaying && !showQualityMenu && !showSubtitleMenu && !showSpeedMenu && !showSubtitleOptions && !showSubtitleList) {
            delay(5000L)
            showControls = false
        }
    }

    // The player area itself, which takes the remote's keys while the controls are hidden.
    val playerAreaFocusRequester = remember { FocusRequester() }
    // On a touch screen the buttons take no focus, so the player area keeps it: Back then
    // still closes a menu or hides the controls before it leaves the player.
    val isTouchMode = LocalInputModeManager.current.inputMode == InputMode.Touch

    LaunchedEffect(showControls, streamResult, isTouchMode) {
        if (isTouchMode && streamResult != null) {
            delay(50L)
            runCatching { playerAreaFocusRequester.requestFocus() }
                .onFailure { AppLog.w("Could not focus the player area", it) }
        } else if (showControls && streamResult != null && !isLocked && !isInPipMode) {
            delay(100L)
            runCatching { playPauseFocusRequester.requestFocus() }
                .onFailure { AppLog.w("Could not focus Play/Pause", it) }
        } else if (!showControls && streamResult != null) {
            // Otherwise focus stays on a hidden button, and the next arrow press brings it back.
            // While the video is being found, its Change server and Cancel buttons take focus.
            delay(50L)
            runCatching { playerAreaFocusRequester.requestFocus() }
                .onFailure { AppLog.w("Could not focus the player area", it) }
        }
    }

    /**
     * Seeks without showing the controls, so the next arrow press seeks again. A remote shows
     * the progress line; a double tap shows the -10s / +10s bubble.
     */
    fun seekBy(deltaMs: Long, fromRemote: Boolean) {
        val target = (exoPlayer.currentPosition + deltaMs).coerceAtLeast(0L)
            .let { if (exoPlayer.duration > 0L) it.coerceAtMost(exoPlayer.duration) else it }
        exoPlayer.seekTo(target)
        currentPos = target
        if (fromRemote) {
            seekPreviewNonce++
        } else {
            seekFeedback = if (deltaMs < 0) -1 else 1
            seekFeedbackNonce++
        }
    }

    LaunchedEffect(seekPreviewNonce) {
        if (seekPreviewNonce > 0) {
            showSeekPreview = true
            delay(SEEK_PREVIEW_MS)
            showSeekPreview = false
        }
    }

    LaunchedEffect(remoteControlEvents, exoPlayer) {
        remoteControlEvents?.collect { ctrl ->
            when (ctrl) {
                "TOGGLE_PLAY" -> if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                "SEEK_BACKWARD" -> exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                "SEEK_FORWARD" -> exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L)
                "STOP" -> onBack()
            }
        }
    }

    // Online subtitles are still being searched for, or a picked one is being loaded or changed.
    val subtitlesBusy = isLoadingSubtitles || isLoadingAppSubtitle || isAdjustingSubtitle

    val activeError: String? = errorMessage ?: (playerError ?: allServersFailedError)?.let { stringResource(it) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(playerAreaFocusRequester)
            // Always a focus target, focusable only while the controls are hidden (always on a
            // touch screen, where the buttons take no focus). Adding or
            // removing focusable() here puts a focus target above the focused button, and the
            // next arrow press crashed the app ("ActiveParent must have a focusedChild").
            // Not while the video is being found: arrows could not leave it for Change server.
            .focusProperties { canFocus = (!showControls || isTouchMode) && activeError == null && streamResult != null }
            .focusable()
            .onPreviewKeyEvent { event ->
                // While the controls are hidden, left and right seek, whichever element has focus.
                val code = event.nativeKeyEvent.keyCode
                val isSideArrow = code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT
                if (isSideArrow && !showControls && !isLocked && activeError == null && streamResult != null) {
                    if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                        seekBy(if (code == KeyEvent.KEYCODE_DPAD_LEFT) -10_000L else 10_000L, fromRemote = true)
                    }
                    true
                } else false
            }
            .onKeyEvent { event ->
                if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    val code = event.nativeKeyEvent.keyCode
                    when {
                        code == KeyEvent.KEYCODE_BACK -> {
                            when {
                                showInfo -> showInfo = false
                                showQualityMenu || showSubtitleMenu || showSpeedMenu || showSubtitleOptions || showSubtitleList -> {
                                    showQualityMenu = false
                                    showSubtitleMenu = false
                                    showSubtitleList = false
                                    showSpeedMenu = false
                                    showSubtitleOptions = false
                                }
                                showControls && streamResult != null && activeError == null -> {
                                    showControls = false
                                }
                                else -> onBack()
                            }
                            true
                        }
                        code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            showControls = true
                            true
                        }
                        code == KeyEvent.KEYCODE_MEDIA_REWIND -> {
                            exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                            showControls = true
                            true
                        }
                        code == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                            exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L)
                            showControls = true
                            true
                        }
                        !showControls && activeError == null && streamResult != null -> {
                            when (code) {
                                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                    showControls = true
                                    true
                                }
                                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                                    showControls = true
                                    true
                                }
                                else -> false
                            }
                        }
                        else -> false
                    }
                } else false
            }
            .pointerInput(isLocked) {
                detectTapGestures(
                    onTap = {
                        if (showInfo) showInfo = false else showControls = !showControls
                    },
                    onDoubleTap = { offset ->
                        if (!isLocked && streamResult != null) {
                            seekBy(if (offset.x < size.width / 2f) -10_000L else 10_000L, fromRemote = false)
                        }
                    }
                )
            }
            .then(
                if (enableSwipeGestures && !isLocked && !isInPipMode && streamResult != null) {
                    Modifier.pointerInput(Unit) {
                        val activity = context as? Activity
                        val audio = context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
                        val maxVolume = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        var isBrightness = false
                        var level = 0f
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                isBrightness = offset.x < size.width / 2f
                                level = if (isBrightness) {
                                    val current = activity?.window?.attributes?.screenBrightness ?: -1f
                                    if (current >= 0f) current else currentSystemBrightness(context)
                                } else {
                                    audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC).toFloat() / maxVolume
                                }
                            }
                        ) { change, dragAmount ->
                            change.consume()
                            // A full-height swipe moves the level from 0 to 1.
                            level = (level - dragAmount / size.height).coerceIn(0f, 1f)
                            if (isBrightness) {
                                activity?.window?.let { w ->
                                    w.attributes = w.attributes.apply { screenBrightness = level.coerceAtLeast(0.01f) }
                                }
                            } else {
                                audio.setStreamVolume(
                                    android.media.AudioManager.STREAM_MUSIC,
                                    (level * maxVolume).roundToInt(),
                                    0
                                )
                            }
                            swipeIndicator = isBrightness to level
                            swipeIndicatorNonce++
                        }
                    }
                } else Modifier
            )
    ) {
        if (streamResult == null && allServersFailedError == null) {
            // One hidden page per racing server. When the race ends, each is closed and destroyed.
            racing.toList().forEach { index ->
                val server = candidateServers.getOrNull(index) ?: return@forEach
                val startedAt = raceStartedAt[index] ?: return@forEach
                key(index, server.url, startedAt) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = FrameLayout.LayoutParams(1, 1)
                                // A hidden page must not take the remote's keys from the buttons.
                                isFocusable = false
                                isFocusableInTouchMode = false
                                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                                tag = configureAdBlockedSnifferWebView(
                                    webView = this,
                                    server = server,
                                    onStreamDetected = { stream ->
                                        latestOnStreamExtracted(stream, index, SystemClock.elapsedRealtime() - startedAt)
                                    },
                                    onLoadError = { err -> onServerLoadError(index, err) }
                                )
                            }
                        },
                        onRelease = { webView -> (webView.tag as? SnifferHandle)?.release() },
                        modifier = Modifier.size(1.dp).focusProperties { canFocus = false }
                    )
                    LaunchedEffect(waitNonce, streamTimeoutSeconds) {
                        delay(streamTimeoutSeconds.coerceAtLeast(5) * 1000L)
                        onRacerTimedOut(index)
                    }
                }
            }
        }

        if (streamResult != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        subtitleView?.styleSubtitles()
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            // The app's subtitle, drawn the same way as the player's own.
            AndroidView(
                factory = { ctx -> SubtitleView(ctx).apply { styleSubtitles() } },
                update = { view ->
                    view.setCues(appSubtitleText?.let { listOf(Cue.Builder().setText(subtitleSpans(it)).build()) }.orEmpty())
                },
                modifier = Modifier.fillMaxSize().focusProperties { canFocus = false }
            )
        }

        if (activeError == null && (streamResult == null || (isBuffering && playWhenReady && !isPlaying))) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (streamResult == null) 0.92f else 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color(0xFFE50914))
                    Spacer(modifier = Modifier.height(12.dp))
                    if (streamResult == null) {
                        val serverName = racing.mapNotNull { candidateServers.getOrNull(it)?.name }.joinToString(", ")
                        if (timeoutPromptVisible) {
                            // The server keeps loading behind this prompt, so it can still find the video.
                            val keepWaitingFocus = remember { FocusRequester() }
                            LaunchedEffect(Unit) {
                                delay(80L)
                                runCatching { keepWaitingFocus.requestFocus() }
                            }
                            Text(
                                text = stringResource(R.string.player_server_slow, serverName),
                                color = Color.White,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                FocusablePlayerPill(
                                    onClick = {
                                        racing.forEach { serverStatuses.remove(it) }
                                        timeoutPromptVisible = false
                                        waitNonce++
                                    },
                                    modifier = Modifier.focusRequester(keepWaitingFocus),
                                    containerColor = Color(0xFFE50914)
                                ) {
                                    Icon(Icons.Default.Schedule, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.player_keep_waiting), color = Color.White, fontSize = 13.sp)
                                }
                                ChangeServerPill(onClick = { showServerPicker = true })
                                FocusablePlayerPill(onClick = onBack, containerColor = Color.White.copy(alpha = 0.12f)) {
                                    Text(stringResource(R.string.player_cancel), color = Color.White, fontSize = 13.sp)
                                }
                            }
                        } else {
                            // A remote starts on Change server (or Cancel), as nothing else here takes keys.
                            val findingFocus = remember { FocusRequester() }
                            val canChangeServer = candidateServers.size > 1
                            LaunchedEffect(Unit) {
                                delay(80L)
                                runCatching { findingFocus.requestFocus() }
                                    .onFailure { AppLog.w("Could not focus the finding buttons", it) }
                            }
                            Text(
                                text = stringResource(
                                    R.string.player_finding_stream,
                                    serverName,
                                    serverStatuses.size + racing.count { it !in serverStatuses },
                                    candidateServers.size
                                ),
                                color = Color.White,
                                fontSize = 14.sp
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (canChangeServer) {
                                    ChangeServerPill(
                                        onClick = { showServerPicker = true },
                                        modifier = Modifier.focusRequester(findingFocus)
                                    )
                                }
                                FocusablePlayerPill(
                                    onClick = onBack,
                                    modifier = if (canChangeServer) Modifier else Modifier.focusRequester(findingFocus),
                                    containerColor = Color.White.copy(alpha = 0.12f)
                                ) {
                                    Text(stringResource(R.string.player_cancel), color = Color.White, fontSize = 13.sp)
                                }
                            }
                        }
                    } else {
                        Text(text = stringResource(R.string.player_buffering), color = Color.White, fontSize = 14.sp)
                    }
                }
            }
        }

        // Sleek Netflix-style Controls Overlay (hidden cleanly in PiP mode)
        AnimatedVisibility(
            visible = showControls && activeError == null && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            if (isLocked) {
                Box(modifier = Modifier.fillMaxSize().padding(20.dp)) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .clickable { isLocked = false }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = stringResource(R.string.player_unlock), tint = Color(0xFFE50914), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.player_tap_to_unlock), color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.78f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.88f)
                                )
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    // Top Bar
                    Row(
                        modifier = Modifier.fillMaxWidth().align(Alignment.TopStart),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FocusablePlayerIcon(
                            onClick = onBack,
                            shape = CircleShape,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.player_back), tint = Color.White)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (!subtitleText.isNullOrBlank()) {
                                Text(subtitleText, color = Color.LightGray, fontSize = 12.sp)
                            }
                        }
                        if (streamResult != null) {
                            if (onDownload != null && streamSource == StreamSource.ONLINE) {
                                FocusablePlayerIcon(
                                    onClick = {
                                        onDownload(
                                            streamResult,
                                            (localSubtitles + onlineSubtitles + streamResult.subtitles + adjustedSubtitles.values)
                                                .distinctBy { it.url }
                                        )
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = stringResource(R.string.download_player_action), tint = Color.White)
                                }
                            }
                            if (hasPairedTv) {
                                FocusablePlayerIcon(
                                    onClick = { onCastToTv(exoPlayer.currentPosition) },
                                    shape = CircleShape,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(Icons.Default.Cast, contentDescription = stringResource(R.string.player_watch_on_tv), tint = Color(0xFF58A6FF))
                                }
                            }
                            if (info != null) {
                                FocusablePlayerIcon(
                                    onClick = { showInfo = true },
                                    shape = CircleShape,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(Icons.Default.Info, contentDescription = stringResource(R.string.player_info), tint = Color.White)
                                }
                            }
                            FocusablePlayerIcon(
                                onClick = { isLocked = true },
                                shape = CircleShape,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(Icons.Default.LockOpen, contentDescription = stringResource(R.string.player_lock), tint = Color.White)
                            }
                        }
                    }

                    // Center Play / Pause / Seek (Explicitly focusable for TV D-Pad!)
                    if (streamResult != null) {
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(42.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FocusablePlayerIcon(
                                onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) },
                                shape = CircleShape,
                                defaultColor = Color.Black.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .size(56.dp)
                                    .focusRequester(rewindFocusRequester)
                                    .focusProperties {
                                        right = playPauseFocusRequester
                                        down = speedFocusRequester
                                    }
                            ) {
                                Icon(Icons.Default.Replay10, contentDescription = stringResource(R.string.player_rewind_10), tint = Color.White, modifier = Modifier.size(32.dp))
                            }
                            FocusablePlayerIcon(
                                onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                                shape = CircleShape,
                                defaultColor = Color(0xFFE50914).copy(alpha = 0.9f),
                                modifier = Modifier
                                    .size(72.dp)
                                    .focusRequester(playPauseFocusRequester)
                                    .focusProperties {
                                        left = rewindFocusRequester
                                        right = forwardFocusRequester
                                        down = qualityFocusRequester
                                    }
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = stringResource(if (isPlaying) R.string.player_pause else R.string.player_play),
                                    tint = Color.White,
                                    modifier = Modifier.size(42.dp)
                                )
                            }
                            FocusablePlayerIcon(
                                onClick = { exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L) },
                                shape = CircleShape,
                                defaultColor = Color.Black.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .size(56.dp)
                                    .focusRequester(forwardFocusRequester)
                                    .focusProperties {
                                        left = playPauseFocusRequester
                                        down = subtitleFocusRequester
                                    }
                            ) {
                                Icon(Icons.Default.Forward10, contentDescription = stringResource(R.string.player_forward_10), tint = Color.White, modifier = Modifier.size(32.dp))
                            }
                        }

                        // Bottom Bar: Live Thin Seekbar + Speed + Quality + Subtitles + Next Ep
                        Column(modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // While dragging, only the bar moves; the player seeks once when the finger lifts.
                                val dragFraction = seekDragFraction
                                val shownPos = if (dragFraction != null) (dragFraction * duration).toLong() else currentPos
                                Text(formatTime(shownPos), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                val progress = dragFraction
                                    ?: if (duration > 0L) (currentPos.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 12.dp)
                                        // Tall touch area around a thin bar, so it is easy to grab on a phone.
                                        .height(44.dp)
                                        .pointerInput(duration) {
                                            detectTapGestures { offset ->
                                                if (duration > 0L && size.width > 0) {
                                                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                                    exoPlayer.seekTo((frac * duration).toLong())
                                                }
                                            }
                                        }
                                        .pointerInput(duration) {
                                            fun fractionAt(x: Float) = (x / size.width.toFloat()).coerceIn(0f, 1f)
                                            detectHorizontalDragGestures(
                                                onDragStart = { offset ->
                                                    if (duration > 0L && size.width > 0) seekDragFraction = fractionAt(offset.x)
                                                },
                                                onDragEnd = {
                                                    seekDragFraction?.let { exoPlayer.seekTo((it * duration).toLong()) }
                                                    seekDragFraction = null
                                                },
                                                onDragCancel = { seekDragFraction = null }
                                            ) { change, _ ->
                                                change.consume()
                                                if (duration > 0L && size.width > 0) {
                                                    seekDragFraction = fractionAt(change.position.x)
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    val thumbSize = if (seekDragFraction != null) 18.dp else 12.dp
                                    val trackWidth = maxWidth - thumbSize
                                    val loaded = loadedFraction(bufferedPos, duration)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(Color.White.copy(alpha = 0.28f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(loaded)
                                                .height(3.dp)
                                                .background(LOADED_COLOR)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(progress)
                                                .height(3.dp)
                                                .background(Color(0xFFE50914))
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .offset(x = trackWidth * progress)
                                            .size(thumbSize)
                                            .clip(CircleShape)
                                            .background(Color(0xFFE50914))
                                    )
                                }
                                Text(formatTime(duration), color = Color.LightGray, fontSize = 12.sp)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FocusablePlayerPill(
                                    onClick = { showSpeedMenu = true },
                                    modifier = Modifier
                                        .focusRequester(speedFocusRequester)
                                        .focusProperties {
                                            up = rewindFocusRequester
                                            right = qualityFocusRequester
                                        }
                                ) {
                                    Icon(Icons.Default.Speed, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(stringResource(R.string.player_speed_value, playbackSpeed.toString()), color = Color.White, fontSize = 12.sp)
                                }
                                FocusablePlayerPill(
                                    onClick = {
                                        refreshTracksFromPlayer(exoPlayer.currentTracks)
                                        showQualityMenu = true
                                    },
                                    modifier = Modifier
                                        .focusRequester(qualityFocusRequester)
                                        .focusProperties {
                                            up = playPauseFocusRequester
                                            left = speedFocusRequester
                                            right = subtitleFocusRequester
                                        }
                                ) {
                                    Icon(Icons.Default.HighQuality, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        if (selectedQualityHeight == 0) stringResource(R.string.player_quality_auto_short)
                                        else stringResource(R.string.player_quality_height, selectedQualityHeight),
                                        color = Color.White,
                                        fontSize = 12.sp
                                    )
                                }
                                FocusablePlayerPill(
                                    onClick = {
                                        refreshTracksFromPlayer(exoPlayer.currentTracks)
                                        showSubtitleMenu = true
                                    },
                                    modifier = Modifier
                                        .focusRequester(subtitleFocusRequester)
                                        .focusProperties {
                                            up = forwardFocusRequester
                                            left = qualityFocusRequester
                                            if (hasNextEpisode) right = nextEpFocusRequester
                                        }
                                ) {
                                    Icon(
                                        Icons.Default.ClosedCaption,
                                        contentDescription = null,
                                        tint = if (selectedSubtitleIdx >= 0 || chosenAppSubtitle != null) Color(0xFFE50914) else Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    val subCount = subtitleOptions.size + appSubtitleOptions.size
                                    Text(
                                        if (subtitlesBusy) stringResource(R.string.player_subtitles_loading)
                                        else stringResource(R.string.player_subtitles_count, subCount),
                                        color = Color.White,
                                        fontSize = 12.sp
                                    )
                                }
                                if (hasNextEpisode) {
                                    FocusablePlayerPill(
                                        onClick = {
                                            saveProgressNow()
                                            onNextEpisode()
                                        },
                                        modifier = Modifier
                                            .focusRequester(nextEpFocusRequester)
                                            .focusProperties {
                                                up = forwardFocusRequester
                                                left = subtitleFocusRequester
                                            }
                                    ) {
                                        Icon(Icons.Default.SkipNext, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.player_next_episode), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Double-tap seek feedback on the side that was tapped.
        if (seekFeedback != 0) {
            val back = seekFeedback < 0
            GestureBubble(
                modifier = Modifier
                    .align(if (back) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 72.dp),
                icon = { Icon(if (back) Icons.Default.Replay10 else Icons.Default.Forward10, null, tint = Color.White, modifier = Modifier.size(30.dp)) },
                label = stringResource(if (back) R.string.player_seek_back_label else R.string.player_seek_forward_label)
            )
        }

        // Progress line after a remote arrow seek, while the controls stay hidden.
        AnimatedVisibility(
            visible = showSeekPreview && !showControls && activeError == null && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            SeekPreviewBar(position = currentPos, duration = duration, bufferedPosition = bufferedPos)
        }

        // Brightness / volume level while swiping.
        // Shown on the side being swiped: brightness on the left, volume on the right.
        swipeIndicator?.let { (isBrightness, level) ->
            VerticalLevelIndicator(
                modifier = Modifier
                    .align(if (isBrightness) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 48.dp),
                isBrightness = isBrightness,
                level = level
            )
        }

        // Subtitle status, shown even while the controls are hidden.
        val notice = subtitleNotice
        if (!subtitlesBusy && notice != null && streamResult != null && activeError == null && !isInPipMode) {
            Surface(
                color = if (notice.failed) Color(0xCCB00020) else Color(0xCC1B5E20),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 72.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (notice.failed) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            if (notice.failed) R.string.player_subtitle_failed else R.string.player_subtitle_on,
                            notice.label
                        ),
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }
            }
        }
        if (subtitlesBusy && streamResult != null && activeError == null && !isInPipMode) {
            Surface(
                color = Color.Black.copy(alpha = 0.6f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 72.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            when {
                                isAdjustingSubtitle -> R.string.player_subtitle_adjusting
                                isLoadingAppSubtitle -> R.string.player_subtitle_adding
                                else -> R.string.player_subtitles_loading
                            }
                        ),
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showInfo && info != null && activeError == null && !isInPipMode,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            if (info != null) {
                PlayerInfoPanel(
                    info = info,
                    provider = streamResult?.sourceLabel?.takeIf { it.isNotBlank() }
                        ?: candidateServers.getOrNull(selectedServerIndex)?.name,
                    onClose = { showInfo = false }
                )
            }
        }

        if (showQualityMenu) {
            TrackPickerOverlay(
                title = stringResource(R.string.player_menu_quality_title),
                items = listOf(stringResource(R.string.player_menu_quality_auto)) + qualityOptions.map { it.label },
                selectedIndex = if (selectedQualityHeight == 0) 0 else {
                    val idx = qualityOptions.indexOfFirst { it.height == selectedQualityHeight }
                    if (idx >= 0) idx + 1 else 0
                },
                onSelect = { idx ->
                    val builder = exoPlayer.trackSelectionParameters.buildUpon()
                    if (idx == 0) {
                        selectedQualityHeight = 0
                        builder.clearVideoSizeConstraints()
                    } else {
                        val opt = qualityOptions[idx - 1]
                        selectedQualityHeight = opt.height
                        builder.setMaxVideoSize(opt.width, opt.height)
                    }
                    exoPlayer.trackSelectionParameters = builder.build()
                    showQualityMenu = false
                },
                onDismiss = { showQualityMenu = false }
            )
        }

        if (showSpeedMenu) {
            val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
            TrackPickerOverlay(
                title = stringResource(R.string.player_menu_speed_title),
                items = speeds.map { stringResource(R.string.player_speed_value, it.toString()) },
                selectedIndex = speeds.indexOf(playbackSpeed).takeIf { it >= 0 } ?: speeds.indexOf(1.0f),
                onSelect = { idx ->
                    playbackSpeed = speeds[idx]
                    exoPlayer.setPlaybackSpeed(playbackSpeed)
                    showSpeedMenu = false
                },
                onDismiss = { showSpeedMenu = false }
            )
        }

        // The chosen subtitle, if it is one the app shows (not one inside the video stream).
        // Only these can be translated or retimed.
        val chosenOriginal = chosenAppSubtitle
        val chosenAdjustment = chosenOriginal?.let { subtitleAdjustments[it.url] } ?: SubtitleAdjustment()

        /**
         * Writes a retimed or translated copy of the chosen subtitle and shows it. The video
         * keeps playing: only the lines on screen change.
         */
        fun applySubtitleAdjustment(adjustment: SubtitleAdjustment) {
            val original = chosenOriginal ?: return
            if (adjustment == chosenAdjustment) return
            coroutineScope.launch {
                isAdjustingSubtitle = true
                val newTrack = if (adjustment.isNone) {
                    original
                } else {
                    subtitleAdjuster.adjust(original.url, adjustment, preparedStream?.headers.orEmpty())?.let { url ->
                        SubtitleTrack(
                            url = url,
                            label = original.label,
                            language = if (adjustment.translateToSinhala) "si" else original.language
                        )
                    }
                }
                isAdjustingSubtitle = false
                if (newTrack == null) {
                    Toast.makeText(
                        context,
                        if (adjustment.translateToSinhala) R.string.player_subtitle_translate_failed
                        else R.string.player_subtitle_adjust_failed,
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }
                subtitleAdjustments = if (adjustment.isNone) subtitleAdjustments - original.url
                else subtitleAdjustments + (original.url to adjustment)
                adjustedSubtitles = if (adjustment.isNone) adjustedSubtitles - original.url
                else adjustedSubtitles + (original.url to newTrack)
                // The viewer may have chosen another subtitle meanwhile; the copy is kept for later.
                if (chosenAppSubtitle?.url == original.url) showAppSubtitle(original, announce = true)
            }
        }

        fun turnSubtitlesOff() {
            subtitleChoiceMade = true
            clearAppSubtitle()
            turnStreamSubtitlesOff()
        }

        if (showSubtitleMenu) {
            val isOn = selectedSubtitleIdx >= 0 || chosenAppSubtitle != null
            val alreadySinhala = chosenOriginal?.language?.lowercase() in setOf("si", "sin")
            val items = buildList {
                add(
                    SubtitleMenuItem(
                        icon = Icons.Default.Subtitles,
                        title = stringResource(R.string.player_subtitle_menu_choose),
                        summary = chosenAppSubtitle?.label
                            ?: subtitleOptions.getOrNull(selectedSubtitleIdx)?.label
                            ?: stringResource(R.string.player_menu_subtitles_off)
                    ) {
                        showSubtitleMenu = false
                        showSubtitleList = true
                    }
                )
                add(
                    SubtitleMenuItem(
                        icon = Icons.Default.Translate,
                        title = stringResource(R.string.player_subtitle_translate),
                        summary = stringResource(
                            when {
                                chosenOriginal == null -> R.string.player_subtitle_menu_needs_choice
                                chosenAdjustment.translateToSinhala -> R.string.player_subtitle_menu_translate_on
                                alreadySinhala -> R.string.player_subtitle_menu_translate_already
                                else -> R.string.player_subtitle_menu_translate_off
                            }
                        ),
                        enabled = chosenOriginal != null && (!alreadySinhala || chosenAdjustment.translateToSinhala)
                    ) {
                        showSubtitleMenu = false
                        applySubtitleAdjustment(chosenAdjustment.copy(translateToSinhala = !chosenAdjustment.translateToSinhala))
                    }
                )
                add(
                    SubtitleMenuItem(
                        icon = Icons.Default.Schedule,
                        title = stringResource(R.string.player_subtitle_menu_timing),
                        summary = when {
                            chosenOriginal == null -> stringResource(R.string.player_subtitle_menu_needs_choice)
                            chosenAdjustment.offsetMs != 0L || chosenAdjustment.speed != SubtitleSpeed.NORMAL ->
                                stringResource(R.string.player_subtitle_menu_timing_changed, "%+.1f".format(chosenAdjustment.offsetMs / 1000.0))
                            else -> stringResource(R.string.player_subtitle_menu_timing_hint)
                        },
                        enabled = chosenOriginal != null
                    ) {
                        showSubtitleMenu = false
                        showSubtitleOptions = true
                    }
                )
                add(
                    SubtitleMenuItem(
                        icon = Icons.Default.FolderOpen,
                        title = stringResource(R.string.player_menu_load_local_subtitle),
                        summary = stringResource(R.string.player_subtitle_menu_load_hint)
                    ) {
                        showSubtitleMenu = false
                        localSubLauncher.launch(arrayOf("*/*"))
                    }
                )
                if (isOn) {
                    add(
                        SubtitleMenuItem(
                            icon = Icons.Default.ClosedCaptionDisabled,
                            title = stringResource(R.string.player_subtitle_menu_turn_off),
                            summary = null
                        ) {
                            showSubtitleMenu = false
                            turnSubtitlesOff()
                        }
                    )
                }
            }
            SubtitleMenuDialog(items = items, onDismiss = { showSubtitleMenu = false })
        }

        if (showSubtitleList) {
            TrackPickerOverlay(
                title = stringResource(R.string.player_menu_subtitles_title),
                // Off, then the subtitles inside the video stream, then those the app found.
                items = listOf(stringResource(R.string.player_menu_subtitles_off)) + subtitleOptions.map { it.label } +
                    appSubtitleOptions.map { it.label },
                selectedIndex = when {
                    chosenAppSubtitle != null ->
                        1 + subtitleOptions.size + appSubtitleOptions.indexOfFirst { it.url == chosenAppSubtitle?.url }
                    selectedSubtitleIdx >= 0 -> selectedSubtitleIdx + 1
                    else -> 0
                },
                onSelect = { idx ->
                    showSubtitleList = false
                    subtitleChoiceMade = true
                    val appIdx = idx - 1 - subtitleOptions.size
                    when {
                        idx == 0 -> turnSubtitlesOff()
                        appIdx >= 0 -> appSubtitleOptions.getOrNull(appIdx)?.let { showAppSubtitle(it, announce = true) }
                        else -> selectStreamSubtitle(idx - 1, announce = true)
                    }
                },
                onDismiss = { showSubtitleList = false }
            )
        }

        if (showSubtitleOptions) {
            SubtitleOptionsDialog(
                subtitleLabel = chosenOriginal?.label,
                adjustment = chosenAdjustment,
                onApply = { adjustment ->
                    showSubtitleOptions = false
                    applySubtitleAdjustment(adjustment)
                },
                onDismiss = { showSubtitleOptions = false }
            )
        }

        if (activeError != null) {
            val retryFocusRequester = remember { FocusRequester() }
            val changeServerFocusRequester = remember { FocusRequester() }
            val backFocusRequester = remember { FocusRequester() }
            var retryFocused by remember { mutableStateOf(false) }
            var changeServerFocused by remember { mutableStateOf(false) }
            var backFocused by remember { mutableStateOf(false) }
            // A session error from the app (not from a server) has no servers to choose from.
            val canChangeServer = errorMessage == null && candidateServers.isNotEmpty()

            LaunchedEffect(activeError) {
                delay(80L)
                runCatching { retryFocusRequester.requestFocus() }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(activeError, color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center)
                    playerErrorCode?.let { code ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(stringResource(R.string.player_error_code, code), color = Color.Gray, fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Surface(
                            color = Color(0xFFE50914),
                            shape = RoundedCornerShape(10.dp),
                            border = if (retryFocused) BorderStroke(2.5.dp, Color.White) else null,
                            modifier = Modifier
                                .focusRequester(retryFocusRequester)
                                .focusProperties {
                                    right = if (canChangeServer) changeServerFocusRequester else backFocusRequester
                                }
                                .onFocusChanged { retryFocused = it.isFocused }
                                .clickable {
                                    when {
                                        errorMessage != null -> onRetry()
                                        // Open the downloaded file again, not a server.
                                        streamSource == StreamSource.DOWNLOAD -> onRetry()
                                        // Every server failed: start again from the first one.
                                        allServersFailedError != null -> {
                                            serverStatuses.clear()
                                            switchToServer(0, alone = false)
                                        }
                                        // The video stopped on this server: load it again here.
                                        else -> switchToServer(selectedServerIndex)
                                    }
                                }
                        ) {
                            Text(
                                stringResource(R.string.player_retry),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                            )
                        }
                        if (canChangeServer) {
                            Surface(
                                color = if (changeServerFocused) Color(0xFF3A3A48) else Color(0xFF1F1F28),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    if (changeServerFocused) 2.5.dp else 1.dp,
                                    if (changeServerFocused) Color.White else Color.Gray
                                ),
                                modifier = Modifier
                                    .focusRequester(changeServerFocusRequester)
                                    .focusProperties {
                                        left = retryFocusRequester
                                        right = backFocusRequester
                                    }
                                    .onFocusChanged { changeServerFocused = it.isFocused }
                                    .clickable { showServerPicker = true }
                            ) {
                                Text(
                                    stringResource(R.string.player_change_server),
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                                )
                            }
                        }
                        Surface(
                            color = if (backFocused) Color(0xFF3A3A48) else Color(0xFF1F1F28),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(if (backFocused) 2.5.dp else 1.dp, if (backFocused) Color.White else Color.Gray),
                            modifier = Modifier
                                .focusRequester(backFocusRequester)
                                .focusProperties { left = if (canChangeServer) changeServerFocusRequester else retryFocusRequester }
                                .onFocusChanged { backFocused = it.isFocused }
                                .clickable { onBack() }
                        ) {
                            Text(
                                stringResource(R.string.player_back),
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        }

        if (showServerPicker) {
            ServerPickerDialog(
                servers = candidateServers.map { it.name },
                currentIndex = selectedServerIndex,
                loading = racing.toSet(),
                statuses = serverStatuses,
                onSelect = { idx -> switchToServer(idx) },
                onDismiss = { showServerPicker = false }
            )
        }
    }
}

@Composable
private fun GestureBubble(
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
    label: String,
    progress: Float? = null
) {
    Surface(color = Color.Black.copy(alpha = 0.6f), shape = RoundedCornerShape(14.dp), modifier = modifier) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            icon()
            Spacer(Modifier.height(4.dp))
            Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (progress != null) {
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.25f))
                ) {
                    Box(Modifier.fillMaxWidth(progress).height(4.dp).background(Color(0xFFE50914)))
                }
            }
        }
    }
}

@Composable
private fun VerticalLevelIndicator(modifier: Modifier, isBrightness: Boolean, level: Float) {
    Surface(color = Color.Black.copy(alpha = 0.6f), shape = RoundedCornerShape(22.dp), modifier = modifier) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("${(level * 100).roundToInt()}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .height(140.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.25f)),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(Modifier.fillMaxWidth().fillMaxHeight(level).background(Color(0xFFE50914)))
            }
            Spacer(Modifier.height(8.dp))
            Icon(
                if (isBrightness) Icons.Default.BrightnessMedium else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = stringResource(
                    if (isBrightness) R.string.player_brightness else R.string.player_volume,
                    (level * 100).roundToInt()
                ),
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun PlayerInfoPanel(info: PlayerInfo, provider: String?, onClose: () -> Unit) {
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { closeFocus.requestFocus() }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val panelWidth = (maxWidth * 0.45f).coerceIn(280.dp, 460.dp)
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(panelWidth)
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f), Color.Black.copy(alpha = 0.95f))
                    )
                )
                // Taps inside the panel do not reach the player behind it.
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 56.dp, end = 24.dp, top = 20.dp, bottom = 20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        info.title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        modifier = Modifier.weight(1f)
                    )
                    FocusablePlayerIcon(
                        onClick = onClose,
                        shape = CircleShape,
                        modifier = Modifier.size(40.dp).focusRequester(closeFocus)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.player_info_close), tint = Color.White)
                    }
                }
                if (!info.episodeLabel.isNullOrBlank()) {
                    Text(info.episodeLabel, color = Color.LightGray, fontSize = 13.sp)
                }
                Spacer(Modifier.height(8.dp))
                val facts = listOfNotNull(
                    info.year.takeIf { it.isNotBlank() },
                    info.rating.takeIf { it > 0 }?.let { stringResource(R.string.player_info_rating, String.format("%.1f", it)) },
                    info.runtimeMinutes?.takeIf { it > 0 }?.let { stringResource(R.string.player_info_runtime, it) }
                )
                if (facts.isNotEmpty()) {
                    Text(facts.joinToString("  •  "), color = Color(0xFFFFD54F), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                if (info.genres.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(info.genres.joinToString(", "), color = Color.LightGray, fontSize = 12.sp)
                }
                if (!provider.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.player_info_provider, provider), color = Color.Gray, fontSize = 12.sp)
                }
                if (info.overview.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(info.overview, color = Color(0xFFE0E0E6), fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
        }
    }
}

private fun currentSystemBrightness(context: android.content.Context): Float =
    runCatching {
        android.provider.Settings.System.getInt(
            context.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS
        ) / 255f
    }.getOrDefault(0.5f).coerceIn(0f, 1f)

@Composable
private fun FocusablePlayerIcon(
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    defaultColor: Color = Color.Transparent,
    content: @Composable () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    Surface(
        color = if (isFocused && defaultColor == Color.Transparent) Color.White.copy(alpha = 0.22f) else defaultColor,
        shape = shape,
        border = if (isFocused) BorderStroke(2.dp, Color.White) else null,
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun FocusablePlayerPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Transparent,
    content: @Composable () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    Surface(
        color = if (isFocused) Color.White.copy(alpha = 0.22f) else containerColor,
        shape = RoundedCornerShape(8.dp),
        border = if (isFocused) BorderStroke(1.5.dp, Color.White) else null,
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            content()
        }
    }
}

@Composable
private fun ChangeServerPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    FocusablePlayerPill(onClick = onClick, modifier = modifier, containerColor = Color.White.copy(alpha = 0.12f)) {
        Icon(Icons.Default.Dns, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.player_change_server), color = Color.White, fontSize = 13.sp)
    }
}

/** Lists this session's servers with what happened on each, so the viewer can pick one. */
@Composable
private fun ServerPickerDialog(
    servers: List<String>,
    currentIndex: Int,
    loading: Set<Int>,
    statuses: Map<Int, ServerStatus>,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val currentFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { currentFocus.requestFocus() }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = Color(0xFF181822),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.width(360.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(stringResource(R.string.player_server_picker_title), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.player_server_picker_hint), color = Color.Gray, fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                // Not lazy: every row must exist so the current server can take focus.
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    servers.forEachIndexed { idx, label ->
                        val isCurrent = idx == currentIndex
                        val (statusRes, statusColor) = when (statuses[idx]) {
                            null -> if (idx in loading) R.string.player_server_status_loading to Color.LightGray
                                else R.string.player_server_status_untried to Color.Gray
                            ServerStatus.WORKED -> (if (isCurrent) R.string.player_server_status_playing
                                else R.string.player_server_status_worked) to Color(0xFF66BB6A)
                            ServerStatus.TIMED_OUT -> (if (idx in loading) R.string.player_server_status_slow_loading
                                else R.string.player_server_status_slow) to Color(0xFFFFB74D)
                            ServerStatus.FAILED -> R.string.player_server_status_failed to Color(0xFFEF5350)
                        }
                        var itemFocused by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (isCurrent) Modifier.focusRequester(currentFocus) else Modifier)
                                .background(
                                    if (itemFocused) Color.White.copy(alpha = 0.18f) else Color.Transparent,
                                    RoundedCornerShape(8.dp)
                                )
                                .onFocusChanged { itemFocused = it.isFocused }
                                .focusable()
                                .onKeyEvent { ev ->
                                    if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                                        (ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                                            ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_ENTER)
                                    ) {
                                        onSelect(idx)
                                        true
                                    } else false
                                }
                                .clickable { onSelect(idx) }
                                .padding(vertical = 8.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isCurrent,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(selectedColor = Color(0xFFE50914))
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(label, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(stringResource(statusRes), color = statusColor, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackPickerOverlay(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    extraActionLabel: String? = null,
    onExtraAction: (() -> Unit)? = null,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val firstItemFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { firstItemFocus.requestFocus() }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = Color(0xFF181822),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.width(340.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(10.dp))
                // On a phone held sideways the list shrinks, so the buttons below stay on screen.
                LazyColumn(modifier = Modifier.weight(1f, fill = false).heightIn(max = 210.dp)) {
                    itemsIndexed(items) { idx, label ->
                        var itemFocused by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (idx == 0) Modifier.focusRequester(firstItemFocus) else Modifier)
                                .background(
                                    if (itemFocused) Color.White.copy(alpha = 0.18f) else Color.Transparent,
                                    RoundedCornerShape(8.dp)
                                )
                                .onFocusChanged { itemFocused = it.isFocused }
                                .focusable()
                                .onKeyEvent { ev ->
                                    if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                                        (ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                                            ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_ENTER)
                                    ) {
                                        onSelect(idx)
                                        true
                                    } else false
                                }
                                .clickable { onSelect(idx) }
                                .padding(vertical = 8.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = idx == selectedIndex,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(selectedColor = Color(0xFFE50914))
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(label, color = Color.White, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (extraActionLabel != null && onExtraAction != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onExtraAction,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(extraActionLabel, color = Color.White, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/**
 * Timing for the chosen subtitle. Changes apply when the viewer presses Apply, because each
 * change reloads the video at the current position.
 */
@Composable
private fun SubtitleOptionsDialog(
    subtitleLabel: String?,
    adjustment: SubtitleAdjustment,
    onApply: (SubtitleAdjustment) -> Unit,
    onDismiss: () -> Unit
) {
    var offsetMs by remember { mutableLongStateOf(adjustment.offsetMs) }
    var speed by remember { mutableStateOf(adjustment.speed) }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { firstFocus.requestFocus() }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = Color(0xFF181822),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.width(360.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(stringResource(R.string.player_subtitle_options_title), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                if (subtitleLabel == null) {
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.player_subtitle_options_none), color = Color.LightGray, fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    OptionButton(stringResource(R.string.player_close), Modifier.focusRequester(firstFocus).fillMaxWidth(), onClick = onDismiss)
                    return@Column
                }
                Text(subtitleLabel, color = Color.Gray, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // The settings scroll; Reset and Apply stay on screen below them.
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {

                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.player_subtitle_delay), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OptionButton("−", Modifier.focusRequester(firstFocus).width(56.dp)) { offsetMs -= SUBTITLE_DELAY_STEP_MS }
                    Text(
                        stringResource(R.string.player_subtitle_delay_value, "%+.1f".format(offsetMs / 1000.0)),
                        color = Color.White,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    OptionButton("+", Modifier.width(56.dp)) { offsetMs += SUBTITLE_DELAY_STEP_MS }
                }
                Text(stringResource(R.string.player_subtitle_delay_hint), color = Color.Gray, fontSize = 11.sp)

                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.player_subtitle_speed), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                listOf(
                    SubtitleSpeed.NORMAL to R.string.player_subtitle_speed_normal,
                    SubtitleSpeed.SLOWER to R.string.player_subtitle_speed_slower,
                    SubtitleSpeed.FASTER to R.string.player_subtitle_speed_faster
                ).forEach { (option, label) ->
                    OptionRow(stringResource(label), selected = speed == option) { speed = option }
                }
                }

                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptionButton(stringResource(R.string.player_subtitle_reset), Modifier.weight(1f)) {
                        offsetMs = 0L
                        speed = SubtitleSpeed.NORMAL
                    }
                    OptionButton(stringResource(R.string.player_subtitle_apply), Modifier.weight(1f), primary = true) {
                        onApply(adjustment.copy(offsetMs = offsetMs, speed = speed))
                    }
                }
            }
        }
    }
}

private class SubtitleMenuItem(
    val icon: ImageVector,
    val title: String,
    val summary: String?,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

/** The short menu behind the subtitle button. */
@Composable
private fun SubtitleMenuDialog(items: List<SubtitleMenuItem>, onDismiss: () -> Unit) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { firstFocus.requestFocus() }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = Color(0xFF181822),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.width(340.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    stringResource(R.string.player_subtitle_menu_title),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
                items.forEachIndexed { idx, item ->
                    var focused by remember { mutableStateOf(false) }
                    val alpha = if (item.enabled) 1f else 0.45f
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier)
                            .padding(horizontal = 8.dp)
                            .background(if (focused) Color.White.copy(alpha = 0.18f) else Color.Transparent, RoundedCornerShape(8.dp))
                            .onFocusChanged { focused = it.isFocused }
                            .clickable(enabled = item.enabled) { item.onClick() }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(item.icon, contentDescription = null, tint = Color.White.copy(alpha = alpha), modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(item.title, color = Color.White.copy(alpha = alpha), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            item.summary?.let {
                                Text(it, color = Color.Gray.copy(alpha = alpha), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Time, progress line and length, shown after a remote arrow seek. */
@Composable
private fun SeekPreviewBar(position: Long, duration: Long, bufferedPosition: Long) {
    val progress = if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val loaded = loadedFraction(bufferedPosition, duration)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
            .padding(horizontal = 32.dp, vertical = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(formatTime(position), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.28f))
        ) {
            Box(Modifier.fillMaxWidth(loaded).height(4.dp).background(LOADED_COLOR))
            Box(Modifier.fillMaxWidth(progress).height(4.dp).background(Color(0xFFE50914)))
        }
        Text(formatTime(duration), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

/** White text on a dark box with a black outline, at a fixed size. */
@OptIn(UnstableApi::class)
private fun SubtitleView.styleSubtitles() {
    setStyle(
        CaptionStyleCompat(
            android.graphics.Color.WHITE,
            android.graphics.Color.argb(150, 0, 0, 0),
            android.graphics.Color.TRANSPARENT,
            CaptionStyleCompat.EDGE_TYPE_OUTLINE,
            android.graphics.Color.BLACK,
            null
        )
    )
    setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
}

/** Subtitle text with its <i>, <b> and <font> tags as styles. {\an8}-style tags are dropped. */
private fun subtitleSpans(text: String): CharSequence =
    HtmlCompat.fromHtml(
        text.replace(Regex("""\{\\[^}]*\}"""), "").replace("\n", "<br>"),
        HtmlCompat.FROM_HTML_MODE_LEGACY
    ).trim()

/** The loaded part of the seek bar: lighter than the track, under the red watched part. */
private val LOADED_COLOR = Color.White.copy(alpha = 0.55f)

/** How much of the video is loaded, 0..1; 0 while the length is not known. */
private fun loadedFraction(bufferedPosition: Long, duration: Long): Float =
    if (duration > 0L) (bufferedPosition.toFloat() / duration).coerceIn(0f, 1f) else 0f

@Composable
private fun OptionButton(label: String, modifier: Modifier = Modifier, primary: Boolean = false, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        color = when {
            primary -> Color(0xFFE50914)
            focused -> Color(0xFF3A3A48)
            else -> Color(0xFF26262F)
        },
        shape = RoundedCornerShape(8.dp),
        border = if (focused) BorderStroke(2.dp, Color.White) else null,
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
    ) {
        Text(
            label,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp)
        )
    }
}

@Composable
private fun OptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (focused) Color.White.copy(alpha = 0.18f) else Color.Transparent, RoundedCornerShape(8.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = Color(0xFFE50914))
        )
        Spacer(Modifier.width(8.dp))
        Text(label, color = Color.White, fontSize = 13.sp)
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}

/**
 * How much video the player keeps loaded. ExoPlayer's default loads 50 s ahead and drops what
 * has played, so each 10 s rewind loaded the video again. This loads up to 3 minutes ahead,
 * keeps the last 30 s, and holds no more than a third of the app's memory limit (between 32
 * and 128 MB): Android TV boxes have little memory.
 */
@OptIn(UnstableApi::class)
private fun bufferControl(context: android.content.Context): DefaultLoadControl {
    val memoryClassMb = (context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager)
        ?.memoryClass ?: 128
    val targetBytes = (memoryClassMb / 3).coerceIn(32, 128) * 1024 * 1024
    return DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            /* minBufferMs = */ 120_000,
            /* maxBufferMs = */ 180_000,
            DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_MS,
            DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS
        )
        .setBackBuffer(/* backBufferDurationMs = */ 30_000, /* retainBackBufferFromKeyframe = */ true)
        .setTargetBufferBytes(targetBytes)
        .setPrioritizeTimeOverSizeThresholds(false)
        .build()
}

/** Where a race of servers starts. [alone] loads just that server, as when the viewer picks it. */
private data class RaceRequest(val from: Int, val alone: Boolean = false, val nonce: Int = 0)
