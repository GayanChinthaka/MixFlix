package com.pokerlanka.mixflix.ui.screens

import com.pokerlanka.mixflix.ui.components.focusOutline
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.account.MAX_NAME_LENGTH
import com.pokerlanka.mixflix.core.account.MAX_PROFILES
import com.pokerlanka.mixflix.core.database.ProfileEntity
import com.pokerlanka.mixflix.ui.components.AddProfileAvatar
import com.pokerlanka.mixflix.ui.components.ConfirmDialog
import com.pokerlanka.mixflix.ui.components.GuestAvatar
import com.pokerlanka.mixflix.ui.components.NewPinDialog
import com.pokerlanka.mixflix.ui.components.ProfileAvatar
import com.pokerlanka.mixflix.ui.components.ProfileAvatarColors
import com.pokerlanka.mixflix.ui.components.accountFieldColors
import com.pokerlanka.mixflix.ui.theme.AppBackground
import com.pokerlanka.mixflix.ui.theme.AppBorder
import com.pokerlanka.mixflix.ui.theme.AppSurface
import com.pokerlanka.mixflix.ui.theme.MoviepireRed
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/**
 * "Who's watching?": Guest, the profiles, and adding a profile. Opened from the app; Back
 * returns to it. In manage mode a profile opens its editor instead.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhoIsWatchingScreen(
    profiles: List<ProfileEntity>,
    currentProfileId: String?,
    isTv: Boolean,
    onOpen: (ProfileEntity) -> Unit,
    onGuest: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (ProfileEntity) -> Unit,
    onClose: () -> Unit
) {
    var managing by rememberSaveable { mutableStateOf(false) }
    val firstTile = remember { FocusRequester() }
    val tileSize = if (isTv) 104.dp else 92.dp
    if (managing) BackHandler { managing = false }
    if (isTv) {
        LaunchedEffect(managing) { runCatching { firstTile.requestFocus() } }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground),
        contentAlignment = Alignment.Center
    ) {
        // The TV remote has its own Back button; a phone gets one on screen.
        if (!isTv) {
            IconButton(
                onClick = { if (managing) managing = false else onClose() },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_back), tint = TextPrimary)
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            Text(
                text = stringResource(if (managing) R.string.profiles_manage_title else R.string.profiles_who_is_watching),
                color = TextPrimary,
                fontSize = if (isTv) 32.sp else 26.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            if (managing) {
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.profiles_manage_hint), color = TextMuted, fontSize = 14.sp)
            }
            Spacer(Modifier.height(28.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(if (isTv) 28.dp else 20.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.widthIn(max = if (isTv) 760.dp else 420.dp)
            ) {
                if (!managing) {
                    ProfileTile(
                        label = stringResource(R.string.profiles_guest),
                        size = tileSize,
                        locked = false,
                        editing = false,
                        current = currentProfileId == null,
                        onClick = onGuest,
                        modifier = Modifier.focusRequester(firstTile)
                    ) { mod -> GuestAvatar(tileSize, mod) }
                }
                profiles.forEachIndexed { index, profile ->
                    ProfileTile(
                        label = profile.name,
                        size = tileSize,
                        locked = profile.pinHash != null,
                        editing = managing,
                        current = !managing && profile.id == currentProfileId,
                        onClick = { if (managing) onEdit(profile) else onOpen(profile) },
                        modifier = if (managing && index == 0) Modifier.focusRequester(firstTile) else Modifier
                    ) { mod -> ProfileAvatar(profile.name, profile.avatar, tileSize, mod) }
                }
                if (profiles.size < MAX_PROFILES) {
                    ProfileTile(
                        label = stringResource(R.string.profiles_add),
                        size = tileSize,
                        locked = false,
                        editing = false,
                        current = false,
                        onClick = onAdd,
                        modifier = if (managing && profiles.isEmpty()) Modifier.focusRequester(firstTile) else Modifier
                    ) { mod -> AddProfileAvatar(tileSize, mod) }
                }
            }
            Spacer(Modifier.height(32.dp))
            if (managing || profiles.isEmpty()) {
                if (managing) Button(
                    onClick = { managing = false },
                    colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed),
                    modifier = Modifier.focusOutline(RoundedCornerShape(10.dp)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(stringResource(R.string.profiles_done), fontWeight = FontWeight.Bold)
                }
                if (!managing) {
                    // No profiles yet: say what they are for, instead of offering to manage none.
                    Text(
                        stringResource(R.string.profiles_none_yet),
                        color = TextMuted,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 420.dp)
                    )
                }
            } else {
                OutlinedButton(onClick = { managing = true }, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.profiles_manage), color = TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun ProfileTile(
    label: String,
    size: Dp,
    locked: Boolean,
    editing: Boolean,
    current: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    avatar: @Composable (Modifier) -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(size + 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            avatar(
                Modifier
                    .scale(if (focused) 1.08f else 1f)
                    .border(
                        when {
                            focused -> BorderStroke(3.dp, TextPrimary)
                            current -> BorderStroke(3.dp, MoviepireRed)
                            else -> BorderStroke(0.dp, Color.Transparent)
                        },
                        RoundedCornerShape(size * 0.22f)
                    )
            )
            if (editing) {
                Box(
                    modifier = Modifier
                        .size(size)
                        .clip(RoundedCornerShape(size * 0.22f))
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.36f))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                color = if (focused || current) TextPrimary else TextSecondary,
                fontSize = 14.sp,
                fontWeight = if (focused || current) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (locked) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.Default.Lock,
                    contentDescription = stringResource(R.string.profiles_locked),
                    tint = TextMuted,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

/** What happens to a profile's PIN when its editor is saved. */
sealed interface PinChange {
    data object Keep : PinChange
    data class Set(val pin: String) : PinChange
    data object Remove : PinChange
}

