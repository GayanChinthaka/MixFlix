package com.pokerlanka.mixflix.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.statusBarsPadding
import coil.compose.AsyncImage
import com.pokerlanka.mixflix.ui.theme.AppBackground
import com.pokerlanka.mixflix.ui.theme.AppBorder
import com.pokerlanka.mixflix.ui.theme.AppGold
import com.pokerlanka.mixflix.ui.theme.AppInfo
import com.pokerlanka.mixflix.ui.theme.AppSurface
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.ui.theme.TextSecondary
import com.pokerlanka.mixflix.core.model.ReleaseDates
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.database.WatchHistoryEntity
import com.pokerlanka.mixflix.core.model.Episode
import com.pokerlanka.mixflix.core.model.MediaDetails
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.languageName
import com.pokerlanka.mixflix.ui.theme.MoviepireRed
import com.pokerlanka.mixflix.ui.viewmodel.DetailsUiState

@Composable
fun DetailsScreen(
    state: DetailsUiState,
    isSaved: Boolean,
    isTv: Boolean = false,
    savedHistory: WatchHistoryEntity? = null,
    pairedTvName: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit = {},
    onToggleWatchlist: (MediaDetails) -> Unit,
    onSelectSeason: (Int) -> Unit,
    onPlayLocal: (MediaDetails, Int, Int, String?, Long?) -> Unit,
    onPlayOnTv: (MediaDetails, Int, Int) -> Unit
) {
    when {
        state.isLoading -> {
            Box(Modifier.fillMaxSize().background(AppBackground), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MoviepireRed)
            }
        }
        state.errorRes != null -> {
            Box(Modifier.fillMaxSize().background(AppBackground).padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(state.errorRes), color = TextSecondary, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed)
                        ) { Text(stringResource(R.string.error_retry)) }
                        OutlinedButton(onClick = onBack) { Text(stringResource(R.string.action_back), color = TextPrimary) }
                    }
                }
            }
        }
        state.details != null -> {
            val details = state.details
            val firstEp = state.episodes.firstOrNull()
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AppBackground),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                    ) {
                        AsyncImage(
                            model = details.backdropUrl ?: details.posterUrl,
                            contentDescription = details.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = 0.45f),
                                            AppBackground.copy(alpha = 0.6f),
                                            AppBackground
                                        )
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
                }

                item {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            text = details.title,
                            color = TextPrimary,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(Modifier.height(6.dp))
                        val isUpcoming = ReleaseDates.isUpcoming(details.releaseDate)
                        val comingLabel = stringResource(R.string.coming_on_date, ReleaseDates.display(details.releaseDate))
                        val firstEpLabel = firstEp?.let {
                            stringResource(R.string.season_episode_title, state.selectedSeason, it.episodeNumber, it.name)
                        }
                        DetailsMeta(details = details, comingLabel = comingLabel.takeIf { isUpcoming })
                        Spacer(Modifier.height(16.dp))

                        val canResume = savedHistory != null && savedHistory.positionMs > 2_000L
                        val targetSeason = if (canResume && details.mediaType == MediaType.TV) savedHistory!!.seasonNumber else state.selectedSeason
                        val targetEpisode = if (canResume && details.mediaType == MediaType.TV) savedHistory!!.episodeNumber else (firstEp?.episodeNumber ?: 1)
                        val targetLabel = if (canResume && details.mediaType == MediaType.TV) savedHistory?.episodeTitle else firstEpLabel

                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = if (isTv) Modifier.widthIn(max = 460.dp) else Modifier.fillMaxWidth()
                        ) {
                            // Row 1: Primary Play / Continue + Always-Visible Bookmark button
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        onPlayLocal(
                                            details,
                                            targetSeason,
                                            targetEpisode,
                                            targetLabel,
                                            if (canResume) savedHistory!!.positionMs else 0L
                                        )
                                    },
                                    enabled = !isUpcoming,
                                    colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).height(46.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            isUpcoming -> stringResource(R.string.details_not_released)
                                            canResume -> stringResource(R.string.details_continue_watching)
                                            details.mediaType == MediaType.TV -> stringResource(R.string.details_play_season_first, state.selectedSeason)
                                            else -> stringResource(R.string.details_play_now)
                                        },
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                OutlinedButton(
                                    onClick = { onToggleWatchlist(details) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (isSaved) MoviepireRed else AppBorder),
                                    modifier = Modifier.height(46.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                        contentDescription = stringResource(R.string.details_bookmark),
                                        tint = if (isSaved) MoviepireRed else TextPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(if (isSaved) R.string.details_saved else R.string.details_save),
                                        color = if (isSaved) MoviepireRed else TextPrimary,
                                        fontSize = 13.sp,
                                        maxLines = 1
                                    )
                                }
                            }

                            // Row 2: Play from Beginning & Play on TV (never squished)
                            if (canResume || !pairedTvName.isNullOrBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (canResume) {
                                        OutlinedButton(
                                            onClick = {
                                                onPlayLocal(
                                                    details,
                                                    state.selectedSeason,
                                                    firstEp?.episodeNumber ?: 1,
                                                    firstEpLabel,
                                                    0L
                                                )
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, AppBorder),
                                            modifier = Modifier.weight(1f).height(44.dp)
                                        ) {
                                            Icon(Icons.Default.Replay, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = stringResource(R.string.details_play_from_beginning),
                                                color = TextPrimary,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    if (!pairedTvName.isNullOrBlank()) {
                                        Button(
                                            onClick = {
                                                onPlayOnTv(
                                                    details,
                                                    state.selectedSeason,
                                                    firstEp?.episodeNumber ?: 1
                                                )
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F6FEB)),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).height(44.dp)
                                        ) {
                                            Icon(Icons.Default.Cast, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = stringResource(R.string.details_play_on_tv),
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = details.overview,
                            color = TextSecondary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                    }
                }

                if (details.mediaType == MediaType.TV && details.seasons.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(20.dp))
                        Text(
                            text = stringResource(R.string.details_seasons),
                            color = TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(details.seasons) { season ->
                                FilterChip(
                                    selected = season.seasonNumber == state.selectedSeason,
                                    onClick = { onSelectSeason(season.seasonNumber) },
                                    label = { Text(season.name) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MoviepireRed,
                                        selectedLabelColor = Color.White,
                                        containerColor = AppSurface,
                                        labelColor = TextSecondary
                                    )
                                )
                            }
                        }
                        state.seasonErrorRes?.let { errorRes ->
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.season_load_error, stringResource(errorRes)),
                                color = MoviepireRed,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                    }

                    items(state.episodes, key = { it.id }) { ep ->
                        EpisodeRow(
                            episode = ep,
                            hasPairedTv = !pairedTvName.isNullOrBlank(),
                            onPlayLocal = {
                                onPlayLocal(
                                    details,
                                    ep.seasonNumber,
                                    ep.episodeNumber,
                                    "S${ep.seasonNumber} • E${ep.episodeNumber} ${ep.name}",
                                    null
                                )
                            },
                            onPlayOnTv = {
                                onPlayOnTv(details, ep.seasonNumber, ep.episodeNumber)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: Episode,
    hasPairedTv: Boolean,
    onPlayLocal: () -> Unit,
    onPlayOnTv: () -> Unit
) {
    Surface(
        color = AppSurface,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable { onPlayLocal() }
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = episode.stillUrl,
                contentDescription = episode.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(120.dp)
                    .height(68.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.details_episode_number_title, episode.episodeNumber, episode.name),
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = episode.overview,
                    color = TextMuted,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (hasPairedTv) {
                IconButton(onClick = onPlayOnTv) {
                    Icon(Icons.Default.Cast, contentDescription = stringResource(R.string.details_play_on_tv), tint = AppInfo)
                }
            }
        }
    }
}

/**
 * Year, rating, running time and language on one line, split by thin bars; the genres on
 * the next line as tags, so a language is never read as one of the genres.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun DetailsMeta(details: MediaDetails, comingLabel: String?) {
    val runtime = details.runtimeMinutes?.takeIf { it > 0 }?.let { minutes ->
        if (minutes >= 60) stringResource(R.string.runtime_hours_minutes, minutes / 60, minutes % 60)
        else stringResource(R.string.runtime_minutes, minutes)
    }
    val gold = AppGold
    val factIcon = TextMuted
    val factText = TextSecondary
    val facts = buildList {
        when {
            comingLabel != null -> add(MetaFact(comingLabel, Icons.Outlined.Event, factIcon, factText))
            details.releaseYear.isNotBlank() -> add(MetaFact(details.releaseYear, Icons.Outlined.CalendarMonth, factIcon, factText))
        }
        if (details.rating > 0) {
            add(MetaFact(String.format(java.util.Locale.US, "%.1f", details.rating), Icons.Filled.Star, gold, gold))
        }
        runtime?.let { add(MetaFact(it, Icons.Outlined.Schedule, factIcon, factText)) }
        if (details.originalLanguage.isNotBlank()) add(MetaFact(languageName(details.originalLanguage), Icons.Outlined.Language, factIcon, factText))
    }
    androidx.compose.foundation.layout.FlowRow(
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        facts.forEachIndexed { index, fact ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (index > 0) {
                    Box(
                        Modifier
                            .padding(horizontal = 10.dp)
                            .width(1.dp)
                            .height(14.dp)
                            .background(TextPrimary.copy(alpha = 0.22f))
                    )
                }
                Icon(fact.icon, contentDescription = null, tint = fact.iconTint, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(fact.text, color = fact.textColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
    if (details.genres.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            details.genres.take(4).forEach { genre ->
                Text(
                    text = genre,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(TextPrimary.copy(alpha = 0.07f))
                        .border(1.dp, TextPrimary.copy(alpha = 0.12f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private data class MetaFact(
    val text: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val iconTint: Color,
    val textColor: Color
)

