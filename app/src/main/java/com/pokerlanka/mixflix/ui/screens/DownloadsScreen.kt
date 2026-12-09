package com.pokerlanka.mixflix.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.download.DownloadEntity
import com.pokerlanka.mixflix.core.download.DownloadStatus
import com.pokerlanka.mixflix.ui.theme.AppBackground
import com.pokerlanka.mixflix.ui.theme.AppSuccess
import com.pokerlanka.mixflix.ui.theme.AppSurface
import com.pokerlanka.mixflix.ui.theme.MoviepireRed
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.ui.theme.TextSecondary
import java.io.File

/** The phone's downloads: progress, play, pause, delete, and the download settings. */
@Composable
fun DownloadsScreen(
    downloads: List<DownloadEntity>,
    usedBytes: Long,
    freeBytes: Long,
    wifiOnly: Boolean,
    isOffline: Boolean,
    posterFile: (DownloadEntity) -> File?,
    onRefreshStorage: () -> Unit,
    onSetWifiOnly: (Boolean) -> Unit,
    onPlay: (DownloadEntity) -> Unit,
    /** Plays a finished download on the paired TV; null when no TV is paired. */
    onPlayOnTv: ((DownloadEntity) -> Unit)?,
    onPause: (DownloadEntity) -> Unit,
    onResume: (DownloadEntity) -> Unit,
    onFindAgain: (DownloadEntity) -> Unit,
    onDelete: (DownloadEntity) -> Unit,
    onDeleteAll: () -> Unit
) {
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    // Storage changes as downloads finish or are deleted.
    LaunchedEffect(downloads.size, downloads.count { it.statusValue == DownloadStatus.COMPLETED }) { onRefreshStorage() }
    var confirmDelete by remember { mutableStateOf<DownloadEntity?>(null) }
    var confirmDeleteAll by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AppBackground),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Column(modifier = Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.downloads_title), color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.downloads_storage, size(usedBytes), size(freeBytes)), color = TextMuted, fontSize = 13.sp)
                if (isOffline) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(AppSurface)
                            .padding(12.dp)
                    ) {
                        Icon(Icons.Default.WifiOff, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.downloads_offline_notice), color = TextSecondary, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.downloads_wifi_only), color = TextPrimary, fontSize = 15.sp)
                        Text(stringResource(R.string.downloads_wifi_only_hint), color = TextMuted, fontSize = 12.sp)
                    }
                    Switch(
                        checked = wifiOnly,
                        onCheckedChange = onSetWifiOnly,
                        colors = SwitchDefaults.colors(checkedTrackColor = MoviepireRed)
                    )
                }
                if (downloads.isNotEmpty()) {
                    TextButton(onClick = { confirmDeleteAll = true }, contentPadding = PaddingValues(0.dp)) {
                        Text(stringResource(R.string.downloads_delete_all), color = MoviepireRed)
                    }
                }
            }
        }

        if (downloads.isEmpty()) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.DownloadForOffline, contentDescription = null, tint = TextMuted, modifier = Modifier.size(56.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.downloads_empty), color = TextSecondary, textAlign = TextAlign.Center)
                }
            }
        }

        // A series' episodes stay together, in order; movies and series newest first.
        val ordered = downloads
            .groupBy { it.mediaType to it.mediaId }
            .values
            .sortedByDescending { group -> group.maxOf { it.createdAt } }
            .flatMap { group -> group.sortedWith(compareBy({ it.season }, { it.episode })) }
        items(ordered, key = { it.key }) { item ->
            DownloadRow(
                item = item,
                poster = posterFile(item),
                wifiOnly = wifiOnly,
                sizeText = ::size,
                onPlay = { onPlay(item) },
                onPlayOnTv = onPlayOnTv?.let { send -> { send(item) } },
                onPause = { onPause(item) },
                onResume = { onResume(item) },
                onFindAgain = { onFindAgain(item) },
                onDelete = { confirmDelete = item }
            )
        }
    }

    confirmDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            text = { Text(stringResource(R.string.downloads_delete_confirm, item.displayName()), color = TextPrimary) },
            confirmButton = {
                TextButton(onClick = { onDelete(item); confirmDelete = null }) {
                    Text(stringResource(R.string.download_action_delete), color = MoviepireRed)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.player_cancel), color = TextSecondary) } },
            containerColor = AppSurface
        )
    }
    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            text = { Text(stringResource(R.string.downloads_delete_all_confirm), color = TextPrimary) },
            confirmButton = {
                TextButton(onClick = { onDeleteAll(); confirmDeleteAll = false }) {
                    Text(stringResource(R.string.downloads_delete_all), color = MoviepireRed)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { Text(stringResource(R.string.player_cancel), color = TextSecondary) } },
            containerColor = AppSurface
        )
    }
}

