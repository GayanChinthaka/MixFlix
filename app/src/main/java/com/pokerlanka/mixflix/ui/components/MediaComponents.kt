package com.pokerlanka.mixflix.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.ui.res.stringResource
import com.pokerlanka.mixflix.ui.theme.AppSurface
import com.pokerlanka.mixflix.ui.theme.AppSurfaceVariant
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.ui.theme.TextSecondary
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.model.MediaItem
import com.pokerlanka.mixflix.core.model.ReleaseDates
import com.pokerlanka.mixflix.ui.theme.MoviepireRed

/**
 * Poster card used in rows and grids.
 *
 * @param progress watched fraction (0..1) for Continue Watching, or null for no bar.
 * @param secondaryText line under the title; defaults to the release year.
 * @param onRemove when set, the card has a menu with one item, [removeLabel], that calls it.
 *   A long press opens the menu; on a TV remote, holding OK or pressing Menu does.
 * @param showMenuButton also show a ⋮ button next to the title (touch screens), so the menu
 *   can be found without knowing about the long press.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaPosterCard(
    item: MediaItem,
    cardWidth: Dp = 130.dp,
    progress: Float? = null,
    secondaryText: String? = null,
    onRemove: (() -> Unit)? = null,
    removeLabel: String? = null,
    showMenuButton: Boolean = false,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    // Set when the menu was opened from the remote, so its item takes focus straight away.
    var menuFromKey by remember { mutableStateOf(false) }
    // OK has been held long enough: open the menu on release instead of the title.
    var heldForMenu by remember { mutableStateOf(false) }
    val longPressMs = LocalViewConfiguration.current.longPressTimeoutMillis
    val scale by animateFloatAsState(if (isFocused) 1.07f else 1f, label = "cardScale")
    val isUpcoming = remember(item.releaseDate) { ReleaseDates.isUpcoming(item.releaseDate) }

    Column(
        modifier = Modifier
            .width(cardWidth)
            .scale(scale)
            .then(
                // combinedClickable in this Compose version has no long press for keys, so a
                // held OK on a remote would only open the title. Handle OK here instead.
                if (onRemove == null) Modifier else Modifier.onPreviewKeyEvent { event ->
                    val native = event.nativeKeyEvent
                    when {
                        // Keys on the ⋮ button inside the card are for that button.
                        !isFocused -> false
                        event.key == Key.Menu -> {
                            if (event.type == KeyEventType.KeyUp) {
                                menuFromKey = true
                                showMenu = true
                            }
                            true
                        }
                        event.key != Key.DirectionCenter && event.key != Key.Enter &&
                            event.key != Key.NumPadEnter -> false
                        event.type == KeyEventType.KeyDown -> {
                            if (native.repeatCount == 0) heldForMenu = false
                            else if (native.eventTime - native.downTime >= longPressMs) heldForMenu = true
                            true
                        }
                        event.type == KeyEventType.KeyUp -> {
                            if (heldForMenu) {
                                heldForMenu = false
                                menuFromKey = true
                                showMenu = true
                            } else {
                                onClick()
                            }
                            true
                        }
                        else -> false
                    }
                }
            )
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onRemove?.let { { showMenu = true } }
            )
    ) {
        Card(
            shape = RoundedCornerShape(10.dp),
            border = if (isFocused) BorderStroke(2.5.dp, TextPrimary) else null,
            colors = CardDefaults.cardColors(containerColor = AppSurfaceVariant),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
        ) {
            androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                // No poster on TMDB, or it failed to load: show the title instead of an empty grey box.
                var imageFailed by remember(item.posterUrl) { mutableStateOf(false) }
                // Download the poster at the size this card is drawn, not larger.
                val widthPx = constraints.maxWidth
                val posterUrl = remember(item.posterUrl, widthPx) {
                    item.posterUrl?.let { com.pokerlanka.mixflix.core.util.TmdbImages.posterForWidth(it, widthPx) }
                }
                if (posterUrl.isNullOrBlank() || imageFailed) {
                    PosterFallback(title = item.title, showIcon = imageFailed)
                } else {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        onError = { imageFailed = true },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (isUpcoming) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MoviepireRed)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.coming_soon_badge),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else if (item.rating > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = String.format("%.1f", item.rating),
                            color = Color(0xFFFFD54F),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        color = MoviepireRed,
                        trackColor = Color.Black.copy(alpha = 0.6f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(4.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        color = if (isFocused) TextPrimary else TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // Kept when empty, so every card is as tall as its neighbours. On a remote, Down
                    // would otherwise move to a taller card in the same row, not to the next row.
                    Text(
                        text = secondaryText ?: item.releaseYear,
                        color = TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onRemove != null && showMenuButton) {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.card_more_options),
                            tint = TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            if (onRemove != null) {
                val itemFocus = remember { FocusRequester() }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = {
                        showMenu = false
                        menuFromKey = false
                    }
                ) {
                    DropdownMenuItem(
                        text = { Text(removeLabel ?: stringResource(R.string.card_remove_from_continue_watching)) },
                        onClick = {
                            showMenu = false
                            menuFromKey = false
                            onRemove()
                        },
                        modifier = Modifier.focusRequester(itemFocus)
                    )
                }
                if (showMenu && menuFromKey) {
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        // The menu opens in its own window: wait until its item can take focus.
                        repeat(10) {
                            androidx.compose.runtime.withFrameNanos { }
                            if (runCatching { itemFocus.requestFocus() }.isSuccess) return@LaunchedEffect
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PosterFallback(title: String, showIcon: Boolean) {
    Column(
        modifier = Modifier.fillMaxSize().padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (showIcon) {
            Icon(
                Icons.Default.BrokenImage,
                contentDescription = stringResource(R.string.image_unavailable),
                tint = TextMuted,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
        Text(
            text = title,
            color = TextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun RemoteMiniBar(
    tvName: String,
    nowPlayingTitle: String?,
    onControl: (String) -> Unit
) {
    Surface(
        color = AppSurface,
        border = BorderStroke(1.dp, MoviepireRed.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    Icons.Default.CastConnected,
                    contentDescription = null,
                    tint = MoviepireRed,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = stringResource(R.string.remote_tv_name, tvName),
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = nowPlayingTitle ?: stringResource(R.string.remote_ready_to_cast),
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onControl("SEEK_BACKWARD") }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Replay10, contentDescription = stringResource(R.string.remote_rewind), tint = TextPrimary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { onControl("TOGGLE_PLAY") }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Pause, contentDescription = stringResource(R.string.remote_play_pause), tint = TextPrimary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { onControl("SEEK_FORWARD") }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Forward10, contentDescription = stringResource(R.string.remote_forward), tint = TextPrimary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { onControl("STOP") }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Stop, contentDescription = stringResource(R.string.remote_stop), tint = MoviepireRed, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}
