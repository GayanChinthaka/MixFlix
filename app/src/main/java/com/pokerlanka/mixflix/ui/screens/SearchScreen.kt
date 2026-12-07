package com.pokerlanka.mixflix.ui.screens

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
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.text.input.ImeAction
import com.pokerlanka.mixflix.core.model.MediaItem
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.SearchFilters
import com.pokerlanka.mixflix.core.model.SearchProvider
import com.pokerlanka.mixflix.ui.components.MediaPosterCard
import com.pokerlanka.mixflix.ui.components.SearchFilterBar
import com.pokerlanka.mixflix.ui.theme.DarkBackground
import com.pokerlanka.mixflix.ui.theme.DarkSurface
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
    provider: SearchProvider = SearchProvider.TMDB,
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(16.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.search_placeholder), color = Color.Gray) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.LightGray) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.search_clear), tint = Color.LightGray)
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MoviepireRed,
                unfocusedBorderColor = Color.DarkGray,
                focusedContainerColor = DarkSurface,
                unfocusedContainerColor = DarkSurface,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(8.dp))
        SearchFilterBar(filters = filters, provider = provider, onChange = onFiltersChange, modifier = Modifier.fillMaxWidth())
        if (query.isNotBlank() && filters.hasBrowseOnlyFilters(provider)) {
            Text(
                stringResource(R.string.search_browse_only_note),
                color = Color(0xFFFFD54F),
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Spacer(Modifier.height(8.dp))

        when {
            isSearching -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MoviepireRed)
                }
            }
            query.isBlank() && !filters.isActive -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.search_hint), color = Color.Gray, fontSize = 15.sp)
                }
            }
            errorRes != null -> {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.search_error_title), color = Color.White, fontSize = 16.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(errorRes), color = Color.Gray, fontSize = 14.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed)
                        ) { Text(stringResource(R.string.error_retry)) }
                    }
                }
            }
            results.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (query.isBlank()) stringResource(R.string.search_no_filter_results)
                        else stringResource(R.string.search_no_results, query),
                        color = Color.Gray,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
            else -> {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = if (isTv) 150.dp else 115.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(results, key = { "${it.mediaType}_${it.id}" }) { item ->
                        MediaPosterCard(
                            item = item,
                            cardWidth = if (isTv) 150.dp else 120.dp,
                            onClick = {
                                keyboard?.hide()
                                onMediaClick(item.id, item.mediaType)
                            }
                        )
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
                                Text(stringResource(R.string.search_load_more_failed), color = Color.Gray, fontSize = 14.sp)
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
