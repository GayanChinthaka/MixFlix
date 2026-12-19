package com.pokerlanka.mixflix.ui.screens

import com.pokerlanka.mixflix.ui.components.focusOutline
import android.os.SystemClock
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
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
import com.pokerlanka.mixflix.core.player.StreamSpeed
import com.pokerlanka.mixflix.core.servers.ServerHealth
import com.pokerlanka.mixflix.core.player.configureAdBlockedSnifferWebView
import com.pokerlanka.mixflix.core.servers.ServerList
import com.pokerlanka.mixflix.core.servers.ServerMode
import com.pokerlanka.mixflix.core.servers.ServerRanker
import com.pokerlanka.mixflix.core.servers.ServerStats
import com.pokerlanka.mixflix.core.servers.StreamServer
import com.pokerlanka.mixflix.core.settings.UserSettings
import com.pokerlanka.mixflix.core.util.AppLog
import com.pokerlanka.mixflix.ui.theme.AppGold
import com.pokerlanka.mixflix.ui.theme.AppInfo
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

/** One try in this run: the time to find the video (null: none found), and how fast it downloaded. */
private data class TestTry(val foundAfterMs: Long?, val kbps: Long? = null)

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
    onTestResult: (serverId: String, foundAfterMs: Long?, kbps: Long?) -> Unit,
    onClearStats: () -> Unit
) {
    val servers = serverList.servers
    val ordered = remember(servers, stats, settings.serverMode, settings.manualServerId) {
        ServerRanker.rank(servers, stats, settings.serverMode, settings.manualServerId)
    }
    val now = System.currentTimeMillis()

    // The server test, by job (see [testJob]): waiting, loading now, video found and its speed
    // being measured, and what each found in this run.
    var testing by remember { mutableStateOf(false) }
    val waiting = remember { mutableStateListOf<String>() }
    val running = remember { mutableStateListOf<String>() }
    val measuring = remember { mutableStateListOf<String>() }
    val startedAt = remember { mutableStateMapOf<String, Long>() }
    val results = remember { mutableStateMapOf<String, TestTry>() }
    // The list keeps its order while a test runs, so rows do not jump under the remote's
    // selection; it sorts again when the test ends.
    var orderDuringTest by remember { mutableStateOf<List<StreamServer>?>(null) }
    val shown = orderDuringTest ?: ordered
    val latestOnTestResult by rememberUpdatedState(onTestResult)
    val parallel = if (isTv) 2 else 3
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // The last run stopped because the internet was down; nothing from it was recorded.
    var stoppedOffline by remember { mutableStateOf(false) }

    fun finish(job: String, foundAfterMs: Long?, kbps: Long? = null) {
        if (!running.remove(job) && !measuring.remove(job)) return
        results[job] = TestTry(foundAfterMs, kbps)
        AppLog.i(
            "Server test: ${serverOf(job)} ${partOf(job)} " +
                (foundAfterMs?.let { "found the video in $it ms" } ?: "found no video") +
                (kbps?.let { ", video at $it kbit/s" } ?: "")
        )
        latestOnTestResult(serverOf(job), foundAfterMs, kbps)
    }

    fun stopTest() {
        waiting.clear()
        running.clear()
        measuring.clear()
        testing = false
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
                stopTest()
                stoppedOffline = true
            }
        }
    }

    /**
     * A server gave an address: it counts only if the address starts like a playlist or a video
     * file. Its page closes, and the video's speed is measured. The time limit no longer applies.
     */
    fun checkFound(job: String, stream: com.pokerlanka.mixflix.core.model.StreamResult, foundAfterMs: Long) {
        if (!running.remove(job)) return
        measuring.add(job)
        scope.launch {
            val probe = StreamProbe.probe(stream)
            if (probe.kind == StreamKind.OTHER) {
                AppLog.w(
                    "Server test: ${serverOf(job)} ${partOf(job)} gave an address that is not a video (HTTP ${probe.status}, " +
                        "${probe.contentType}, \"${probe.start}\"): ${stream.streamUrl.take(120)}"
                )
                finish(job, null)
                return@launch
            }
            val kbps = StreamSpeed.measureKbps(stream, probe.kind)
            finish(job, foundAfterMs, kbps)
        }
    }

    LaunchedEffect(testing, running.size, waiting.size, measuring.size) {
        if (!testing) return@LaunchedEffect
        while (running.size < parallel && waiting.isNotEmpty()) {
            val id = waiting.removeAt(0)
            startedAt[id] = SystemClock.elapsedRealtime()
            running.add(id)
        }
        if (running.isEmpty() && waiting.isEmpty() && measuring.isEmpty()) {
            testing = false
            AppLog.i("Server test done: ${results.count { it.value.foundAfterMs != null }} of ${results.size} tries found the video")
        }
    }
    LaunchedEffect(testing) {
        if (!testing) orderDuringTest = null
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
                                stringResource(R.string.settings_server_test_running, done, done + running.size + measuring.size + waiting.size),
                                color = TextSecondary,
                                fontSize = 14.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { stopTest() },
                                modifier = Modifier.focusOutline(ButtonDefaults.outlinedShape)
                            ) {
                                Text(stringResource(R.string.settings_server_test_stop), color = TextPrimary)
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = {
                                        stoppedOffline = false
                                        results.clear()
                                        waiting.clear()
                                        orderDuringTest = ordered
                                        // A server without a template for films or series is not tried on them.
                                        waiting.addAll(ordered.flatMap { server ->
                                            listOfNotNull(
                                                testJob(server.id, FILM).takeIf { server.supports(MediaType.MOVIE) },
                                                testJob(server.id, EPISODE).takeIf { server.supports(MediaType.TV) }
                                            )
                                        })
                                        testing = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed),
                                    modifier = Modifier.focusOutline(ButtonDefaults.shape)
                                ) {
                                    Text(stringResource(R.string.settings_server_test_start))
                                }
                                OutlinedButton(
                                    onClick = {
                                        results.clear()
                                        onClearStats()
                                    },
                                    modifier = Modifier.focusOutline(ButtonDefaults.outlinedShape)
                                ) {
                                    Text(stringResource(R.string.settings_server_clear), color = TextPrimary)
                                }
                            }
                            // The servers to pick from now, from all tries on this device.
                            val fastest = ServerHealth.fastest(servers, stats, now)
                            val reliable = ServerHealth.mostReliable(servers, stats, now)
                            if (fastest != null || reliable != null) {
                                Spacer(Modifier.height(10.dp))
                                fastest?.let {
                                    Text(stringResource(R.string.settings_server_best_fastest, it.name), color = AppSuccess, fontSize = 13.sp)
                                }
                                reliable?.let {
                                    Text(stringResource(R.string.settings_server_best_reliable, it.name), color = AppSuccess, fontSize = 13.sp)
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
                        val fastestId = ServerHealth.fastest(servers, stats, now)?.id
                        val reliableId = ServerHealth.mostReliable(servers, stats, now)?.id
                        shown.forEach { server ->
                            val s = stats[server.id]
                            val chosen = settings.serverMode == ServerMode.MANUAL && settings.manualServerId == server.id
                            val testLine = testLine(server.id, running, measuring, waiting, results)
                            OptionRow(
                                selected = chosen,
                                title = server.name,
                                description = statsLine(s, now),
                                extra = testLine,
                                badges = healthBadges(
                                    ServerHealth.of(s, now),
                                    fastest = server.id == fastestId,
                                    reliable = server.id == reliableId
                                ),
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
    measuring: List<String>,
    waiting: List<String>,
    results: Map<String, TestTry>
): Pair<String, Color>? {
    val jobs = listOf(testJob(serverId, FILM), testJob(serverId, EPISODE))
    if (jobs.none { it in running || it in measuring || it in waiting || it in results }) return null
    if (jobs.all { it in waiting }) return stringResource(R.string.settings_server_test_waiting) to TextMuted
    val noVideo = stringResource(R.string.settings_server_test_none)
    val measuringText = stringResource(R.string.settings_server_test_measuring)
    val parts = jobs.map { job ->
        val result = results[job]
        when {
            result != null -> when {
                result.foundAfterMs == null -> noVideo
                result.kbps == null -> stringResource(R.string.settings_server_test_seconds, seconds(result.foundAfterMs))
                else -> stringResource(R.string.settings_server_test_seconds_speed, seconds(result.foundAfterMs), mbps(result.kbps))
            }
            job in measuring -> measuringText
            job in running || job in waiting -> "…"
            // Not tried: the server has no template for this kind of title.
            else -> "–"
        }
    }
    val color = when {
        jobs.any { results[it]?.foundAfterMs != null } -> AppSuccess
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
    s.averageKbps > 0 -> stringResource(
        R.string.settings_server_stats_speed, s.successes, s.attempts, seconds(s.averageMs), mbps(s.averageKbps)
    )
    else -> stringResource(R.string.settings_server_stats, s.successes, s.attempts, seconds(s.averageMs))
}

/** The label for a server's health, and Fastest or Most reliable when it is that one. */
@Composable
private fun healthBadges(health: ServerHealth, fastest: Boolean, reliable: Boolean): List<Pair<String, Color>> =
    listOfNotNull(
        when (health) {
            ServerHealth.GOOD -> stringResource(R.string.settings_server_health_good) to AppSuccess
            ServerHealth.SLOW -> stringResource(R.string.settings_server_health_slow) to AppGold
            ServerHealth.UNRELIABLE -> stringResource(R.string.settings_server_health_unreliable) to AppGold
            ServerHealth.DOWN -> stringResource(R.string.settings_server_health_down) to MoviepireRed
            ServerHealth.UNTESTED -> stringResource(R.string.settings_server_health_untested) to TextMuted
        },
        (stringResource(R.string.settings_server_tag_fastest) to AppInfo).takeIf { fastest },
        (stringResource(R.string.settings_server_tag_reliable) to AppInfo).takeIf { reliable }
    )

private fun seconds(ms: Long): String = String.format(Locale.getDefault(), "%.1f", ms / 1000.0)

private fun mbps(kbps: Long): String = String.format(Locale.getDefault(), "%.1f", kbps / 1000.0)

@Composable
private fun OptionRow(
    selected: Boolean,
    title: String,
    description: String,
    extra: Pair<String, Color>? = null,
    badges: List<Pair<String, Color>> = emptyList(),
    onClick: () -> Unit
) {
    // One focus stop per row for the remote: the radio button only shows the state.
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .focusOutline(shape)
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = MoviepireRed),
            modifier = Modifier.padding(12.dp)
        )
        Spacer(Modifier.width(4.dp))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                badges.forEach { (label, color) -> Badge(label, color) }
            }
            Text(description, color = TextMuted, fontSize = 12.sp, lineHeight = 16.sp)
            if (extra != null) Text(extra.first, color = extra.second, fontSize = 12.sp)
        }
    }
}

/** A small coloured label next to a server's name. */
@Composable
private fun Badge(label: String, color: Color) {
    Text(
        label,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(50))
            .padding(horizontal = 7.dp, vertical = 1.dp)
    )
}
