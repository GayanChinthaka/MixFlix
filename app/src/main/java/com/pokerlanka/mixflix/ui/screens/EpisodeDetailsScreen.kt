package com.pokerlanka.mixflix.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.download.DownloadEntity
import com.pokerlanka.mixflix.core.model.Episode
import com.pokerlanka.mixflix.core.model.MediaDetails
import com.pokerlanka.mixflix.core.model.ReleaseDates
import com.pokerlanka.mixflix.ui.components.focusOutline
import com.pokerlanka.mixflix.ui.theme.AppBackground
import com.pokerlanka.mixflix.ui.theme.AppBorder
import com.pokerlanka.mixflix.ui.theme.AppGold
import com.pokerlanka.mixflix.ui.theme.MoviepireRed
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.ui.theme.TextSecondary

/**
 * One episode of a series: its picture, name, air date, running time, rating and full
 * story, with Play, Download and Play on TV. Opened by a tap on an episode in the list.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EpisodeDetailsScreen(
    series: MediaDetails,
    episode: Episode,
    isTv: Boolean,
    /** Where the viewer stopped in this episode, when there is a place to go on from. */
    resumePositionMs: Long?,
    pairedTvName: String?,
    download: DownloadEntity?,
    onBack: () -> Unit,
    /** Plays the episode: from [Long] ms, or null for where the viewer stopped, if anywhere. */
    onPlay: (Long?) -> Unit,
    onPlayOnTv: () -> Unit,
    /** Null where downloads are off (TV). */
    onDownload: (() -> Unit)?,
    onOpenDownloads: () -> Unit
) {
    val isUpcoming = ReleaseDates.isUpcoming(episode.airDate)
    val playFocus = remember { FocusRequester() }
    // On a TV the remote starts on Play.
    if (isTv && !isUpcoming) LaunchedEffect(episode.id) { runCatching { playFocus.requestFocus() } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isTv) Modifier.height(280.dp) else Modifier.aspectRatio(16f / 9f).heightIn(max = 320.dp))
        ) {
            AsyncImage(
                model = episode.stillUrl ?: series.backdropUrl ?: series.posterUrl,
                contentDescription = episode.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent, AppBackground)
                        )
                    )
            )
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(12.dp)
                    .align(Alignment.TopStart)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = Color.White)
            }
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                text = stringResource(R.string.episode_details_series_line, series.title, episode.seasonNumber, episode.episodeNumber),
                color = TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = episode.name,
                color = TextPrimary,
                fontSize = 24.sp,
                lineHeight = 29.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(8.dp))

            val facts = buildList {
                if (episode.airDate.isNotBlank()) {
                    val date = ReleaseDates.display(episode.airDate)
                    if (isUpcoming) add(Fact(stringResource(R.string.coming_on_date, date), Icons.Outlined.Event, TextMuted, TextSecondary))
                    else add(Fact(date, Icons.Outlined.CalendarMonth, TextMuted, TextSecondary))
                }
                episode.runtimeMinutes?.takeIf { it > 0 }?.let { minutes ->
                    val text = if (minutes >= 60) stringResource(R.string.runtime_hours_minutes, minutes / 60, minutes % 60)
                    else stringResource(R.string.runtime_minutes, minutes)
                    add(Fact(text, Icons.Outlined.Schedule, TextMuted, TextSecondary))
                }
                if (episode.rating > 0) {
                    add(Fact(String.format(java.util.Locale.US, "%.1f", episode.rating), Icons.Filled.Star, AppGold, AppGold))
                }
            }
            if (facts.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    facts.forEach { fact ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(fact.icon, contentDescription = null, tint = fact.iconTint, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(fact.text, color = fact.textColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = if (isTv) Modifier.widthIn(max = 460.dp) else Modifier.fillMaxWidth()
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onPlay(resumePositionMs) },
                        enabled = !isUpcoming,
                        colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .focusRequester(playFocus)
                            .focusOutline(RoundedCornerShape(10.dp))
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when {
                                isUpcoming -> stringResource(R.string.details_not_released)
                                resumePositionMs != null -> stringResource(R.string.details_continue_short)
                                else -> stringResource(R.string.episode_details_play)
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (resumePositionMs != null && !isUpcoming) {
                        OutlinedButton(
                            onClick = { onPlay(0L) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AppBorder),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier.focusOutline(RoundedCornerShape(10.dp)).weight(1f).height(46.dp)
                        ) {
                            Icon(Icons.Default.Replay, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.details_play_from_beginning_short),
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (onDownload != null && !isUpcoming) {
                    MovieDownloadButton(download = download, onDownload = onDownload, onOpenDownloads = onOpenDownloads)
                }

                if (!pairedTvName.isNullOrBlank() && !isUpcoming) {
                    Button(
                        onClick = onPlayOnTv,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F6FEB)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.focusOutline(RoundedCornerShape(10.dp)).fillMaxWidth().height(44.dp)
                    ) {
                        Icon(Icons.Default.Cast, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.details_play_on_tv), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = episode.overview.ifBlank { stringResource(R.string.episode_details_no_overview) },
                color = if (episode.overview.isBlank()) TextMuted else TextSecondary,
                fontSize = 14.sp,
                lineHeight = 21.sp
            )
        }
    }
}

private data class Fact(val text: String, val icon: ImageVector, val iconTint: Color, val textColor: Color)
