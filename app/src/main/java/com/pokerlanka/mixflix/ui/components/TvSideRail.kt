package com.pokerlanka.mixflix.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.ui.theme.AppBackground
import com.pokerlanka.mixflix.ui.theme.MoviepireRed
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.ui.theme.TvLayout

data class TvRailItem(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit
)

private val ItemSize = 48.dp

/** The tabs at the left of the TV screens, as icons. Focus always enters on the current tab. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TvSideRail(
    items: List<TvRailItem>,
    /** Who is watching; null for Guest. */
    profileName: String?,
    profileAvatar: Int,
    onProfileClick: () -> Unit
) {
    val currentTab = remember { FocusRequester() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxHeight()
            .width(TvLayout.RailWidth)
            .background(AppBackground)
            .focusProperties { enter = { currentTab } }
            .focusGroup()
            .padding(vertical = 20.dp)
    ) {
        Image(
            painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            // The drawing fills only the middle half of the launcher icon.
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(ItemSize)
                .graphicsLayer { scaleX = 1.6f; scaleY = 1.6f }
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.forEach { item ->
                RailEntry(
                    label = item.label,
                    selected = item.selected,
                    onClick = item.onClick,
                    modifier = if (item.selected) Modifier.focusRequester(currentTab) else Modifier
                ) { tint -> Icon(item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp)) }
            }
        }
        RailEntry(
            label = profileName ?: stringResource(R.string.profiles_guest),
            selected = false,
            onClick = onProfileClick,
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            if (profileName == null) GuestAvatar(36.dp) else ProfileAvatar(profileName, profileAvatar, 36.dp)
        }
    }
}

@Composable
private fun RailEntry(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable (tint: Color) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(ItemSize)
            .clip(RoundedCornerShape(14.dp))
            .background(
                when {
                    focused -> TextPrimary
                    selected -> MoviepireRed
                    else -> Color.Transparent
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .semantics {
                contentDescription = label
                this.selected = selected
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        icon(
            when {
                focused -> if (selected) MoviepireRed else AppBackground
                selected -> Color.White
                else -> TextMuted
            }
        )
    }
}
