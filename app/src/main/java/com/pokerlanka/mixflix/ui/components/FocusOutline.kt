package com.pokerlanka.mixflix.ui.components

import androidx.compose.foundation.border
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Draws a white outline while the element has focus. Red buttons look the same focused or not,
 * so on a TV remote the viewer cannot see which one is selected without it.
 * Put it before the element's own focus handling, as the first modifier passed to a Button.
 */
fun Modifier.focusOutline(shape: Shape): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this
        .onFocusChanged { focused = it.hasFocus }
        .then(if (focused) Modifier.border(2.5.dp, Color.White, shape) else Modifier)
}
