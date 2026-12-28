package com.pokerlanka.mixflix.ui.screens

import com.pokerlanka.mixflix.ui.components.focusOutline
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.platform.LocalDensity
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
import com.pokerlanka.mixflix.ui.theme.AppSuccess
import com.pokerlanka.mixflix.ui.theme.AppSurface
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.ui.theme.TextSecondary
import com.pokerlanka.mixflix.ui.theme.TvFocusScroll
import com.pokerlanka.mixflix.core.model.ReleaseDates
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.database.WatchHistoryEntity
import com.pokerlanka.mixflix.core.model.Episode
import com.pokerlanka.mixflix.core.model.MediaDetails
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.languageName
import com.pokerlanka.mixflix.ui.theme.MoviepireRed
import com.pokerlanka.mixflix.ui.viewmodel.DetailsUiState
import com.pokerlanka.mixflix.core.download.DownloadEntity
import com.pokerlanka.mixflix.core.download.DownloadKeys
import com.pokerlanka.mixflix.core.download.DownloadStatus
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SmartDisplay
import com.pokerlanka.mixflix.core.model.Trailer
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable

@Composable
fun DetailsScreen(
    state: DetailsUiState,
    isSaved: Boolean,
    isWatched: Boolean,
    isTv: Boolean = false,
    savedHistory: WatchHistoryEntity? = null,
    pairedTvName: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit = {},
    onToggleWatchlist: (MediaDetails) -> Unit,
    onToggleWatched: (MediaDetails) -> Unit,
    onSelectSeason: (Int) -> Unit,
    onPlayLocal: (MediaDetails, Int, Int, String?, Long?) -> Unit,
    onPlayOnTv: (MediaDetails, Int, Int) -> Unit,
    /** Opens the title's trailer on YouTube. */
    onPlayTrailer: (Trailer) -> Unit = {},
    /** Downloads on this phone, by key. */
    downloads: Map<String, DownloadEntity> = emptyMap(),
    /** Starts a download of (title, season, episode, episode label); null where downloads are off (TV). */
    onDownload: ((MediaDetails, Int, Int, String?) -> Unit)? = null,
    /** Downloads these episodes of a season one after another; null where downloads are off (TV). */
    onDownloadSeason: ((MediaDetails, List<Episode>) -> Unit)? = null,
    /** The download whose video is being found in the background now, if any. */
    findingKey: String? = null,
    onOpenDownloads: () -> Unit = {}
) {
    // Kept here, so the list is where it was after an episode's page closes.
    val listState = rememberLazyListState()
    var openEpisodeId by rememberSaveable(state.details?.id) { mutableStateOf<Int?>(null) }
    val openEpisode = openEpisodeId?.let { id -> state.episodes.firstOrNull { it.id == id } }
    val seriesDetails = state.details
    if (openEpisode != null && seriesDetails != null) {
        BackHandler { openEpisodeId = null }
        val episodeHistory = savedHistory?.takeIf {
            it.seasonNumber == openEpisode.seasonNumber && it.episodeNumber == openEpisode.episodeNumber
        }
        val label = episodeLabel(openEpisode)
        EpisodeDetailsScreen(
            series = seriesDetails,
            episode = openEpisode,
            isTv = isTv,
            resumePositionMs = episodeHistory?.positionMs?.takeIf { it > 2_000L },
            pairedTvName = pairedTvName,
            download = downloads[DownloadKeys.of(MediaType.TV, seriesDetails.id, openEpisode.seasonNumber, openEpisode.episodeNumber)],
            onBack = { openEpisodeId = null },
            onPlay = { resumeMs -> onPlayLocal(seriesDetails, openEpisode.seasonNumber, openEpisode.episodeNumber, label, resumeMs) },
            onPlayOnTv = { onPlayOnTv(seriesDetails, openEpisode.seasonNumber, openEpisode.episodeNumber) },
            onDownload = onDownload?.let { start ->
                { start(seriesDetails, openEpisode.seasonNumber, openEpisode.episodeNumber, label) }
            },
            onOpenDownloads = onOpenDownloads
        )
        return
    }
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
                            colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed),
                            modifier = Modifier.focusOutline(ButtonDefaults.shape)
                        ) { Text(stringResource(R.string.error_retry)) }
                        OutlinedButton(onClick = onBack) { Text(stringResource(R.string.action_back), color = TextPrimary) }
                    }
                }
            }
        }
        state.details != null -> {
            val details = state.details
            val firstEp = state.episodes.firstOrNull()
            val isUpcoming = ReleaseDates.isUpcoming(details.releaseDate)
            val comingLabel = stringResource(R.string.coming_on_date, ReleaseDates.display(details.releaseDate))
                .takeIf { isUpcoming }
            val toggles: @Composable () -> Unit = {
                ListToggle(
                    selected = isSaved,
                    onPicture = isTv,
                    icon = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    accent = MoviepireRed,
                    description = stringResource(
                        if (isSaved) R.string.details_remove_from_watchlist else R.string.details_add_to_watchlist
                    ),
                    onClick = { onToggleWatchlist(details) }
                )
                ListToggle(
                    selected = isWatched,
                    onPicture = isTv,
                    icon = if (isWatched) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                    accent = AppSuccess,
                    description = stringResource(
                        if (isWatched) R.string.details_mark_not_watched else R.string.details_mark_watched
                    ),
                    onClick = { onToggleWatched(details) }
                )
            }
            val page: @Composable () -> Unit = { LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(AppBackground),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                if (isTv) item { TvDetailsBanner(details, isWatched, comingLabel, onBack, toggles) } else item {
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
                        if (!isTv) {
                            // The buttons line up with the middle of the title's first line, also
                            // when a long title wraps: the title aligns by its baseline, and the
                            // buttons' centre sits half a capital letter above that baseline.
                            val titleSize = 26.sp
                            val halfCapPx = with(LocalDensity.current) { (titleSize * 0.355f).roundToPx() }
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = details.title,
                                    color = TextPrimary,
                                    fontSize = titleSize,
                                    lineHeight = 31.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier
                                        .weight(1f)
                                        .alignBy(FirstBaseline)
                                )
                                Spacer(Modifier.width(10.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.alignBy { it.measuredHeight / 2 + halfCapPx }
                                ) {
                                    toggles()
                                }
                            }
                            if (isWatched) {
                                Spacer(Modifier.height(8.dp))
                                WatchedTag()
                            }
                            Spacer(Modifier.height(6.dp))
                            DetailsMeta(details = details, comingLabel = comingLabel)
                        }
                        val firstEpLabel = firstEp?.let {
                            stringResource(R.string.season_episode_title, state.selectedSeason, it.episodeNumber, it.name)
                        }
                        Spacer(Modifier.height(16.dp))

                        val canResume = savedHistory != null && savedHistory.positionMs > 2_000L
                        val targetSeason = if (canResume && details.mediaType == MediaType.TV) savedHistory!!.seasonNumber else state.selectedSeason
                        val targetEpisode = if (canResume && details.mediaType == MediaType.TV) savedHistory!!.episodeNumber else (firstEp?.episodeNumber ?: 1)
                        val targetLabel = if (canResume && details.mediaType == MediaType.TV) savedHistory?.episodeTitle else firstEpLabel

                        val actions: @Composable () -> Unit = {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                // Watch here: Continue and Play from Beginning share one line. On TV the trailer joins them.
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Phone: equal halves of the line. TV: as wide as the label.
                                    val lineShare = if (isTv) Modifier else Modifier.weight(1f)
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
                                        contentPadding = PaddingValues(horizontal = if (isTv) 24.dp else 12.dp),
                                        modifier = Modifier.focusOutline(RoundedCornerShape(10.dp)).then(lineShare).height(46.dp)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(6.dp))
                                        val playLabel = when {
                                            isUpcoming -> stringResource(R.string.details_not_released)
                                            canResume -> stringResource(R.string.details_continue_watching)
                                            details.mediaType == MediaType.TV -> stringResource(R.string.details_play_season_first, state.selectedSeason)
                                            else -> stringResource(R.string.details_play_now)
                                        }
                                        FittedLabel(
                                            full = playLabel,
                                            short = if (canResume && !isUpcoming) stringResource(R.string.details_continue_short) else playLabel,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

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
                                            contentPadding = PaddingValues(horizontal = if (isTv) 24.dp else 12.dp),
                                            modifier = Modifier.focusOutline(RoundedCornerShape(10.dp)).then(lineShare).height(46.dp)
                                        ) {
                                            Icon(Icons.Default.Replay, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            FittedLabel(
                                                full = stringResource(R.string.details_play_from_beginning),
                                                short = stringResource(R.string.details_play_from_beginning_short),
                                                fontWeight = FontWeight.SemiBold,
                                                color = TextPrimary
                                            )
                                        }
                                    }
                                    if (isTv) details.trailer?.let { trailer ->
                                        TrailerButton(onClick = { onPlayTrailer(trailer) }, modifier = Modifier.height(46.dp))
                                    }
                                }

                                if (!isTv) details.trailer?.let { trailer ->
                                    TrailerButton(onClick = { onPlayTrailer(trailer) }, modifier = Modifier.fillMaxWidth().height(44.dp))
                                }

                                if (onDownload != null && details.mediaType == MediaType.MOVIE && !isUpcoming) {
                                    MovieDownloadButton(
                                        download = downloads[DownloadKeys.of(MediaType.MOVIE, details.id)],
                                        onDownload = { onDownload(details, 1, 1, null) },
                                        onOpenDownloads = onOpenDownloads
                                    )
                                }

                                // Watch on the paired TV.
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
                                        modifier = Modifier.fillMaxWidth().height(44.dp)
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
                        actions()
                        if (!isTv) {
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = details.overview,
                                color = TextSecondary,
                                fontSize = 14.sp,
                                lineHeight = 20.sp
                            )
                        }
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
                                    modifier = Modifier.focusOutline(FilterChipDefaults.shape),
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
                        // Episodes that are out, top to bottom: the order they download in.
                        val released = state.episodes.filterNot { ReleaseDates.isUpcoming(it.airDate) }
                        if (onDownloadSeason != null && released.isNotEmpty()) {
                            SeasonDownloadButton(
                                seasonNumber = state.selectedSeason,
                                episodes = released,
                                downloads = released.map {
                                    downloads[DownloadKeys.of(MediaType.TV, details.id, it.seasonNumber, it.episodeNumber)]
                                },
                                onDownload = { onDownloadSeason(details, released) },
                                onOpenDownloads = onOpenDownloads,
                                modifier = Modifier
                                    .padding(horizontal = 16.dp)
                                    .then(if (isTv) Modifier.widthIn(max = 460.dp) else Modifier.fillMaxWidth())
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                    }

                    items(state.episodes, key = { it.id }) { ep ->
                        val epLabel = episodeLabel(ep)
                        val epKey = DownloadKeys.of(MediaType.TV, details.id, ep.seasonNumber, ep.episodeNumber)
                        EpisodeRow(
                            episode = ep,
                            hasPairedTv = !pairedTvName.isNullOrBlank(),
                            download = downloads[epKey],
                            isBeingFound = epKey == findingKey,
                            onDownload = onDownload?.let { start -> { start(details, ep.seasonNumber, ep.episodeNumber, epLabel) } },
                            onOpenDownloads = onOpenDownloads,
                            onOpen = { openEpisodeId = ep.id },
                            onPlayOnTv = {
                                onPlayOnTv(details, ep.seasonNumber, ep.episodeNumber)
                            }
                        )
                    }
                }
            } }
            // Rests low enough for the banner to show whole above the Play button.
            if (isTv) TvFocusScroll(restAt = 0.62f, content = page) else page()
        }
    }
}

