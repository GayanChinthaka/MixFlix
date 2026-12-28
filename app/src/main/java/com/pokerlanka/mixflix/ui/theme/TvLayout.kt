package com.pokerlanka.mixflix.ui.theme

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp

/** Sizes shared by the TV screens. A TV is 960 x 540 dp. */
object TvLayout {
    val RailWidth = 72.dp

    /** Left and right edge of a screen. Also leaves room for a focused card to grow. */
    val ScreenPadding = 24.dp
    val CardWidth = 122.dp
    val CardSpacing = 16.dp

    /** Cards across the Search and My List grids; each is about [CardWidth] wide. */
    const val GRID_COLUMNS = 6
}

/**
 * Where a list on TV scrolls to as focus moves: the focused item's top (or left) edge rests at
 * [fraction] of the list, so what comes before and after it stays in view.
 */
@OptIn(ExperimentalFoundationApi::class)
private class PivotScrollSpec(private val fraction: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        // An item too tall to fit below the resting place goes against the far edge instead.
        val target = (fraction * containerSize).coerceAtMost((containerSize - size).coerceAtLeast(0f))
        return offset - target
    }
}

/**
 * Scrolls the lists in [content] the TV way, the focused item resting at [restAt] of the list.
 * A screen with a banner rests lower, so its first buttons show with the whole banner above them.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvFocusScroll(restAt: Float = 0.3f, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalBringIntoViewSpec provides remember(restAt) { PivotScrollSpec(restAt) },
        content = content
    )
}
