package com.pokerlanka.mixflix.ui.screens

import com.pokerlanka.mixflix.ui.components.focusOutline
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.annotation.StringRes
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.pokerlanka.mixflix.ui.theme.AppBackground
import com.pokerlanka.mixflix.ui.theme.AppBorder
import com.pokerlanka.mixflix.ui.theme.AppGold
import com.pokerlanka.mixflix.ui.theme.AppSurface
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.ui.theme.TextSecondary
import com.pokerlanka.mixflix.R
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.focus.onFocusChanged
import com.pokerlanka.mixflix.ui.theme.TvLayout
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.text.input.ImeAction
import com.pokerlanka.mixflix.core.model.MediaItem
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.SearchFilters
import com.pokerlanka.mixflix.ui.components.MediaPosterCard
import com.pokerlanka.mixflix.ui.components.SearchFilterBar
import com.pokerlanka.mixflix.ui.theme.MoviepireRed

@Composable
fun SearchScreen(
    query: String,
    results: List<MediaItem>,
    isSearching: Boolean,
    isLoadingMore: Boolean = false,
    loadMoreFailed: Boolean = false,
    isTv: Boolean,
    @StringRes errorRes: Int? = null,
    filters: SearchFilters = SearchFilters(),
    /** Owned by the caller, so the scroll position survives opening a title and coming back. */
    gridState: LazyGridState = rememberLazyGridState(),
    onFiltersChange: (SearchFilters) -> Unit = {},
    onQueryChange: (String) -> Unit,
    onRetry: () -> Unit = {},
    onLoadMore: () -> Unit = {},
    onRetryLoadMore: () -> Unit = {},
    onMediaClick: (Int, MediaType) -> Unit
) {
    val keyboard = LocalSoftwareKeyboardController.current
    // Scrolling the results means the viewer is done typing.
    LaunchedEffect(gridState.isScrollInProgress) {
        if (gridState.isScrollInProgress) keyboard?.hide()
    }
    LaunchedEffect(gridState, results.size, isLoadingMore) {
        snapshotFlow {
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = gridState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 6
        }.distinctUntilChanged().collect { nearEnd ->
            if (nearEnd && !isLoadingMore) onLoadMore()
        }
    }

    // TV: past the first row of results, the search box and filters make way for more results.
    // Going back up to the first row brings them back.
    var focusedResult by remember { mutableIntStateOf(0) }
    LaunchedEffect(query, filters) { focusedResult = 0 }
    val resultsOnly = isTv && !isSearching && errorRes == null && results.isNotEmpty() && focusedResult >= TvLayout.GRID_COLUMNS

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
            .padding(horizontal = if (isTv) TvLayout.ScreenPadding else 16.dp)
            .padding(top = 16.dp, bottom = if (isTv) 0.dp else 16.dp)
    ) {
        AnimatedVisibility(visible = !resultsOnly) {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text(stringResource(R.string.search_placeholder), color = TextMuted) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.search_clear), tint = TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MoviepireRed,
                        unfocusedBorderColor = AppBorder,
                        focusedContainerColor = AppSurface,
                        unfocusedContainerColor = AppSurface,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(8.dp))
                SearchFilterBar(filters = filters, onChange = onFiltersChange, modifier = Modifier.fillMaxWidth(), singleRow = isTv)
                if (query.isNotBlank() && filters.hasBrowseOnlyFilters) {
                    Text(
                        stringResource(R.string.search_browse_only_note),
                        color = AppGold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        when {
            isSearching -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MoviepireRed)
                }
            }
            query.isBlank() && !filters.isActive -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.search_hint), color = TextMuted, fontSize = 15.sp)
                }
            }
            errorRes != null -> {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.search_error_title), color = TextPrimary, fontSize = 16.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(errorRes), color = TextMuted, fontSize = 14.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed),
                            modifier = Modifier.focusOutline(ButtonDefaults.shape)
                        ) { Text(stringResource(R.string.error_retry)) }
                    }
                }
            }
            results.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (query.isBlank()) stringResource(R.string.search_no_filter_results)
                        else stringResource(R.string.search_no_results, query),
                        color = TextMuted,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
            else -> {
                LazyVerticalGrid(
                    state = gridState,
                    columns = if (isTv) GridCells.Fixed(TvLayout.GRID_COLUMNS) else GridCells.Adaptive(minSize = 115.dp),
                    // On TV, room above for a focused card to grow.
                    contentPadding = PaddingValues(top = if (isTv) 10.dp else 0.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (isTv) TvLayout.CardSpacing else 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    itemsIndexed(results, key = { _, it -> "${it.mediaType}_${it.id}" }) { index, item ->
                        Box(
                            modifier = Modifier.onFocusChanged { if (it.hasFocus) focusedResult = index },
                            // The card fills its grid cell.
                            propagateMinConstraints = true
                        ) {
                            MediaPosterCard(
                                item = item,
                                cardWidth = if (isTv) TvLayout.CardWidth else 120.dp,
                                onClick = {
                                    keyboard?.hide()
                                    onMediaClick(item.id, item.mediaType)
                                }
                            )
                        }
                    }
                    if (isLoadingMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = MoviepireRed)
                            }
                        }
                    } else if (loadMoreFailed) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(stringResource(R.string.search_load_more_failed), color = TextMuted, fontSize = 14.sp)
                                TextButton(onClick = onRetryLoadMore) {
                                    Text(stringResource(R.string.error_retry), color = MoviepireRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
