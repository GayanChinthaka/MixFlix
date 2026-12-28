package com.pokerlanka.mixflix.ui.screens

import com.pokerlanka.mixflix.ui.components.focusOutline
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import com.pokerlanka.mixflix.core.model.ReleaseDates
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import coil.compose.AsyncImage
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.database.WatchHistoryEntity
import com.pokerlanka.mixflix.core.model.MediaItem
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.ui.components.MediaPosterCard
import com.pokerlanka.mixflix.ui.theme.AppBackground
import com.pokerlanka.mixflix.ui.theme.AppWarningContainer
import com.pokerlanka.mixflix.ui.theme.OnAppWarningContainer
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.ui.theme.TextSecondary
import com.pokerlanka.mixflix.ui.theme.MoviepireRed
import com.pokerlanka.mixflix.ui.theme.AppGold
import com.pokerlanka.mixflix.ui.theme.TvLayout
import com.pokerlanka.mixflix.ui.viewmodel.HomeUiState

@Composable
fun HomeScreen(
    state: HomeUiState,
    history: List<WatchHistoryEntity>,
    isTv: Boolean,
    onMediaClick: (Int, MediaType) -> Unit,
    onPlayMovie: (MediaItem) -> Unit = {},
    onRemoveFromHistory: (String) -> Unit = {},
    onRetry: () -> Unit
) {
    when {
        state.isLoading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MoviepireRed)
            }
        }
        state.errorRes != null -> {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(state.errorRes), color = TextSecondary, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed),
                        modifier = Modifier.focusOutline(ButtonDefaults.shape)
                    ) {
                        Text(stringResource(R.string.error_retry))
                    }
                }
            }
        }
        else -> {
            val cardWidth = if (isTv) TvLayout.CardWidth else 124.dp
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AppBackground),
                contentPadding = PaddingValues(bottom = 28.dp)
            ) {
                state.heroItem?.let { hero ->
                    item {
                        HeroBanner(
                            item = hero,
                            isTv = isTv,
                            onWatchNow = {
                                // A movie can start straight away; a series needs an episode picked first.
                                if (hero.mediaType == MediaType.MOVIE) onPlayMovie(hero)
                                else onMediaClick(hero.id, hero.mediaType)
                            },
                            onOpenDetails = { onMediaClick(hero.id, hero.mediaType) }
                        )
                    }
                }

                if (state.failedRowCount > 0) {
                    item {
                        PartialFailureBanner(failedRows = state.failedRowCount, onRetry = onRetry)
                    }
                }

                if (history.isNotEmpty()) {
                    item {
                        ContinueWatchingRow(
                            history = history,
                            isTv = isTv,
                            cardWidth = cardWidth,
                            onMediaClick = onMediaClick,
                            onRemove = onRemoveFromHistory
                        )
                    }
                }

                if (state.trendingMovies.isNotEmpty()) {
                    item {
                        MediaCarousel(stringResource(R.string.home_trending_movies), state.trendingMovies, cardWidth, isTv, onMediaClick)
                    }
                }
                if (state.trendingTv.isNotEmpty()) {
                    item {
                        MediaCarousel(stringResource(R.string.home_trending_tv), state.trendingTv, cardWidth, isTv, onMediaClick)
                    }
                }
                if (state.popularMovies.isNotEmpty()) {
                    item {
                        MediaCarousel(stringResource(R.string.home_popular_movies), state.popularMovies, cardWidth, isTv, onMediaClick)
                    }
                }
                if (state.popularTv.isNotEmpty()) {
                    item {
                        MediaCarousel(stringResource(R.string.home_popular_tv), state.popularTv, cardWidth, isTv, onMediaClick)
                    }
                }
                if (state.topRatedMovies.isNotEmpty()) {
                    item {
                        MediaCarousel(stringResource(R.string.home_top_rated_movies), state.topRatedMovies, cardWidth, isTv, onMediaClick)
                    }
                }
            }
        }
    }
}

/** Left and right edge of the rows. */
private fun rowPadding(isTv: Boolean) = if (isTv) TvLayout.ScreenPadding else 16.dp

