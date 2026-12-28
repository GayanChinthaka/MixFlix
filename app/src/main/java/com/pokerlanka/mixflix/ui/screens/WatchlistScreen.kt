package com.pokerlanka.mixflix.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.database.WatchedEntity
import com.pokerlanka.mixflix.core.database.WatchlistEntity
import com.pokerlanka.mixflix.core.model.MediaItem
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.ui.components.MediaPosterCard
import com.pokerlanka.mixflix.ui.theme.AppBackground
import com.pokerlanka.mixflix.ui.theme.AppBorder
import com.pokerlanka.mixflix.ui.theme.AppSurface
import com.pokerlanka.mixflix.ui.theme.MoviepireRed
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.ui.theme.TextSecondary
import com.pokerlanka.mixflix.ui.theme.TvLayout
import com.pokerlanka.mixflix.ui.components.focusOutline
import androidx.compose.foundation.shape.CircleShape

/** The two lists on the My List tab. */
enum class MyListSection { WATCHLIST, WATCHED }

/** One card on the My List tab, from either list. */
private data class ListCard(val key: String, val item: MediaItem)

/**
 * The My List tab: the watchlist (titles to watch) and the Watched list (titles the viewer
 * marked as watched), one at a time.
 */
@Composable
fun WatchlistScreen(
    watchlist: List<WatchlistEntity>,
    watched: List<WatchedEntity>,
    section: MyListSection,
    isTv: Boolean,
    onSectionChange: (MyListSection) -> Unit,
    onMediaClick: (Int, MediaType) -> Unit,
    onRemoveFromWatchlist: (String) -> Unit,
    onRemoveFromWatched: (String) -> Unit,
    /** Saves both lists to a file the viewer chooses. */
    onExport: () -> Unit = {},
    /** Adds the titles of a file the viewer chooses to both lists. */
    onImport: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
            .padding(horizontal = if (isTv) TvLayout.ScreenPadding else 16.dp)
            .padding(top = 16.dp, bottom = if (isTv) 0.dp else 16.dp)
    ) {
        var gridHasFocus by remember { mutableStateOf(false) }
        val sectionChips: @Composable () -> Unit = {
            SectionChip(
                label = stringResource(R.string.my_list_watchlist, watchlist.size),
                icon = Icons.Default.Bookmark,
                selected = section == MyListSection.WATCHLIST,
                onClick = { onSectionChange(MyListSection.WATCHLIST) }
            )
            SectionChip(
                label = stringResource(R.string.my_list_watched, watched.size),
                icon = Icons.Default.CheckCircle,
                selected = section == MyListSection.WATCHED,
                onClick = { onSectionChange(MyListSection.WATCHED) }
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.my_list_title),
                color = TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = if (isTv) Modifier.padding(end = 20.dp) else Modifier.weight(1f)
            )
            if (isTv) {
                // One line for all of it: a TV screen is low, and the posters need the height.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { sectionChips() }
                Text(
                    text = if (gridHasFocus) stringResource(R.string.tv_hold_for_options) else "",
                    color = TextMuted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
            }
            var menuOpen by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.focusOutline(CircleShape)) {
                    Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.my_list_more), tint = TextPrimary)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.my_list_export)) },
                        leadingIcon = { Icon(Icons.Default.FileUpload, contentDescription = null) },
                        onClick = { menuOpen = false; onExport() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.my_list_import)) },
                        leadingIcon = { Icon(Icons.Default.FileDownload, contentDescription = null) },
                        onClick = { menuOpen = false; onImport() }
                    )
                }
            }
        }
        Spacer(Modifier.height(if (isTv) 4.dp else 12.dp))
        if (!isTv) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { sectionChips() }
            Spacer(Modifier.height(14.dp))
        }

        val cards = when (section) {
            MyListSection.WATCHLIST -> watchlist.map {
                ListCard(it.key, mediaItem(it.mediaId, it.mediaType, it.title, it.posterUrl, it.backdropUrl, it.releaseYear, it.rating))
            }
            MyListSection.WATCHED -> watched.map {
                ListCard(it.key, mediaItem(it.mediaId, it.mediaType, it.title, it.posterUrl, it.backdropUrl, it.releaseYear, it.rating))
            }
        }
        val removeLabel = stringResource(
            if (section == MyListSection.WATCHLIST) R.string.card_remove_from_watchlist
            else R.string.card_remove_from_watched
        )

        if (cards.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(
                        if (section == MyListSection.WATCHLIST) R.string.watchlist_empty else R.string.watched_empty
                    ),
                    color = TextMuted,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyVerticalGrid(
                columns = if (isTv) GridCells.Fixed(TvLayout.GRID_COLUMNS) else GridCells.Adaptive(minSize = 115.dp),
                // On TV, room above for a focused card to grow.
                contentPadding = PaddingValues(top = if (isTv) 10.dp else 0.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(if (isTv) TvLayout.CardSpacing else 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.onFocusChanged { gridHasFocus = it.hasFocus }
            ) {
                items(cards, key = { "${section.name}_${it.key}" }) { card ->
                    MediaPosterCard(
                        item = card.item,
                        cardWidth = if (isTv) TvLayout.CardWidth else 120.dp,
                        onRemove = {
                            if (section == MyListSection.WATCHLIST) onRemoveFromWatchlist(card.key)
                            else onRemoveFromWatched(card.key)
                        },
                        removeLabel = removeLabel,
                        showMenuButton = !isTv,
                        onClick = { onMediaClick(card.item.id, card.item.mediaType) }
                    )
                }
            }
        }
    }
}

private fun mediaItem(
    id: Int,
    type: String,
    title: String,
    posterUrl: String?,
    backdropUrl: String?,
    releaseYear: String,
    rating: Double
) = MediaItem(
    id = id,
    title = title,
    overview = "",
    posterUrl = posterUrl,
    backdropUrl = backdropUrl,
    releaseYear = releaseYear,
    rating = rating,
    mediaType = if (type == "tv") MediaType.TV else MediaType.MOVIE
)

@Composable
private fun SectionChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    // On TV the focused chip needs a clear outline; the default focus tint is hard to see.
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    FilterChip(
        selected = selected,
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(50),
        border = if (focused) BorderStroke(2.dp, TextPrimary)
        else FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = AppBorder,
            selectedBorderColor = MoviepireRed,
            borderWidth = 1.dp,
            selectedBorderWidth = 1.dp
        ),
        label = {
            Text(label, maxLines = 1, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = AppSurface,
            labelColor = TextSecondary,
            iconColor = TextMuted,
            selectedContainerColor = MoviepireRed,
            selectedLabelColor = Color.White,
            selectedLeadingIconColor = Color.White
        )
    )
}
