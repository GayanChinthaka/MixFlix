package com.pokerlanka.mixflix.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixflix.ui.theme.AppBorder
import com.pokerlanka.mixflix.ui.theme.AppSurface
import com.pokerlanka.mixflix.ui.theme.AppSurfaceVariant
import com.pokerlanka.mixflix.ui.theme.IsAppThemeDark
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.ui.theme.TextSecondary
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.model.SEARCH_LANGUAGES
import com.pokerlanka.mixflix.core.model.SearchCategory
import com.pokerlanka.mixflix.core.model.SearchFilters
import com.pokerlanka.mixflix.core.model.SearchNetwork
import com.pokerlanka.mixflix.core.model.SEARCH_RATING_OPTIONS
import com.pokerlanka.mixflix.core.model.SearchSort
import com.pokerlanka.mixflix.core.model.SearchType
import com.pokerlanka.mixflix.core.model.YearRange
import com.pokerlanka.mixflix.core.model.languageName
import com.pokerlanka.mixflix.ui.theme.MoviepireRed

private val ChosenTint = MoviepireRed.copy(alpha = 0.16f)

/** A lighter red on dark, so a chosen filter reads well; the brand red on light. */
private val ChosenAccent: Color
    @Composable @ReadOnlyComposable get() = if (IsAppThemeDark) Color(0xFFFF5A62) else MoviepireRed

@Composable
private fun yearLabel(range: YearRange): String {
    val (from, to) = range.bounds()
    return when {
        from == null -> stringResource(R.string.search_year_before, to!! + 1)
        from == to -> from.toString()
        else -> stringResource(R.string.search_year_range, from, to!!)
    }
}

private val SearchType.icon: ImageVector
    get() = when (this) {
        SearchType.ALL -> Icons.Outlined.GridView
        SearchType.MOVIE -> Icons.Outlined.Movie
        SearchType.TV -> Icons.Outlined.Tv
    }

/**
 * Filters under the search box. Row 1: type. Row 2: category, year, rating. Row 3: sort,
 * original language, and network (series only). Row 4: Released only, and Clear all once
 * anything is chosen. Clear all sits in its own row, so on narrow phones it never pushes
 * the type chips off the screen.
 *
 * A chosen filter is outlined in red, shows its value, and has an × that clears just that
 * filter. On TV, where the × cannot take focus, "Any" at the top of each list does the same.
 *
 * [singleRow] puts every chip in one row that scrolls sideways: a TV screen is too low for four.
 */