@Composable
private fun ContinueWatchingRow(
    history: List<WatchHistoryEntity>,
    isTv: Boolean,
    cardWidth: androidx.compose.ui.unit.Dp,
    onMediaClick: (Int, MediaType) -> Unit,
    onRemove: (String) -> Unit
) {
    var rowHasFocus by remember { mutableStateOf(false) }
    Column(modifier = Modifier.padding(top = 18.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = rowPadding(isTv))
        ) {
            Text(
                text = stringResource(R.string.home_continue_watching),
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            // A remote has no long press to discover: say how to reach Remove.
            if (isTv && rowHasFocus) {
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.tv_hold_for_options),
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(
            modifier = Modifier.onFocusChanged { rowHasFocus = it.hasFocus },
            contentPadding = PaddingValues(horizontal = rowPadding(isTv)),
            horizontalArrangement = Arrangement.spacedBy(if (isTv) TvLayout.CardSpacing else 12.dp)
        ) {
            items(history, key = { it.key }) { entry ->
                val type = if (entry.mediaType == "tv") MediaType.TV else MediaType.MOVIE
                MediaPosterCard(
                    item = MediaItem(
                        id = entry.mediaId,
                        title = entry.title,
                        overview = "",
                        posterUrl = entry.posterUrl,
                        backdropUrl = entry.backdropUrl,
                        releaseYear = "",
                        rating = 0.0,
                        mediaType = type
                    ),
                    cardWidth = cardWidth,
                    progress = if (entry.durationMs > 0L) entry.positionMs.toFloat() / entry.durationMs else null,
                    secondaryText = if (type == MediaType.TV) {
                        stringResource(R.string.season_episode_short, entry.seasonNumber, entry.episodeNumber)
                    } else "",
                    onRemove = { onRemove(entry.key) },
                    showMenuButton = !isTv,
                    onClick = { onMediaClick(entry.mediaId, type) }
                )
            }
        }
    }
}

/** How much of the banner's width its picture takes on TV. */
private const val TV_HERO_IMAGE_WIDTH = 0.7f

@Composable
private fun HeroBanner(
    item: MediaItem,
    isTv: Boolean,
    onWatchNow: () -> Unit,
    onOpenDetails: () -> Unit
) {
    val isUpcoming = remember(item.releaseDate) { ReleaseDates.isUpcoming(item.releaseDate) }
    val bannerHeight = if (isTv) 240.dp else 360.dp
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(bannerHeight)
    ) {
        // A title without a wide backdrop shows its poster: fetch it big enough for the banner.
        val bannerWidthPx = constraints.maxWidth
        val image = remember(item.backdropUrl, item.posterUrl, bannerWidthPx) {
            item.backdropUrl ?: item.posterUrl?.let {
                com.pokerlanka.mixflix.core.util.TmdbImages.posterForWidth(it, bannerWidthPx, maxWidth = 780)
            }
        }
        AsyncImage(
            model = image,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            // TV: the picture sits at the right, clear of the text. Cut from the bottom, not the faces.
            alignment = if (isTv) Alignment.TopCenter else Alignment.Center,
            modifier = if (isTv) Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(TV_HERO_IMAGE_WIDTH)
            else Modifier.fillMaxSize()
        )
        if (isTv) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .fillMaxWidth(TV_HERO_IMAGE_WIDTH)
                    .background(Brush.horizontalGradient(0f to AppBackground, 0.55f to Color.Transparent))
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (isTv) Brush.verticalGradient(0.6f to Color.Transparent, 1f to AppBackground)
                    else Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            AppBackground.copy(alpha = 0.55f),
                            AppBackground
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = if (isTv) TvLayout.ScreenPadding else 20.dp, vertical = 16.dp)
                .then(if (isTv) Modifier.widthIn(max = 420.dp) else Modifier)
        ) {
            Text(
                text = item.title,
                color = TextPrimary,
                fontSize = if (isTv) 28.sp else 24.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            if (isTv) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (item.rating > 0) {
                        Text("★ " + String.format("%.1f", item.rating), color = AppGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    if (item.releaseYear.isNotBlank()) Text(item.releaseYear, color = TextSecondary, fontSize = 13.sp)
                    Text(
                        stringResource(if (item.mediaType == MediaType.TV) R.string.search_type_tv else R.string.search_type_movies),
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                }
            } else {
                Text(
                    text = item.overview,
                    color = TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isUpcoming) {
                    // Not out yet: there is nothing to play, so don't offer to.
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(TextPrimary.copy(alpha = 0.12f))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.coming_on_date, ReleaseDates.display(item.releaseDate)),
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Button(
                        onClick = onWatchNow,
                        colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed),
                        modifier = Modifier.focusOutline(RoundedCornerShape(8.dp)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.home_watch_now), fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = onOpenDetails,
                    modifier = Modifier.focusOutline(RoundedCornerShape(8.dp)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(stringResource(R.string.home_details), color = TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun MediaCarousel(
    title: String,
    items: List<MediaItem>,
    cardWidth: androidx.compose.ui.unit.Dp,
    isTv: Boolean,
    onMediaClick: (Int, MediaType) -> Unit
) {
    Column(modifier = Modifier.padding(top = 18.dp)) {
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = rowPadding(isTv))
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = rowPadding(isTv)),
            horizontalArrangement = Arrangement.spacedBy(if (isTv) TvLayout.CardSpacing else 12.dp)
        ) {
            items(items, key = { "${it.mediaType}_${it.id}" }) { media ->
                MediaPosterCard(
                    item = media,
                    cardWidth = cardWidth,
                    onClick = { onMediaClick(media.id, media.mediaType) }
                )
            }
        }
    }
}

@Composable
private fun PartialFailureBanner(failedRows: Int, onRetry: () -> Unit) {
    androidx.compose.material3.Surface(
        color = AppWarningContainer,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = androidx.compose.ui.res.pluralStringResource(R.plurals.home_rows_failed, failedRows, failedRows),
                color = OnAppWarningContainer,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f)
            )
            androidx.compose.material3.TextButton(onClick = onRetry) {
                Text(stringResource(R.string.error_retry), color = MoviepireRed, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
