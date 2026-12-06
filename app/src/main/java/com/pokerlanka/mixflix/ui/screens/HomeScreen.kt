package com.pokerlanka.mixflix.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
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
import com.pokerlanka.mixflix.ui.theme.DarkBackground
import com.pokerlanka.mixflix.ui.theme.MoviepireRed
import com.pokerlanka.mixflix.ui.viewmodel.HomeUiState

@Composable
fun HomeScreen(
    state: HomeUiState,
    history: List<WatchHistoryEntity>,
    isTv: Boolean,
    onMediaClick: (Int, MediaType) -> Unit,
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
                    Text(stringResource(state.errorRes), color = Color.LightGray, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed)
                    ) {
                        Text(stringResource(R.string.error_retry))
                    }
                }
            }
        }
        else -> {
            val cardWidth = if (isTv) 150.dp else 124.dp
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(DarkBackground),
                contentPadding = PaddingValues(bottom = 28.dp)
            ) {
                state.heroItem?.let { hero ->
                    item {
                        HeroBanner(
                            item = hero,
                            isTv = isTv,
                            onOpenDetails = { onMediaClick(hero.id, hero.mediaType) }
                        )
                    }
                }

                if (history.isNotEmpty()) {
                    item {
                        MediaCarousel(
                            title = "Continue Watching",
                            items = history.map {
                                MediaItem(
                                    id = it.mediaId,
                                    title = it.title,
                                    overview = "",
                                    posterUrl = it.posterUrl,
                                    backdropUrl = it.backdropUrl,
                                    releaseYear = it.episodeTitle.orEmpty(),
                                    rating = 0.0,
                                    mediaType = if (it.mediaType == "tv") MediaType.TV else MediaType.MOVIE
                                )
                            },
                            cardWidth = cardWidth,
                            onMediaClick = onMediaClick
                        )
                    }
                }

                if (state.trendingMovies.isNotEmpty()) {
                    item {
                        MediaCarousel("Trending Movies", state.trendingMovies, cardWidth, onMediaClick)
                    }
                }
                if (state.trendingTv.isNotEmpty()) {
                    item {
                        MediaCarousel("Trending TV Series", state.trendingTv, cardWidth, onMediaClick)
                    }
                }
                if (state.popularMovies.isNotEmpty()) {
                    item {
                        MediaCarousel("Popular Movies", state.popularMovies, cardWidth, onMediaClick)
                    }
                }
                if (state.popularTv.isNotEmpty()) {
                    item {
                        MediaCarousel("Popular TV Series", state.popularTv, cardWidth, onMediaClick)
                    }
                }
                if (state.topRatedMovies.isNotEmpty()) {
                    item {
                        MediaCarousel("Top Rated Movies", state.topRatedMovies, cardWidth, onMediaClick)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroBanner(
    item: MediaItem,
    isTv: Boolean,
    onOpenDetails: () -> Unit
) {
    val bannerHeight = if (isTv) 320.dp else 360.dp
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(bannerHeight)
    ) {
        AsyncImage(
            model = item.backdropUrl ?: item.posterUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            DarkBackground.copy(alpha = 0.55f),
                            DarkBackground
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Text(
                text = item.title,
                color = Color.White,
                fontSize = if (isTv) 28.sp else 24.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = item.overview,
                color = Color(0xFFD0D0D8),
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onOpenDetails,
                    colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Watch Now", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onOpenDetails,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Details", color = Color.White)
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
    onMediaClick: (Int, MediaType) -> Unit
) {
    Column(modifier = Modifier.padding(top = 18.dp)) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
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