@Composable
fun SearchFilterBar(
    filters: SearchFilters,
    onChange: (SearchFilters) -> Unit,
    modifier: Modifier = Modifier,
    singleRow: Boolean = false
) {
    // Only categories that exist for the chosen type (and network) here: Film-Noir with
    // TV Series, for example, could only ever find nothing.
    val categoryOptions = SearchCategory.entries.filter { filters.copy(category = it).mediaTypes().isNotEmpty() }
    val typeChips: LazyListScope.() -> Unit = {
        items(SearchType.entries.size) { i ->
            val type = SearchType.entries[i]
            FilterPill(
                label = stringResource(type.labelRes),
                icon = type.icon,
                selected = filters.type == type,
                solid = true,
                onClick = {
                    // Networks are for series; picking Movies drops a chosen network. A
                    // category the new type does not have is dropped too.
                    val next = filters.copy(type = type, network = filters.network.takeIf { type != SearchType.MOVIE })
                    onChange(if (next.mediaTypes().isEmpty()) next.copy(category = null) else next)
                }
            )
        }
    }
    val detailChips: LazyListScope.() -> Unit = {
        item {
            DropdownFilter(
                icon = Icons.Outlined.Category,
                name = stringResource(R.string.search_filter_genre),
                value = filters.category?.let { stringResource(it.labelRes) },
                onClear = { onChange(filters.copy(category = null)) },
                options = listOf<SearchCategory?>(null) + categoryOptions,
                optionLabel = { it?.let { c -> stringResource(c.labelRes) } ?: stringResource(R.string.search_filter_any_genre) },
                isChosen = { it == filters.category },
                onPick = { onChange(filters.copy(category = it)) }
            )
        }
        item {
            DropdownFilter(
                icon = Icons.Outlined.CalendarMonth,
                name = stringResource(R.string.search_filter_year),
                value = filters.year?.let { yearLabel(it) },
                onClear = { onChange(filters.copy(year = null)) },
                options = listOf<YearRange?>(null) + YearRange.entries,
                optionLabel = { it?.let { y -> yearLabel(y) } ?: stringResource(R.string.search_filter_any_year) },
                isChosen = { it == filters.year },
                onPick = { onChange(filters.copy(year = it)) }
            )
        }
        item {
            DropdownFilter(
                icon = Icons.Outlined.StarOutline,
                name = stringResource(R.string.search_filter_rating),
                value = if (filters.minRating > 0) stringResource(R.string.search_filter_rating_value, filters.minRating) else null,
                onClear = { onChange(filters.copy(minRating = 0)) },
                options = SEARCH_RATING_OPTIONS,
                optionLabel = {
                    if (it == 0) stringResource(R.string.search_filter_any_rating)
                    else stringResource(R.string.search_filter_rating_value, it)
                },
                isChosen = { it == filters.minRating },
                onPick = { onChange(filters.copy(minRating = it)) }
            )
        }
    }
    val orderChips: LazyListScope.() -> Unit = {
        item {
            val sortLabel = stringResource(R.string.search_sort_value, stringResource(filters.sort.labelRes))
            DropdownFilter(
                icon = Icons.AutoMirrored.Outlined.Sort,
                name = sortLabel,
                value = sortLabel.takeIf { filters.sort != SearchSort.POPULAR },
                onClear = { onChange(filters.copy(sort = SearchSort.POPULAR)) },
                options = SearchSort.entries,
                optionLabel = { stringResource(it.labelRes) },
                isChosen = { it == filters.sort },
                onPick = { onChange(filters.copy(sort = it)) }
            )
        }
        item {
            DropdownFilter(
                icon = Icons.Outlined.Language,
                name = stringResource(R.string.search_filter_language),
                value = filters.language?.let { languageName(it) },
                onClear = { onChange(filters.copy(language = null)) },
                options = listOf<String?>(null) + SEARCH_LANGUAGES.sortedBy { languageName(it) },
                optionLabel = { it?.let { l -> languageName(l) } ?: stringResource(R.string.search_filter_any_language) },
                isChosen = { it == filters.language },
                onPick = { onChange(filters.copy(language = it)) }
            )
        }
        if (filters.type != SearchType.MOVIE) {
            item {
                DropdownFilter(
                    icon = Icons.Outlined.LiveTv,
                    name = stringResource(R.string.search_filter_network),
                    value = filters.network?.displayName,
                    onClear = { onChange(filters.copy(network = null)) },
                    options = listOf<SearchNetwork?>(null) + SearchNetwork.entries,
                    optionLabel = { it?.displayName ?: stringResource(R.string.search_filter_any_network) },
                    isChosen = { it == filters.network },
                    onPick = {
                        // A network means series: a movies-only category no longer applies.
                        val next = filters.copy(network = it)
                        onChange(if (next.mediaTypes().isEmpty()) next.copy(category = null) else next)
                    }
                )
            }
        }
    }
    val releasedOnly: @Composable () -> Unit = {
        FilterPill(
            label = stringResource(R.string.search_filter_released_only),
            icon = Icons.Outlined.EventAvailable,
            selected = filters.releasedOnly,
            onClick = { onChange(filters.copy(releasedOnly = !filters.releasedOnly)) }
        )
    }
    val clearAll: @Composable () -> Unit = {
        FilterPill(
            label = stringResource(R.string.search_filter_clear_all, filters.activeCount),
            icon = Icons.Default.Close,
            selected = false,
            labelColor = ChosenAccent,
            iconColor = ChosenAccent,
            onClick = { onChange(SearchFilters()) }
        )
    }
    if (singleRow) {
        FilterRow(modifier) {
            typeChips()
            detailChips()
            orderChips()
            item { releasedOnly() }
            if (filters.isActive) item { clearAll() }
        }
        return
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        FilterRow(content = typeChips)
        FilterRow(content = detailChips)
        FilterRow(content = orderChips)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
        ) {
            releasedOnly()
            Spacer(Modifier.weight(1f))
            if (filters.isActive) {
                Spacer(Modifier.width(8.dp))
                clearAll()
            }
        }
    }
}

@Composable
private fun FilterRow(modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) {
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 2.dp),
        content = content
    )
}

/**
 * One chip. [solid] chips (the type) fill red when chosen; filter chips get a red outline
 * and tint, so several chosen filters stay easy on the eye.
 */
@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    solid: Boolean = false,
    labelColor: Color = TextSecondary,
    iconColor: Color = TextMuted,
    trailing: (@Composable () -> Unit)? = null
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
            selectedBorderColor = if (solid) MoviepireRed else ChosenAccent,
            borderWidth = 1.dp,
            selectedBorderWidth = 1.dp
        ),
        label = { Text(label, maxLines = 1, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
        leadingIcon = icon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(16.dp)) } },
        trailingIcon = trailing,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = AppSurface,
            labelColor = labelColor,
            iconColor = iconColor,
            selectedContainerColor = if (solid) MoviepireRed else ChosenTint,
            selectedLabelColor = if (solid) Color.White else TextPrimary,
            selectedLeadingIconColor = if (solid) Color.White else ChosenAccent,
            selectedTrailingIconColor = if (solid) Color.White else TextPrimary
        )
    )
}

/**
 * A chip that opens a list. With nothing chosen it shows [name] and an arrow; with [value]
 * chosen it shows the value and an × that calls [onClear].
 */
@Composable
private fun <T> DropdownFilter(
    icon: ImageVector,
    name: String,
    value: String?,
    onClear: () -> Unit,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    isChosen: (T) -> Boolean,
    onPick: (T) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterPill(
            label = value ?: name,
            icon = icon,
            selected = value != null,
            onClick = { open = true },
            trailing = {
                if (value != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onClear)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.search_filter_clear_one, value),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        )
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(14.dp),
            containerColor = AppSurfaceVariant,
            modifier = Modifier.heightIn(max = 380.dp)
        ) {
            options.forEach { option ->
                val chosen = isChosen(option)
                DropdownMenuItem(
                    text = {
                        Text(
                            optionLabel(option),
                            fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    trailingIcon = if (chosen) {
                        { Icon(Icons.Default.Check, contentDescription = null, tint = ChosenAccent) }
                    } else null,
                    colors = MenuDefaults.itemColors(
                        textColor = if (chosen) ChosenAccent else TextPrimary
                    ),
                    onClick = {
                        open = false
                        onPick(option)
                    }
                )
            }
        }
    }
}
