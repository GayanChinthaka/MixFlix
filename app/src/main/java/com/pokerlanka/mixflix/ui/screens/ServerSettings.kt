package com.pokerlanka.mixflix.ui.screens

import com.pokerlanka.mixflix.ui.components.focusOutline
import android.os.SystemClock
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.network.ConnectivityCheck
import com.pokerlanka.mixflix.core.player.SnifferHandle
import com.pokerlanka.mixflix.core.player.StreamKind
import com.pokerlanka.mixflix.core.player.StreamProbe
import com.pokerlanka.mixflix.core.player.configureAdBlockedSnifferWebView
import com.pokerlanka.mixflix.core.servers.ServerList
import com.pokerlanka.mixflix.core.servers.ServerMode
import com.pokerlanka.mixflix.core.servers.ServerRanker
import com.pokerlanka.mixflix.core.servers.ServerStats
import com.pokerlanka.mixflix.core.servers.StreamServer
import com.pokerlanka.mixflix.core.settings.UserSettings
import com.pokerlanka.mixflix.core.util.AppLog
import com.pokerlanka.mixflix.ui.theme.AppGold
import com.pokerlanka.mixflix.ui.theme.AppSuccess
import com.pokerlanka.mixflix.ui.theme.MoviepireRed
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/** What the server test loads on every server: Fight Club (TMDB 550) and Game of Thrones S1 E1 (TMDB 1399), which every server has. */
private const val TEST_FILM_ID = 550
private const val TEST_SERIES_ID = 1399
private const val FILM = "film"
private const val EPISODE = "episode"

/** One try in the server test: a server and what it loads, as "serverId|film" or "serverId|episode". */
private fun testJob(serverId: String, part: String) = "$serverId|$part"
private fun serverOf(job: String) = job.substringBefore('|')
private fun partOf(job: String) = job.substringAfter('|')

/** How long the test gives each server to find the video. */
private const val TEST_TIMEOUT_MS = 20_000L

/** The short line under Settings > Servers on the main Settings page. */
@Composable
internal fun serverModeSummary(settings: UserSettings, servers: List<StreamServer>): String = when (settings.serverMode) {
    ServerMode.BEST -> stringResource(R.string.settings_server_mode_best)
    ServerMode.STABLE -> stringResource(R.string.settings_server_mode_stable)
    ServerMode.FASTEST -> stringResource(R.string.settings_server_mode_fastest)
    ServerMode.MANUAL -> servers.firstOrNull { it.id == settings.manualServerId }?.name
        ?.let { stringResource(R.string.settings_server_mode_manual_summary, it) }
        ?: stringResource(R.string.settings_server_mode_best)
}

/**
 * Settings > Servers: how the player orders servers, the servers in that order with how each
 * did on this device, and a test that tries every server on one film and one episode.
 */