/**
 * Adds a profile ([profile] null) or changes one: name, colour and PIN. [onSave] and
 * [onDelete] return an error to show, or null when done.
 */
@Composable
fun ProfileEditorScreen(
    profile: ProfileEntity?,
    suggestedAvatar: Int,
    isTv: Boolean,
    accountHasPin: Boolean,
    canDelete: Boolean,
    onBack: () -> Unit,
    onSave: suspend (name: String, avatar: Int, pin: PinChange) -> String?,
    onDelete: suspend () -> String?
) {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(profile?.name.orEmpty()) }
    var avatar by rememberSaveable { mutableStateOf(profile?.avatar ?: suggestedAvatar) }
    var pinChange by remember { mutableStateOf<PinChange>(PinChange.Keep) }
    var settingPin by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val hasPin = when (val change = pinChange) {
        is PinChange.Set -> change.pin.isNotEmpty()
        PinChange.Remove -> false
        PinChange.Keep -> profile?.pinHash != null
    }
    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_back), tint = TextPrimary)
            }
            Spacer(Modifier.width(4.dp))
            Text(
                stringResource(if (profile == null) R.string.profile_editor_add_title else R.string.profile_editor_edit_title),
                color = TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                ProfileAvatar(name.ifBlank { "?" }, avatar, 96.dp)
                Spacer(Modifier.height(20.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(MAX_NAME_LENGTH); error = null },
                    label = { Text(stringResource(R.string.profile_editor_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    colors = accountFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    stringResource(R.string.profile_editor_colour),
                    color = TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ProfileAvatarColors.forEachIndexed { index, colour ->
                        ColourDot(colour = colour, selected = index == avatar, onClick = { avatar = index })
                    }
                }
                Spacer(Modifier.height(20.dp))
                Surface(color = AppSurface, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = MoviepireRed, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.profile_editor_lock), color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(if (hasPin) R.string.profile_editor_lock_on else R.string.profile_editor_lock_off),
                            color = TextSecondary,
                            fontSize = 13.sp
                        )
                        if (hasPin && !accountHasPin) {
                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(R.string.profile_editor_lock_needs_account_pin), color = TextMuted, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = { settingPin = true }, shape = RoundedCornerShape(10.dp)) {
                                Text(
                                    stringResource(if (hasPin) R.string.profile_editor_change_pin else R.string.profile_editor_set_pin),
                                    color = TextPrimary
                                )
                            }
                            if (hasPin) {
                                OutlinedButton(
                                    onClick = { pinChange = if (profile?.pinHash != null) PinChange.Remove else PinChange.Keep },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(stringResource(R.string.profile_editor_remove_pin), color = TextPrimary)
                                }
                            }
                        }
                    }
                }
                if (error != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(error.orEmpty(), color = MoviepireRed, fontSize = 13.sp)
                }
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = {
                        if (!busy && name.isNotBlank()) {
                            busy = true
                            scope.launch {
                                error = onSave(name, avatar, pinChange)
                                busy = false
                            }
                        }
                    },
                    enabled = name.isNotBlank() && !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.focusOutline(RoundedCornerShape(10.dp))
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    if (busy) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else {
                        Text(stringResource(R.string.account_save), fontWeight = FontWeight.Bold)
                    }
                }
                if (profile != null && canDelete) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        enabled = !busy,
                        border = BorderStroke(1.dp, MoviepireRed),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.profile_editor_delete), color = MoviepireRed)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (settingPin) {
        NewPinDialog(
            title = stringResource(R.string.pin_new_title),
            subtitle = stringResource(R.string.pin_new_subtitle),
            isTv = isTv,
            onDismiss = { settingPin = false },
            onDone = { pin ->
                pinChange = PinChange.Set(pin)
                settingPin = false
            }
        )
    }
    if (confirmDelete && profile != null) {
        ConfirmDialog(
            title = stringResource(R.string.profile_delete_title, profile.name),
            message = stringResource(R.string.profile_delete_message),
            confirmLabel = stringResource(R.string.profile_delete_confirm),
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                busy = true
                scope.launch {
                    error = onDelete()
                    busy = false
                }
            }
        )
    }
}

@Composable
private fun ColourDot(colour: Color, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(colour)
            .border(BorderStroke(if (focused) 3.dp else 0.dp, if (focused) TextPrimary else Color.Transparent), CircleShape)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}