private fun DownloadEntity.displayName(): String = episodeTitle?.let { "$title · $it" } ?: title

@Composable
private fun DownloadRow(
    item: DownloadEntity,
    poster: File?,
    wifiOnly: Boolean,
    sizeText: (Long) -> String,
    onPlay: () -> Unit,
    onPlayOnTv: (() -> Unit)?,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onFindAgain: () -> Unit,
    onDelete: () -> Unit
) {
    val status = item.statusValue
    val percent = ((item.progress ?: 0f) * 100).toInt()
    Surface(
        color = AppSurface,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable(enabled = status == DownloadStatus.COMPLETED, onClick = onPlay)
    ) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                AsyncImage(
                    model = poster ?: item.posterUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(56.dp)
                        .height(84.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(item.title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                item.episodeTitle?.let {
                    Text(it, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(4.dp))
                val quality = if (item.qualityHeight > 0) "${item.qualityHeight}p" else null
                val statusText = when (status) {
                    DownloadStatus.COMPLETED -> listOfNotNull(quality, sizeText(item.bytesDownloaded)).joinToString(" · ")
                    DownloadStatus.QUEUED -> stringResource(if (wifiOnly) R.string.downloads_status_queued_wifi else R.string.downloads_status_queued)
                    DownloadStatus.DOWNLOADING -> if (item.progress != null) {
                        stringResource(R.string.downloads_status_downloading, percent)
                    } else {
                        stringResource(R.string.downloads_status_downloading_unknown, sizeText(item.bytesDownloaded))
                    }
                    DownloadStatus.PAUSED -> stringResource(R.string.downloads_status_paused, percent)
                    DownloadStatus.NEEDS_STREAM -> stringResource(R.string.downloads_status_needs_stream)
                    DownloadStatus.FAILED -> item.errorMessage?.let { stringResource(R.string.downloads_status_failed, it) }
                        ?: stringResource(R.string.downloads_status_failed_unknown)
                    DownloadStatus.REMOVING -> stringResource(R.string.downloads_status_removing)
                }
                Text(
                    statusText,
                    color = when (status) {
                        DownloadStatus.COMPLETED -> AppSuccess
                        DownloadStatus.FAILED, DownloadStatus.NEEDS_STREAM -> MoviepireRed
                        else -> TextMuted
                    },
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (status == DownloadStatus.DOWNLOADING || status == DownloadStatus.PAUSED || status == DownloadStatus.QUEUED) {
                    Spacer(Modifier.height(6.dp))
                    val progress = item.progress
                    if (progress != null && status != DownloadStatus.QUEUED) {
                        LinearProgressIndicator(
                            progress = { progress },
                            color = MoviepireRed,
                            trackColor = TextMuted.copy(alpha = 0.25f),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (status == DownloadStatus.DOWNLOADING) {
                        LinearProgressIndicator(color = MoviepireRed, trackColor = TextMuted.copy(alpha = 0.25f), modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                if (status == DownloadStatus.COMPLETED && onPlayOnTv != null) {
                    IconButton(onClick = onPlayOnTv) {
                        Icon(Icons.Default.Cast, contentDescription = stringResource(R.string.player_watch_on_tv), tint = Color(0xFF58A6FF))
                    }
                }
                when (status) {
                    DownloadStatus.COMPLETED -> IconButton(onClick = onPlay) {
                        Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.download_action_play), tint = TextPrimary)
                    }
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> IconButton(onClick = onPause) {
                        Icon(Icons.Default.Pause, contentDescription = stringResource(R.string.download_action_pause), tint = TextPrimary)
                    }
                    DownloadStatus.PAUSED -> IconButton(onClick = onResume) {
                        Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.download_action_resume), tint = TextPrimary)
                    }
                    DownloadStatus.FAILED -> IconButton(onClick = onResume) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.download_action_retry), tint = TextPrimary)
                    }
                    DownloadStatus.NEEDS_STREAM -> IconButton(onClick = onFindAgain) {
                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.download_action_find_again), tint = TextPrimary)
                    }
                    DownloadStatus.REMOVING -> Unit
                }
                if (status != DownloadStatus.REMOVING) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.download_action_delete), tint = TextMuted)
                    }
                }
            }
        }
    }
}