/** TV: the title, its facts and its description over the picture, which fades out behind them. */
@Composable
private fun TvDetailsBanner(
    details: MediaDetails,
    isWatched: Boolean,
    comingLabel: String?,
    onBack: () -> Unit,
    /** The watchlist and Watched buttons, at the right end of the title's line. */
    toggles: @Composable () -> Unit
) {
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize()) {
            AsyncImage(
                model = details.backdropUrl ?: details.posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.75f)
            )
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .fillMaxWidth(0.75f)
                    .background(
                        Brush.horizontalGradient(
                            0f to AppBackground,
                            0.35f to AppBackground.copy(alpha = 0.7f),
                            0.75f to Color.Transparent
                        )
                    )
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to AppBackground))
            )
        }
        IconButton(onClick = onBack, modifier = Modifier.padding(12.dp).focusOutline(CircleShape)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = TextPrimary)
        }
        Column(
            verticalArrangement = Arrangement.Bottom,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 300.dp)
                .padding(top = 68.dp)
        ) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = details.title,
                        color = TextPrimary,
                        fontSize = 30.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.widthIn(max = 580.dp)
                    )
                    Spacer(Modifier.weight(1f))
                    toggles()
                }
                if (isWatched) {
                    Spacer(Modifier.height(8.dp))
                    WatchedTag()
                }
                Spacer(Modifier.height(8.dp))
                DetailsMeta(details = details, comingLabel = comingLabel)
            }
            // Runs across the bright part of the picture too, so it brings its own shade.
            Text(
                text = details.overview,
                color = TextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.3f to AppBackground.copy(alpha = 0.8f),
                            1f to AppBackground
                        )
                    )
                    .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 14.dp)
            )
        }
    }
}

