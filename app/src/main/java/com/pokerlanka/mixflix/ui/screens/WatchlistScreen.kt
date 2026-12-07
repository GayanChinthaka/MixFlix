package com.pokerlanka.mixflix.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.pokerlanka.mixflix.ui.theme.AppBackground
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.database.WatchlistEntity
import com.pokerlanka.mixflix.core.model.MediaItem
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.ui.components.MediaPosterCard

@Composable
fun WatchlistScreen(
    items: List<WatchlistEntity>,
    isTv: Boolean,
    onMediaClick: (Int, MediaType) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
            .padding(16.dp)
    ) {
        Text(
            text = stringResource(R.string.watchlist_title),
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(14.dp))

        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.watchlist_empty), color = TextMuted)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (isTv) 150.dp else 115.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(items, key = { it.key }) { entity ->
                    MediaPosterCard(
                        item = MediaItem(
                            id = entity.mediaId,
                            title = entity.title,
                            overview = "",
                            posterUrl = entity.posterUrl,
                            backdropUrl = entity.backdropUrl,
                            releaseYear = entity.releaseYear,
                            rating = entity.rating,
                            mediaType = if (entity.mediaType == "tv") MediaType.TV else MediaType.MOVIE
                        ),
                        cardWidth = if (isTv) 150.dp else 120.dp,
                        onClick = {
                            onMediaClick(
                                entity.mediaId,
                                if (entity.mediaType == "tv") MediaType.TV else MediaType.MOVIE
                            )
                        }
                    )
                }
            }
        }
    }
}
