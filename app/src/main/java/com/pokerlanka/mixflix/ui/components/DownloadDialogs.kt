package com.pokerlanka.mixflix.ui.components

import android.os.SystemClock
import android.text.format.Formatter
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.download.QualityOption
import com.pokerlanka.mixflix.core.model.StreamResult
import com.pokerlanka.mixflix.core.player.SnifferHandle
import com.pokerlanka.mixflix.core.servers.PlayerServer
import com.pokerlanka.mixflix.core.player.configureAdBlockedSnifferWebView
import com.pokerlanka.mixflix.core.util.AppLog
import com.pokerlanka.mixflix.ui.theme.AppSurface
import com.pokerlanka.mixflix.ui.theme.MoviepireRed
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.ui.theme.TextSecondary
import com.pokerlanka.mixflix.ui.viewmodel.DOWNLOAD_SPACE_MARGIN_BYTES
import com.pokerlanka.mixflix.ui.viewmodel.PrepareState
import com.pokerlanka.mixflix.ui.viewmodel.SeasonStep
import kotlinx.coroutines.delay

/** How many servers load side by side while a download looks for the video. */
private const val FIND_RACE_SIZE = 2

/** Shows the dialog for the step [state] is at. Nothing when it is null. */
@Composable
fun DownloadPrepareHost(
    state: PrepareState?,
    streamTimeoutSeconds: Int,
    onStreamFound: (StreamResult, String?) -> Unit,
    onFindFailed: () -> Unit,
    onSelectQuality: (QualityOption) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    when (state) {
        null -> Unit
        is PrepareState.Finding -> FindingDialog(state, streamTimeoutSeconds, onStreamFound, onFindFailed, onDismiss)
        is PrepareState.Checking -> ProgressDialog(stringResource(R.string.download_prepare_checking), state.step, onDismiss)
        is PrepareState.ChooseQuality -> QualityDialog(state, onSelectQuality, onConfirm, onDismiss)
        is PrepareState.Failed -> AlertDialog(
            onDismissRequest = onDismiss,
            text = {
                Text(
                    if (state.detail != null) stringResource(state.messageRes, state.detail) else stringResource(state.messageRes),
                    color = TextPrimary
                )
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) } },
            containerColor = AppSurface
        )
    }
}

/**
 * Looks for the video the way the player does: hidden pages load [servers] side by side,
 * [raceSize] at a time; the first to give the video wins, and a slow or failing server
 * makes way for the next. [onFailed] when none gave it. Shows nothing; keyed by [job].
 */
@Composable
fun StreamFinder(
    job: Any,
    servers: List<PlayerServer>,
    timeoutSeconds: Int,
    raceSize: Int,
    onFound: (StreamResult, String?) -> Unit,
    onFailed: () -> Unit,
    /** The servers loading now, and how many were tried. */
    onProgress: (names: String, tried: Int) -> Unit = { _, _ -> }
) {
    val latestOnFound by rememberUpdatedState(onFound)
    val latestOnFailed by rememberUpdatedState(onFailed)
    val latestOnProgress by rememberUpdatedState(onProgress)
    var nextIndex by remember(job) { mutableIntStateOf(0) }
    val racing = remember(job) { mutableStateListOf<Int>() }
    val startedAt = remember(job) { mutableStateMapOf<Int, Long>() }
    var found by remember(job) { mutableStateOf(false) }

    fun topUp() {
        while (racing.size < raceSize && nextIndex < servers.size) {
            startedAt[nextIndex] = SystemClock.elapsedRealtime()
            racing.add(nextIndex)
            nextIndex++
        }
        if (racing.isEmpty() && !found) latestOnFailed()
    }

    fun drop(index: Int, reason: String) {
        if (index !in racing || found) return
        AppLog.w("Download: no video from ${servers[index].name}: $reason")
        racing.remove(index)
        topUp()
    }

    LaunchedEffect(job) { topUp() }
    val names = racing.mapNotNull { servers.getOrNull(it)?.name }.joinToString(", ")
    LaunchedEffect(names, nextIndex) { latestOnProgress(names, nextIndex.coerceAtMost(servers.size)) }

    // The hidden pages: 1 dp each, closed when they leave the race.
    Box(modifier = Modifier.size(1.dp)) {
        racing.toList().forEach { index ->
            val server = servers.getOrNull(index) ?: return@forEach
            key(index, startedAt[index]) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(1, 1)
                            tag = configureAdBlockedSnifferWebView(
                                webView = this,
                                server = server,
                                onStreamDetected = { stream ->
                                    if (!found && index in racing) {
                                        found = true
                                        AppLog.i("Download: found the video on ${server.name}")
                                        latestOnFound(stream, server.id)
                                    }
                                },
                                onLoadError = { reason -> drop(index, reason) }
                            )
                        }
                    },
                    onRelease = { (it.tag as? SnifferHandle)?.release() },
                    modifier = Modifier.size(1.dp)
                )
                LaunchedEffect(Unit) {
                    delay(timeoutSeconds.coerceAtLeast(10) * 1000L)
                    drop(index, "no video within ${timeoutSeconds}s")
                }
            }
        }
    }
}