/**
 * A round on/off button next to the title, for the watchlist and the Watched mark.
 * It fills with [accent] when on and gets a clear outline when a remote focuses it.
 */
@Composable
private fun ListToggle(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    description: String,
    /** Over a picture: a dark disc behind the icon, so it shows on a bright one. */
    onPicture: Boolean = false,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = when {
            // A white outline alone is lost on a bright picture.
            onPicture && focused -> TextPrimary
            onPicture -> AppBackground.copy(alpha = 0.7f)
            selected -> accent.copy(alpha = 0.14f)
            else -> Color.Transparent
        },
        border = BorderStroke(
            if (focused) 2.dp else 1.dp,
            when {
                focused -> TextPrimary
                selected -> accent
                else -> AppBorder
            }
        ),
        interactionSource = interaction,
        modifier = Modifier.size(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = when {
                    selected -> accent
                    onPicture && focused -> AppBackground
                    else -> TextPrimary
                },
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * A one-line button label. Two buttons share a line, so on a narrow phone the full label
 * may not fit: then [short] is shown instead of a cut-off [full].
 */
@Composable
private fun FittedLabel(
    full: String,
    short: String,
    fontWeight: FontWeight,
    color: Color = Color.Unspecified
) {
    var useShort by remember(full) { mutableStateOf(false) }
    Text(
        text = if (useShort) short else full,
        color = color,
        fontWeight = fontWeight,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { if (!useShort && it.hasVisualOverflow && short != full) useShort = true }
    )
}

/** Shown under the title of a movie or series the viewer marked as watched. */
@Composable
private fun WatchedTag() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(AppSuccess.copy(alpha = 0.14f))
            .border(1.dp, AppSuccess.copy(alpha = 0.6f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = AppSuccess, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            text = stringResource(R.string.details_watched_tag),
            color = AppSuccess,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun EpisodeRow(
    episode: Episode,
    hasPairedTv: Boolean,
    download: DownloadEntity?,
    isBeingFound: Boolean,
    onDownload: (() -> Unit)?,
    onOpenDownloads: () -> Unit,
    onOpen: () -> Unit,
    onPlayOnTv: () -> Unit
) {
    Surface(
        color = AppSurface,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable { onOpen() }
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
                val status = download?.let { downloadStatusLine(it, isBeingFound) }
                if (status != null) {
                    Text(
                        text = status.first,
                        color = status.second,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = episode.overview,
                    color = TextMuted,
                    fontSize = 12.sp,
                    maxLines = if (status != null) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onDownload != null) {
                EpisodeDownloadButton(
                    download = download,
                    episodeNumber = episode.episodeNumber,
                    onDownload = onDownload,
                    onOpenDownloads = onOpenDownloads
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

/** An episode's download state in words, and its colour; null when it has none to show. */
@Composable
private fun downloadStatusLine(download: DownloadEntity, isBeingFound: Boolean): Pair<String, Color>? =
    when (download.statusValue) {
        DownloadStatus.FINDING ->
            if (isBeingFound) stringResource(R.string.details_status_finding) to TextSecondary
            else stringResource(R.string.details_status_waiting) to TextSecondary
        DownloadStatus.QUEUED -> stringResource(R.string.details_status_waiting) to TextSecondary
        DownloadStatus.DOWNLOADING ->
            stringResource(R.string.details_status_downloading, ((download.progress ?: 0f) * 100).toInt()) to MoviepireRed
        DownloadStatus.PAUSED -> stringResource(R.string.details_status_paused) to TextSecondary
        DownloadStatus.COMPLETED -> stringResource(R.string.details_status_downloaded) to AppSuccess
        DownloadStatus.FAILED -> stringResource(R.string.details_status_failed) to MoviepireRed
        DownloadStatus.NEEDS_STREAM -> stringResource(R.string.details_status_expired) to MoviepireRed
        DownloadStatus.CANCELLED -> stringResource(R.string.details_status_cancelled) to TextMuted
        DownloadStatus.REMOVING -> null
    }

/** How the player and Downloads name an episode: "S1 • E3 Name". */
internal fun episodeLabel(episode: Episode): String =
    "S${episode.seasonNumber} • E${episode.episodeNumber} ${episode.name}"

/**
 * Downloads every released episode of the season, one after another, top to bottom.
 * When all of them are already in Downloads it says so, and a tap opens Downloads.
 */
@Composable
private fun SeasonDownloadButton(
    seasonNumber: Int,
    episodes: List<Episode>,
    downloads: List<DownloadEntity?>,
    onDownload: () -> Unit,
    onOpenDownloads: () -> Unit,
    modifier: Modifier = Modifier
) {
    val inDownloads = downloads.count {
        it != null && it.statusValue != DownloadStatus.FAILED && it.statusValue != DownloadStatus.CANCELLED
    }
    val done = downloads.count { it?.statusValue == DownloadStatus.COMPLETED }
    val allIn = inDownloads == episodes.size
    val label = when {
        allIn && done == episodes.size -> stringResource(R.string.details_season_downloaded, seasonNumber)
        allIn -> stringResource(R.string.details_season_in_downloads, done, episodes.size)
        else -> stringResource(R.string.details_download_season, seasonNumber)
    }
    OutlinedButton(
        onClick = if (allIn) onOpenDownloads else onDownload,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (allIn && done == episodes.size) AppSuccess else AppBorder),
        modifier = modifier.focusOutline(RoundedCornerShape(10.dp)).height(44.dp)
    ) {
        Icon(
            if (allIn && done == episodes.size) Icons.Default.DownloadDone else Icons.Default.Download,
            contentDescription = null,
            tint = if (allIn && done == episodes.size) AppSuccess else TextPrimary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(label, color = TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A movie's or an episode's download button: Download, or how far its download is. Taps on a started one open Downloads. */
@Composable
internal fun MovieDownloadButton(download: DownloadEntity?, onDownload: () -> Unit, onOpenDownloads: () -> Unit) {
    val status = download?.statusValue
    val startsNew = status == null || status == DownloadStatus.FAILED || status == DownloadStatus.CANCELLED
    val label = when (status) {
        null, DownloadStatus.FAILED, DownloadStatus.REMOVING, DownloadStatus.CANCELLED -> stringResource(R.string.details_download)
        DownloadStatus.QUEUED, DownloadStatus.FINDING -> stringResource(R.string.details_download_waiting)
        DownloadStatus.DOWNLOADING -> stringResource(R.string.details_downloading, ((download.progress ?: 0f) * 100).toInt())
        DownloadStatus.PAUSED -> stringResource(R.string.details_download_paused)
        DownloadStatus.NEEDS_STREAM -> stringResource(R.string.details_download_attention)
        DownloadStatus.COMPLETED -> stringResource(R.string.details_downloaded)
    }
    OutlinedButton(
        onClick = if (startsNew) onDownload else onOpenDownloads,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (status == DownloadStatus.COMPLETED) AppSuccess else AppBorder),
        modifier = Modifier.focusOutline(RoundedCornerShape(10.dp)).fillMaxWidth().height(44.dp)
    ) {
        Icon(
            if (status == DownloadStatus.COMPLETED) Icons.Default.DownloadDone else Icons.Default.Download,
            contentDescription = null,
            tint = if (status == DownloadStatus.COMPLETED) AppSuccess else TextPrimary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(label, color = TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TrailerButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, AppBorder),
        modifier = Modifier.focusOutline(RoundedCornerShape(10.dp)).then(modifier)
    ) {
        Icon(Icons.Default.SmartDisplay, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            stringResource(R.string.details_watch_trailer),
            color = TextPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** An episode's download state as one icon: download, progress, done, or needs attention. */
@Composable
private fun EpisodeDownloadButton(download: DownloadEntity?, episodeNumber: Int, onDownload: () -> Unit, onOpenDownloads: () -> Unit) {
    val status = download?.statusValue
    val startsNew = status == null || status == DownloadStatus.FAILED || status == DownloadStatus.REMOVING ||
        status == DownloadStatus.CANCELLED
    IconButton(onClick = if (startsNew) onDownload else onOpenDownloads) {
        val description = stringResource(R.string.details_download_episode, episodeNumber)
        when (status) {
            DownloadStatus.COMPLETED -> Icon(Icons.Default.DownloadDone, contentDescription = description, tint = AppSuccess)
            DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED, DownloadStatus.PAUSED, DownloadStatus.FINDING -> {
                val progress = download.progress
                if (progress != null && status != DownloadStatus.QUEUED && status != DownloadStatus.FINDING) {
                    CircularProgressIndicator(progress = { progress }, color = MoviepireRed, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                } else {
                    CircularProgressIndicator(color = MoviepireRed, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                }
            }
            DownloadStatus.NEEDS_STREAM -> Icon(Icons.Default.ErrorOutline, contentDescription = description, tint = MoviepireRed)
            else -> Icon(Icons.Default.Download, contentDescription = description, tint = TextSecondary)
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

