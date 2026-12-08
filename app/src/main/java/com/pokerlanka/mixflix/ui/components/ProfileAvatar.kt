package com.pokerlanka.mixflix.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pokerlanka.mixflix.ui.theme.AppBorder
import com.pokerlanka.mixflix.ui.theme.AppSurfaceVariant
import com.pokerlanka.mixflix.ui.theme.TextMuted

/** The colours a profile can pick. A profile stores the index, so the order must not change. */
val ProfileAvatarColors = listOf(
    Color(0xFFE50914),
    Color(0xFF1F6FEB),
    Color(0xFF2E9D4F),
    Color(0xFFE0A100),
    Color(0xFF8E44AD),
    Color(0xFF00897B),
    Color(0xFFEF6C00),
    Color(0xFFD81B60)
)

fun profileColor(avatar: Int): Color = ProfileAvatarColors[avatar.mod(ProfileAvatarColors.size)]

private fun avatarShape(size: Dp) = RoundedCornerShape(size * 0.22f)

/** A profile's picture: its first letter on its colour. */
@Composable
fun ProfileAvatar(name: String, avatar: Int, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(avatarShape(size))
            .background(profileColor(avatar)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = name.trim().firstOrNull()?.uppercaseChar()?.toString().orEmpty(),
            color = Color.White,
            fontSize = (size.value * 0.46f).sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/** Guest: anyone, without a profile. */
@Composable
fun GuestAvatar(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(avatarShape(size))
            .background(Color(0xFF5A5A68)),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Default.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.6f))
    }
}

@Composable
fun AddProfileAvatar(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(avatarShape(size))
            .background(AppSurfaceVariant)
            .border(BorderStroke(1.dp, AppBorder), avatarShape(size)),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Default.Add, contentDescription = null, tint = TextMuted, modifier = Modifier.size(size * 0.5f))
    }
}
