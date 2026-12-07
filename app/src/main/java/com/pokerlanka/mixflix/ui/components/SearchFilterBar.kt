package com.pokerlanka.mixflix.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.model.SEARCH_LANGUAGES
import com.pokerlanka.mixflix.core.model.SearchFilters
import com.pokerlanka.mixflix.core.model.languageName
import com.pokerlanka.mixflix.core.model.SearchCategory
import com.pokerlanka.mixflix.core.model.SearchNetwork
import com.pokerlanka.mixflix.core.model.SearchProvider
import com.pokerlanka.mixflix.core.model.SearchSort
import com.pokerlanka.mixflix.core.model.YearRange
import com.pokerlanka.mixflix.core.model.SearchType
import com.pokerlanka.mixflix.ui.theme.DarkSurface
import com.pokerlanka.mixflix.ui.theme.MoviepireRed

@Composable
private fun yearLabel(range: YearRange): String {
    val (from, to) = range.bounds()
    return when {
        from == null -> stringResource(R.string.search_year_before, to!! + 1)
        from == to -> from.toString()
        else -> stringResource(R.string.search_year_range, from, to!!)
    }
}

/**
 * Filters under the search box. Row 1: type. Row 2: category, year, rating.
 * Row 3: sort, original language, and network (series only).
 * Only the choices [provider] can answer are offered.
 */
@Composable
fun SearchFilterBar(
    filters: SearchFilters,
    provider: SearchProvider,
    onChange: (SearchFilters) -> Unit,
    modifier: Modifier = Modifier
) {
    // Only categories that exist for the chosen type (and network) here: Film-Noir with
    // TV Series, for example, could only ever find nothing.
    val categoryOptions = provider.categories.filter { filters.copy(category = it).mediaTypes(provider).isNotEmpty() }
    Column(modifier = modifier) {
        FilterRow {
            items(SearchType.entries.size) { i ->
                val type = SearchType.entries[i]
                FilterPill(
                    label = stringResource(type.labelRes),
                    selected = filters.type == type,
                    onClick = {
                        // Networks are for series; picking Movies drops a chosen network. A
                        // category the new type does not have is dropped too.
                        val next = filters.copy(type = type, network = filters.network.takeIf { type != SearchType.MOVIE })
                        onChange(if (next.mediaTypes(provider).isEmpty()) next.copy(category = null) else next)
                    }
                )
            }
            if (filters.isActive) {
                item {
                    FilterPill(
                        label = stringResource(R.string.search_filter_clear),
                        selected = false,
                        leading = { Icon(Icons.Default.Close, null, modifier = Modifier.size(16.dp)) },
                        onClick = { onChange(SearchFilters()) }
                    )
                }
            }
        }
        FilterRow {
            item {
                DropdownFilter(
                    label = filters.category?.let { stringResource(it.labelRes) } ?: stringResource(R.string.search_filter_genre),
                    selected = filters.category != null,
                    options = listOf<SearchCategory?>(null) + categoryOptions,
                    optionLabel = { it?.let { c -> stringResource(c.labelRes) } ?: stringResource(R.string.search_filter_any_genre) },
                    isChosen = { it == filters.category },
                    onPick = { onChange(filters.copy(category = it)) }
                )
            }
            item {
                DropdownFilter(
                    label = filters.year?.let { yearLabel(it) } ?: stringResource(R.string.search_filter_year),
                    selected = filters.year != null,
                    options = listOf<YearRange?>(null) + YearRange.entries,
                    optionLabel = { it?.let { y -> yearLabel(y) } ?: stringResource(R.string.search_filter_any_year) },
                    isChosen = { it == filters.year },
                    onPick = { onChange(filters.copy(year = it)) }
                )
            }
            item {
                DropdownFilter(
                    label = if (filters.minRating > 0) stringResource(R.string.search_filter_rating_value, filters.minRating)
                    else stringResource(R.string.search_filter_rating),
                    selected = filters.minRating > 0,
                    options = provider.ratingOptions,
                    optionLabel = {
                        if (it == 0) stringResource(R.string.search_filter_any_rating)
                        else stringResource(R.string.search_filter_rating_value, it)
                    },
                    isChosen = { it == filters.minRating },
                    onPick = { onChange(filters.copy(minRating = it)) }
                )
            }
        }
        FilterRow {
            item {
                DropdownFilter(
                    label = stringResource(R.string.search_sort_value, stringResource(filters.sort.labelRes)),
                    selected = filters.sort != SearchSort.POPULAR,
                    options = provider.sorts,
                    optionLabel = { stringResource(it.labelRes) },
                    isChosen = { it == filters.sort },
                    onPick = { onChange(filters.copy(sort = it)) }
                )
            }
            item {
                DropdownFilter(
                    label = filters.language?.let { languageName(it) } ?: stringResource(R.string.search_filter_language),
                    selected = filters.language != null,
                    options = listOf<String?>(null) + SEARCH_LANGUAGES.sortedBy { languageName(it) },
                    optionLabel = { it?.let { l -> languageName(l) } ?: stringResource(R.string.search_filter_any_language) },
                    isChosen = { it == filters.language },
                    onPick = { onChange(filters.copy(language = it)) }
                )
            }
            if (filters.type != SearchType.MOVIE && provider.networks.isNotEmpty()) {
                item {
                    DropdownFilter(
                        label = filters.network?.displayName ?: stringResource(R.string.search_filter_network),
                        selected = filters.network != null,
                        options = listOf<SearchNetwork?>(null) + provider.networks,
                        optionLabel = { it?.displayName ?: stringResource(R.string.search_filter_any_network) },
                        isChosen = { it == filters.network },
                        onPick = {
                            // A network means series: a movies-only category no longer applies.
                            val next = filters.copy(network = it)
                            onChange(if (next.mediaTypes(provider).isEmpty()) next.copy(category = null) else next)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterRow(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 2.dp),
        content = content
    )
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    // On TV the focused chip needs a clear outline; the default focus tint is hard to see.
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    FilterChip(
        selected = selected,
        onClick = onClick,
        interactionSource = interaction,
        border = if (focused) BorderStroke(2.dp, Color.White)
        else FilterChipDefaults.filterChipBorder(enabled = true, selected = selected),
        label = { Text(label) },
        leadingIcon = leading ?: if (selected) {
            { Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp)) }
        } else null,
        trailingIcon = trailing,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = DarkSurface,
            labelColor = Color.LightGray,
            iconColor = Color.LightGray,
            selectedContainerColor = MoviepireRed,
            selectedLabelColor = Color.White,
            selectedLeadingIconColor = Color.White,
            selectedTrailingIconColor = Color.White
        )
    )
}

@Composable
private fun <T> DropdownFilter(
    label: String,
    selected: Boolean,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    isChosen: (T) -> Boolean,
    onPick: (T) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterPill(
            label = label,
            selected = selected,
            trailing = { Icon(Icons.Default.ArrowDropDown, null, modifier = Modifier.size(18.dp)) },
            onClick = { open = true }
        )
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.heightIn(max = 360.dp)
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    trailingIcon = if (isChosen(option)) {
                        { Icon(Icons.Default.Check, null, tint = MoviepireRed) }
                    } else null,
                    onClick = {
                        open = false
                        onPick(option)
                    }
                )
            }
        }
    }
}