@Composable
private fun FindingDialog(
    state: PrepareState.Finding,
    timeoutSeconds: Int,
    onFound: (StreamResult, String?) -> Unit,
    onFailed: () -> Unit,
    onCancel: () -> Unit
) {
    var names by remember(state) { mutableStateOf("") }
    var tried by remember(state) { mutableIntStateOf(0) }
    Dialog(onDismissRequest = onCancel) {
        Surface(color = AppSurface, shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MoviepireRed)
                Spacer(Modifier.height(16.dp))
                state.step?.let { SeasonStepLine(it) }
                Text(
                    stringResource(R.string.download_prepare_finding, names, tried, state.servers.size),
                    color = TextPrimary,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onCancel) { Text(stringResource(R.string.player_cancel), color = TextSecondary) }
                StreamFinder(
                    job = state,
                    servers = state.servers,
                    timeoutSeconds = timeoutSeconds,
                    raceSize = FIND_RACE_SIZE,
                    onFound = onFound,
                    onFailed = onFailed,
                    onProgress = { n, t -> names = n; tried = t }
                )
            }
        }
    }
}

/** "Episode 3 of 10" above the progress text of a season download. */
@Composable
private fun SeasonStepLine(step: SeasonStep) {
    Text(
        stringResource(R.string.download_season_step, step.number, step.total),
        color = TextPrimary,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold
    )
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun ProgressDialog(text: String, step: SeasonStep?, onCancel: () -> Unit) {
    Dialog(onDismissRequest = onCancel) {
        Surface(color = AppSurface, shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MoviepireRed)
                Spacer(Modifier.height(16.dp))
                step?.let { SeasonStepLine(it) }
                Text(text, color = TextPrimary, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onCancel) { Text(stringResource(R.string.player_cancel), color = TextSecondary) }
            }
        }
    }
}

@Composable
private fun QualityDialog(
    state: PrepareState.ChooseQuality,
    onSelect: (QualityOption) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    val needed = state.selected.estimatedBytes
    val fits = needed <= 0 || needed + DOWNLOAD_SPACE_MARGIN_BYTES <= state.freeBytes
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.download_prepare_quality_title), color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                state.options.forEach { option ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(option) }
                            .padding(vertical = 4.dp)
                    ) {
                        RadioButton(
                            selected = option == state.selected,
                            onClick = { onSelect(option) },
                            colors = RadioButtonDefaults.colors(selectedColor = MoviepireRed)
                        )
                        Spacer(Modifier.width(4.dp))
                        Column {
                            Text(
                                if (option.height > 0) "${option.height}p" else stringResource(R.string.downloads_quality_original),
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                if (option.estimatedBytes > 0) stringResource(R.string.download_prepare_size, size(option.estimatedBytes))
                                else stringResource(R.string.download_prepare_size_unknown),
                                color = TextMuted,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (state.episodeCount > 1) {
                    // A season download: this quality is for every episode.
                    val count = state.episodeCount
                    val season = state.target.season
                    Text(
                        if (needed > 0) pluralStringResource(R.plurals.download_season_quality_total, count, count, season, size(needed * count))
                        else pluralStringResource(R.plurals.download_season_quality_count, count, count, season),
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    if (fits) stringResource(R.string.download_prepare_free_space, size(state.freeBytes))
                    else stringResource(R.string.download_prepare_no_space, size(needed), size(state.freeBytes)),
                    color = if (fits) TextSecondary else MoviepireRed,
                    fontSize = 13.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = fits) {
                Text(stringResource(R.string.download_prepare_start), color = if (fits) MoviepireRed else TextMuted, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.player_cancel), color = TextSecondary) } },
        containerColor = AppSurface
    )
}