@Composable
internal fun ServersSettingsSubScreen(
    settings: UserSettings,
    serverList: ServerList,
    stats: Map<String, ServerStats>,
    isTv: Boolean,
    onBack: () -> Unit,
    onSetMode: (ServerMode) -> Unit,
    onChooseServer: (String) -> Unit,
    onTestResult: (serverId: String, foundAfterMs: Long?) -> Unit,
    onClearStats: () -> Unit
) {
    val servers = serverList.servers
    val ordered = remember(servers, stats, settings.serverMode, settings.manualServerId) {
        ServerRanker.rank(servers, stats, settings.serverMode, settings.manualServerId)
    }
    val now = System.currentTimeMillis()

    // The server test, by job (see [testJob]): waiting, loading now, and what each found in this run.
    var testing by remember { mutableStateOf(false) }
    val waiting = remember { mutableStateListOf<String>() }
    val running = remember { mutableStateListOf<String>() }
    val startedAt = remember { mutableStateMapOf<String, Long>() }
    val results = remember { mutableStateMapOf<String, Long?>() }
    val latestOnTestResult by rememberUpdatedState(onTestResult)
    val parallel = if (isTv) 2 else 3
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // The last run stopped because the internet was down; nothing from it was recorded.
    var stoppedOffline by remember { mutableStateOf(false) }

    fun finish(job: String, foundAfterMs: Long?) {
        if (!running.remove(job)) return
        results[job] = foundAfterMs
        AppLog.i(
            "Server test: ${serverOf(job)} ${partOf(job)} " +
                (foundAfterMs?.let { "found the video in $it ms" } ?: "found no video")
        )
        latestOnTestResult(serverOf(job), foundAfterMs)
    }

    /**
     * A page failed with an error a dropped connection also gives. Without internet every
     * server would fail the same way, so the test stops and records nothing.
     */
    fun onNetworkError(job: String, reason: String) {
        scope.launch {
            if (job !in running) return@launch
            if (ConnectivityCheck.isOnline(context)) {
                finish(job, null)
            } else {
                AppLog.w("Server test stopped: no internet ($reason)")
                waiting.clear()
                running.clear()
                testing = false
                stoppedOffline = true
            }
        }
    }

    /** A server gave an address: it counts only if the address starts like a playlist or a video file. */
    fun checkFound(job: String, stream: com.pokerlanka.mixflix.core.model.StreamResult, foundAfterMs: Long) {
        scope.launch {
            val probe = StreamProbe.probe(stream)
            if (probe.kind == StreamKind.OTHER) {
                AppLog.w(
                    "Server test: ${serverOf(job)} ${partOf(job)} gave an address that is not a video (HTTP ${probe.status}, " +
                        "${probe.contentType}, \"${probe.start}\"): ${stream.streamUrl.take(120)}"
                )
            }
            finish(job, foundAfterMs.takeIf { probe.kind != StreamKind.OTHER })
        }
    }

    LaunchedEffect(testing, running.size, waiting.size) {
        if (!testing) return@LaunchedEffect
        while (running.size < parallel && waiting.isNotEmpty()) {
            val id = waiting.removeAt(0)
            startedAt[id] = SystemClock.elapsedRealtime()
            running.add(id)
        }
        if (running.isEmpty() && waiting.isEmpty()) {
            testing = false
            AppLog.i("Server test done: ${results.count { it.value != null }} of ${results.size} tries found the video")
        }
    }

    SubScreenScaffold(title = stringResource(R.string.settings_section_servers), onBack = onBack) {
        Box(Modifier.fillMaxSize()) {
            // The test's hidden pages, outside the list so scrolling does not close them.
            running.toList().forEach { id ->
                val server = servers.firstOrNull { it.id == serverOf(id) }?.let {
                    if (partOf(id) == FILM) it.forTitle(MediaType.MOVIE, TEST_FILM_ID)
                    else it.forTitle(MediaType.TV, TEST_SERIES_ID, season = 1, episode = 1)
                }
                val started = startedAt[id]
                key(id, started) {
                    if (server == null || started == null) {
                        LaunchedEffect(Unit) { finish(id, null) }
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    layoutParams = FrameLayout.LayoutParams(1, 1)
                                    tag = configureAdBlockedSnifferWebView(
                                        webView = this,
                                        server = server,
                                        onStreamDetected = { stream -> checkFound(id, stream, SystemClock.elapsedRealtime() - started) },
                                        onLoadError = { reason ->
                                            if (ConnectivityCheck.isNetworkError(reason)) onNetworkError(id, reason) else finish(id, null)
                                        }
                                    )
                                    // The sniffer's black background showed over the whole Settings
                                    // screen, not just its 1-pixel view, while a test ran.
                                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                                }
                            },
                            onRelease = { webView -> (webView.tag as? SnifferHandle)?.release() },
                            modifier = Modifier.size(1.dp)
                        )
                        LaunchedEffect(Unit) {
                            delay(TEST_TIMEOUT_MS)
                            finish(id, null)
                        }
                    }
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    SectionCard(stringResource(R.string.settings_server_mode_title)) {
                        Text(stringResource(R.string.settings_server_mode_desc), color = TextMuted, fontSize = 12.sp, lineHeight = 16.sp)
                        Spacer(Modifier.height(6.dp))
                        listOf(
                            Triple(ServerMode.BEST, R.string.settings_server_mode_best, R.string.settings_server_mode_best_desc),
                            Triple(ServerMode.STABLE, R.string.settings_server_mode_stable, R.string.settings_server_mode_stable_desc),
                            Triple(ServerMode.FASTEST, R.string.settings_server_mode_fastest, R.string.settings_server_mode_fastest_desc),
                            Triple(ServerMode.MANUAL, R.string.settings_server_mode_manual, R.string.settings_server_mode_manual_desc)
                        ).forEach { (mode, title, desc) ->
                            // Choosing a server is done in the list below; this row picks the first one.
                            val select = {
                                if (mode == ServerMode.MANUAL) onChooseServer(settings.manualServerId ?: ordered.first().id)
                                else onSetMode(mode)
                            }
                            OptionRow(
                                selected = settings.serverMode == mode,
                                title = stringResource(title),
                                description = stringResource(desc),
                                onClick = select
                            )
                        }
                    }
                }
                item {
                    SectionCard(stringResource(R.string.settings_server_test_title)) {
                        Text(stringResource(R.string.settings_server_test_desc), color = TextMuted, fontSize = 12.sp, lineHeight = 16.sp)
                        if (stoppedOffline) {
                            Spacer(Modifier.height(8.dp))
                            Text(stringResource(R.string.settings_server_test_offline), color = AppGold, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                        Spacer(Modifier.height(10.dp))
                        if (testing) {
                            val done = results.size
                            Text(
                                stringResource(R.string.settings_server_test_running, done, done + running.size + waiting.size),
                                color = TextSecondary,
                                fontSize = 14.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = {
                                waiting.clear()
                                running.clear()
                                testing = false
                            }) {
                                Text(stringResource(R.string.settings_server_test_stop), color = TextPrimary)
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = {
                                        stoppedOffline = false
                                        results.clear()
                                        waiting.clear()
                                        waiting.addAll(ordered.flatMap { listOf(testJob(it.id, FILM), testJob(it.id, EPISODE)) })
                                        testing = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed),
                                    modifier = Modifier.focusOutline(ButtonDefaults.shape)
                                ) {
                                    Text(stringResource(R.string.settings_server_test_start))
                                }
                                OutlinedButton(onClick = {
                                    results.clear()
                                    onClearStats()
                                }) {
                                    Text(stringResource(R.string.settings_server_clear), color = TextPrimary)
                                }
                            }
                        }
                    }
                }
                item {
                    SectionCard(stringResource(R.string.settings_server_list_title)) {
                        Text(
                            stringResource(R.string.settings_server_list_desc, serverList.version, servers.size),
                            color = TextMuted,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        ordered.forEach { server ->
                            val s = stats[server.id]
                            val chosen = settings.serverMode == ServerMode.MANUAL && settings.manualServerId == server.id
                            val testLine = testLine(server.id, running, waiting, results)
                            OptionRow(
                                selected = chosen,
                                title = server.name,
                                description = statsLine(s, now),
                                extra = testLine,
                                onClick = { onChooseServer(server.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** This run's result for [serverId]: the film and the episode, or null when the test has not reached it. */
@Composable
private fun testLine(
    serverId: String,
    running: List<String>,
    waiting: List<String>,
    results: Map<String, Long?>
): Pair<String, Color>? {
    val jobs = listOf(testJob(serverId, FILM), testJob(serverId, EPISODE))
    if (jobs.none { it in running || it in waiting || it in results }) return null
    if (jobs.all { it in waiting }) return stringResource(R.string.settings_server_test_waiting) to TextMuted
    val noVideo = stringResource(R.string.settings_server_test_none)
    val parts = jobs.map { job ->
        when {
            job in results -> results[job]?.let { stringResource(R.string.settings_server_test_seconds, seconds(it)) } ?: noVideo
            else -> "…"
        }
    }
    val color = when {
        jobs.any { results[it] != null } -> AppSuccess
        jobs.all { it in results } -> AppGold
        else -> TextSecondary
    }
    return stringResource(R.string.settings_server_test_result, parts[0], parts[1]) to color
}

@Composable
private fun statsLine(s: ServerStats?, now: Long): String = when {
    s == null || s.attempts == 0 -> stringResource(R.string.settings_server_untried)
    s.isResting(now) -> stringResource(R.string.settings_server_resting, s.failuresInRow)
    s.successes == 0 -> stringResource(R.string.settings_server_stats_none, s.attempts)
    else -> stringResource(R.string.settings_server_stats, s.successes, s.attempts, seconds(s.averageMs))
}

private fun seconds(ms: Long): String = String.format(Locale.getDefault(), "%.1f", ms / 1000.0)

@Composable
private fun OptionRow(
    selected: Boolean,
    title: String,
    description: String,
    extra: Pair<String, Color>? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = MoviepireRed)
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(description, color = TextMuted, fontSize = 12.sp, lineHeight = 16.sp)
            if (extra != null) Text(extra.first, color = extra.second, fontSize = 12.sp)
        }
    }
}
