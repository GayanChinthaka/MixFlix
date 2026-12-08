package com.pokerlanka.mixflix.ui.screens

import com.pokerlanka.mixflix.ui.components.focusOutline
import android.app.Activity
import android.content.Context
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pokerlanka.mixflix.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.pokerlanka.mixflix.core.account.MAX_NAME_LENGTH
import com.pokerlanka.mixflix.ui.components.NewPinDialog
import com.pokerlanka.mixflix.ui.components.accountFieldColors
import com.pokerlanka.mixflix.core.account.MAX_PROFILES
import com.pokerlanka.mixflix.core.database.ProfileEntity
import com.pokerlanka.mixflix.core.sync.SyncStatus
import com.pokerlanka.mixflix.ui.component.Material3SettingsGroup
import com.pokerlanka.mixflix.ui.component.Material3SettingsItem
import com.pokerlanka.mixflix.ui.components.ConfirmDialog
import com.pokerlanka.mixflix.ui.components.PinPadDialog
import com.pokerlanka.mixflix.ui.components.ProfileAvatar
import com.pokerlanka.mixflix.ui.components.ProfileAvatarColors
import com.pokerlanka.mixflix.ui.components.TextFieldDialog
import com.pokerlanka.mixflix.ui.components.accountErrorMessage
import com.pokerlanka.mixflix.ui.components.message
import com.pokerlanka.mixflix.ui.theme.AppBackground
import com.pokerlanka.mixflix.ui.theme.AppSurface
import com.pokerlanka.mixflix.ui.theme.MoviepireRed
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.ui.theme.TextSecondary
import com.pokerlanka.mixflix.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** The editor's target when a new profile is being added. */
private const val NEW_PROFILE = "new"

/** Runs an account action; returns a message to show when it failed, or null. */
private suspend fun attempt(context: Context, block: suspend () -> Unit): String? = try {
    block()
    null
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    e.accountErrorMessage(context)
}

private fun Context.toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
private fun Context.toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_LONG).show()

/**
 * "Who's watching?", over the app. Choosing Guest or a profile (after its PIN) closes it;
 * adding or changing profiles asks for the account PIN first, when there is one.
 */
@Composable
fun ProfilePickerHost(viewModel: MainViewModel, isTv: Boolean) {
    val context = LocalContext.current
    val profiles by viewModel.profiles.collectAsState()
    val account by viewModel.account.collectAsState()
    val activeProfile by viewModel.activeProfile.collectAsState()
    var pinFor by remember { mutableStateOf<ProfileEntity?>(null) }
    var forgotPinFor by remember { mutableStateOf<ProfileEntity?>(null) }
    var editor by rememberSaveable { mutableStateOf<String?>(null) }
    var unlockThen by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun requireUnlock(action: () -> Unit) {
        if (viewModel.isAccountUnlocked()) action() else unlockThen = action
    }

    val editing = editor
    if (editing != null) {
        ProfileEditorHost(viewModel, profileId = editing.takeIf { it != NEW_PROFILE }, isTv = isTv, onDone = { editor = null })
        return
    }

    BackHandler { viewModel.closeProfilePicker() }
    WhoIsWatchingScreen(
        profiles = profiles,
        currentProfileId = activeProfile?.id,
        isTv = isTv,
        onOpen = { profile ->
            if (profile.pinHash == null || profile.id == activeProfile?.id) viewModel.selectProfile(profile.id)
            else pinFor = profile
        },
        onGuest = { viewModel.selectGuest() },
        onAdd = { requireUnlock { editor = NEW_PROFILE } },
        onEdit = { profile -> requireUnlock { editor = profile.id } },
        onClose = { viewModel.closeProfilePicker() }
    )

    pinFor?.let { profile ->
        PinPadDialog(
            title = stringResource(R.string.pin_enter_title, profile.name),
            isTv = isTv,
            header = { ProfileAvatar(profile.name, profile.avatar, 56.dp) },
            onDismiss = { pinFor = null },
            onForgot = {
                pinFor = null
                if (account?.pinHash != null) forgotPinFor = profile
                else context.toast(R.string.pin_forgot_no_account_pin)
            },
            onComplete = { pin ->
                viewModel.checkPin(profile.id, pin).message(context, R.string.pin_wrong) ?: run {
                    pinFor = null
                    viewModel.selectProfile(profile.id)
                    null
                }
            }
        )
    }
    forgotPinFor?.let { profile ->
        PinPadDialog(
            title = stringResource(R.string.account_pin_enter_title),
            subtitle = stringResource(R.string.pin_forgot_message, profile.name),
            isTv = isTv,
            onDismiss = { forgotPinFor = null },
            onComplete = { pin ->
                viewModel.unlockAccount(pin).message(context, R.string.account_pin_wrong) ?: run {
                    forgotPinFor = null
                    viewModel.selectProfile(profile.id)
                    context.toast(R.string.pin_forgot_opened)
                    null
                }
            }
        )
    }
    unlockThen?.let { action ->
        PinPadDialog(
            title = stringResource(R.string.account_pin_enter_title),
            subtitle = stringResource(R.string.account_pin_required_message),
            isTv = isTv,
            onDismiss = { unlockThen = null },
            onComplete = { pin ->
                viewModel.unlockAccount(pin).message(context, R.string.account_pin_wrong) ?: run {
                    unlockThen = null
                    action()
                    null
                }
            }
        )
    }
}

/** Adds a profile ([profileId] null) or changes one, then calls [onDone]. */
@Composable
fun ProfileEditorHost(viewModel: MainViewModel, profileId: String?, isTv: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val profiles by viewModel.profiles.collectAsState()
    val account by viewModel.account.collectAsState()
    val profile = profileId?.let { id -> profiles.firstOrNull { it.id == id } }
    if (profileId != null && profile == null) {
        // Deleted, here or on another device.
        LaunchedEffect(Unit) { onDone() }
        return
    }
    val suggestedAvatar = remember {
        ProfileAvatarColors.indices.firstOrNull { i -> profiles.none { it.avatar == i } } ?: 0
    }
    ProfileEditorScreen(
        profile = profile,
        suggestedAvatar = suggestedAvatar,
        isTv = isTv,
        accountHasPin = account?.pinHash != null,
        canDelete = true,
        onBack = onDone,
        onSave = { name, avatar, pin ->
            attempt(context) {
                if (profile == null) {
                    viewModel.createProfile(name, avatar, (pin as? PinChange.Set)?.pin)
                } else {
                    viewModel.updateProfile(profile.id, name, avatar)
                    when (pin) {
                        is PinChange.Set -> viewModel.setProfilePin(profile.id, pin.pin)
                        PinChange.Remove -> viewModel.setProfilePin(profile.id, null)
                        PinChange.Keep -> Unit
                    }
                }
            }.also { if (it == null) onDone() }
        },
        onDelete = {
            attempt(context) {
                if (profile != null) viewModel.deleteProfile(profile.id)
            }.also { if (it == null) onDone() }
        }
    )
}

private enum class AccountDialog {
    UNLOCK, RENAME, NEW_ACCOUNT_PIN, REMOVE_ACCOUNT_PIN, CREATE_PIN, DISCONNECT, FORGOT_NO_GOOGLE, TV_SIGN_IN_HELP
}

/**
 * Settings › Account & sync: creating the account, its name and account PIN, the profiles,
 * and the Google account that syncs this device. With an account PIN, all of it waits for it.
 */
@Composable
fun AccountSettingsHost(viewModel: MainViewModel, isTv: Boolean, pairedTvName: String?, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account by viewModel.account.collectAsState()
    val profiles by viewModel.profiles.collectAsState()
    val activeProfile by viewModel.activeProfile.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    var unlocked by remember { mutableStateOf(viewModel.isAccountUnlocked()) }
    var editor by rememberSaveable { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<AccountDialog?>(null) }
    var working by remember { mutableStateOf(false) }
    // The new account's details, until it is created.
    var newName by rememberSaveable { mutableStateOf("") }
    var newPin by remember { mutableStateOf<String?>(null) }

    /** Google and sync actions: one at a time, with any failure in a toast. */
    fun runGoogle(block: suspend (Activity) -> Unit) {
        val activity = context as? Activity ?: return
        if (working) return
        working = true
        scope.launch {
            attempt(context) { block(activity) }?.let { context.toast(it) }
            working = false
        }
    }

    val connect = {
        runGoogle { activity ->
            val outcome = viewModel.connectGoogle(activity)
            context.toast(if (outcome.accountExisted) R.string.sync_connected_existing else R.string.sync_connected_new)
        }
    }

    val editing = editor
    if (editing != null) {
        ProfileEditorHost(viewModel, profileId = editing.takeIf { it != NEW_PROFILE }, isTv = isTv, onDone = { editor = null })
        return
    }

    SubScreenScaffold(title = stringResource(R.string.account_title), onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val current = account
            if (current != null && !unlocked) {
                item {
                    LockedAccountCard(
                        onUnlock = { dialog = AccountDialog.UNLOCK },
                        onForgot = {
                            if (current.googleUid != null) {
                                runGoogle { activity ->
                                    if (viewModel.verifyAccountOwner(activity)) {
                                        unlocked = true
                                        dialog = AccountDialog.NEW_ACCOUNT_PIN
                                    } else {
                                        context.toast(context.getString(R.string.account_pin_forgot_wrong_account, current.googleEmail.orEmpty()))
                                    }
                                }
                            } else {
                                dialog = AccountDialog.FORGOT_NO_GOOGLE
                            }
                        }
                    )
                }
                return@LazyColumn
            }
            if (current == null) {
                item {
                    CreateAccountCard(
                        name = newName,
                        onNameChange = { newName = it },
                        hasPin = newPin != null,
                        onSetPin = { dialog = AccountDialog.CREATE_PIN },
                        onClearPin = { newPin = null },
                        googleAvailable = viewModel.isGoogleSignInAvailable,
                        working = working,
                        onCreate = {
                            scope.launch {
                                attempt(context) { viewModel.createAccount(newName, newPin) }
                                    ?.let { context.toast(it) }
                                    ?: run {
                                        unlocked = true
                                        context.toast(R.string.account_created)
                                    }
                            }
                        },
                        onGoogle = connect
                    )
                }
            } else {
                item {
                    Material3SettingsGroup(
                        title = stringResource(R.string.account_group_account),
                        items = listOfNotNull(
                            Material3SettingsItem(
                                icon = Icons.Default.Badge,
                                title = stringResource(R.string.account_name),
                                description = current.name,
                                onClick = { dialog = AccountDialog.RENAME }
                            ),
                            Material3SettingsItem(
                                icon = Icons.Default.Lock,
                                title = stringResource(
                                    if (current.pinHash == null) R.string.account_pin_set else R.string.account_pin_change
                                ),
                                description = stringResource(
                                    if (current.pinHash == null) R.string.account_pin_set_desc else R.string.account_pin_change_desc
                                ),
                                onClick = { dialog = AccountDialog.NEW_ACCOUNT_PIN }
                            ),
                            if (current.pinHash != null) {
                                Material3SettingsItem(
                                    icon = Icons.Default.LockOpen,
                                    title = stringResource(R.string.account_pin_remove),
                                    description = stringResource(R.string.account_pin_remove_desc),
                                    onClick = { dialog = AccountDialog.REMOVE_ACCOUNT_PIN }
                                )
                            } else null
                        )
                    )
                }
            }
            item {
                Material3SettingsGroup(
                    title = stringResource(R.string.account_group_profiles, profiles.size, MAX_PROFILES),
                    items = profiles.map { profile ->
                        val notes = listOfNotNull(
                            stringResource(if (profile.pinHash != null) R.string.account_profile_pin_on else R.string.account_profile_pin_off),
                            if (profile.id == activeProfile?.id) stringResource(R.string.account_profile_in_use) else null
                        )
                        Material3SettingsItem(
                            icon = Icons.Default.Person,
                            title = profile.name,
                            description = notes.joinToString(" • "),
                            trailingContent = { ProfileAvatar(profile.name, profile.avatar, 32.dp) },
                            onClick = { editor = profile.id }
                        )
                    } + listOfNotNull(
                        if (profiles.size < MAX_PROFILES) Material3SettingsItem(
                            icon = Icons.Default.PersonAdd,
                            title = stringResource(R.string.profiles_add),
                            description = if (profiles.isEmpty()) stringResource(R.string.profiles_none_yet) else null,
                            onClick = { editor = NEW_PROFILE }
                        ) else null
                    )
                )
            }
            item {
                SyncGroup(
                    // Firebase can be set up without Google sign-in (no web client id yet).
                    status = if (!viewModel.isGoogleSignInAvailable &&
                        (syncStatus == SyncStatus.Off || syncStatus is SyncStatus.SignInAgain)
                    ) SyncStatus.NotConfigured else syncStatus,
                    lastSyncedAt = current?.lastSyncedAt ?: 0L,
                    isTv = isTv,
                    pairedTvName = pairedTvName,
                    working = working,
                    onConnect = connect,
                    onSyncNow = {
                        runGoogle {
                            context.toast(if (viewModel.syncNow()) R.string.sync_now_done else R.string.sync_now_offline)
                        }
                    },
                    onSignInTv = {
                        runGoogle { activity ->
                            if (viewModel.signInPairedTv(activity)) context.toast(R.string.sync_tv_sign_in_sent)
                            else context.toast(R.string.cast_not_connected)
                        }
                    },
                    onTvHelp = { dialog = AccountDialog.TV_SIGN_IN_HELP },
                    onDisconnect = { dialog = AccountDialog.DISCONNECT }
                )
            }
        }
    }

    when (dialog) {
        AccountDialog.UNLOCK -> PinPadDialog(
            title = stringResource(R.string.account_pin_enter_title),
            subtitle = stringResource(R.string.account_locked_message),
            isTv = isTv,
            onDismiss = { dialog = null },
            onComplete = { pin ->
                viewModel.unlockAccount(pin).message(context, R.string.account_pin_wrong) ?: run {
                    unlocked = true
                    dialog = null
                    null
                }
            }
        )
        AccountDialog.RENAME -> TextFieldDialog(
            title = stringResource(R.string.account_rename_title),
            label = stringResource(R.string.account_name),
            initial = account?.name.orEmpty(),
            onDismiss = { dialog = null },
            onSave = { name -> attempt(context) { viewModel.renameAccount(name) }.also { if (it == null) dialog = null } }
        )
        AccountDialog.CREATE_PIN -> NewPinDialog(
            title = stringResource(R.string.account_pin_new_title),
            subtitle = stringResource(R.string.account_pin_new_subtitle),
            isTv = isTv,
            onDismiss = { dialog = null },
            onDone = { pin ->
                newPin = pin
                dialog = null
            }
        )
        AccountDialog.NEW_ACCOUNT_PIN -> NewPinDialog(
            title = stringResource(R.string.account_pin_new_title),
            subtitle = stringResource(R.string.account_pin_new_subtitle),
            isTv = isTv,
            onDismiss = { dialog = null },
            onDone = { pin ->
                dialog = null
                scope.launch {
                    attempt(context) { viewModel.setAccountPin(pin) }
                        ?.let { context.toast(it) }
                        ?: run {
                            unlocked = true
                            context.toast(R.string.account_pin_saved)
                        }
                }
            }
        )
        AccountDialog.REMOVE_ACCOUNT_PIN -> ConfirmDialog(
            title = stringResource(R.string.account_pin_remove_title),
            message = stringResource(R.string.account_pin_remove_message),
            confirmLabel = stringResource(R.string.account_pin_remove),
            onDismiss = { dialog = null },
            onConfirm = {
                dialog = null
                scope.launch { attempt(context) { viewModel.setAccountPin(null) }?.let { context.toast(it) } }
            }
        )
        AccountDialog.DISCONNECT -> ConfirmDialog(
            title = stringResource(R.string.sync_disconnect_title),
            message = stringResource(R.string.sync_disconnect_message),
            confirmLabel = stringResource(R.string.sync_disconnect),
            onDismiss = { dialog = null },
            onConfirm = {
                dialog = null
                runGoogle { viewModel.disconnectGoogle() }
            }
        )
        AccountDialog.FORGOT_NO_GOOGLE -> ConfirmDialog(
            title = stringResource(R.string.account_pin_forgot),
            message = stringResource(R.string.account_pin_forgot_no_google),
            confirmLabel = stringResource(R.string.account_ok),
            onDismiss = { dialog = null },
            onConfirm = { dialog = null }
        )
        AccountDialog.TV_SIGN_IN_HELP -> ConfirmDialog(
            title = stringResource(R.string.sync_tv_phone_title),
            message = stringResource(R.string.sync_tv_phone_help),
            confirmLabel = stringResource(R.string.account_ok),
            onDismiss = { dialog = null },
            onConfirm = { dialog = null }
        )
        null -> Unit
    }
}

@Composable
private fun CreateAccountCard(
    name: String,
    onNameChange: (String) -> Unit,
    hasPin: Boolean,
    onSetPin: () -> Unit,
    onClearPin: () -> Unit,
    googleAvailable: Boolean,
    working: Boolean,
    onCreate: () -> Unit,
    onGoogle: () -> Unit
) {
    Surface(color = AppSurface, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Text(stringResource(R.string.account_create_title), color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.account_create_message), color = TextSecondary, fontSize = 14.sp)
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { onNameChange(it.take(MAX_NAME_LENGTH)) },
                label = { Text(stringResource(R.string.account_name)) },
                placeholder = { Text(stringResource(R.string.account_name_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                colors = accountFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = MoviepireRed, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(if (hasPin) R.string.account_create_pin_on else R.string.account_create_pin_off),
                    color = TextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = if (hasPin) onClearPin else onSetPin) {
                    Text(
                        stringResource(if (hasPin) R.string.account_pin_remove_short else R.string.account_pin_set_short),
                        color = MoviepireRed
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onCreate,
                enabled = name.isNotBlank() && !working,
                colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.focusOutline(RoundedCornerShape(10.dp)).fillMaxWidth()
            ) {
                Text(stringResource(R.string.account_create), fontWeight = FontWeight.Bold)
            }
            if (googleAvailable) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onGoogle,
                    enabled = !working,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (working) {
                        CircularProgressIndicator(color = MoviepireRed, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Text(stringResource(R.string.account_create_google), color = TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun LockedAccountCard(onUnlock: () -> Unit, onForgot: () -> Unit) {
    Surface(color = AppSurface, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = MoviepireRed, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.account_locked_title), color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.account_locked_message), color = TextSecondary, fontSize = 14.sp)
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onUnlock,
                    colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed),
                    modifier = Modifier.focusOutline(RoundedCornerShape(10.dp)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(stringResource(R.string.account_pin_enter), fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = onForgot) { Text(stringResource(R.string.account_pin_forgot), color = TextSecondary) }
            }
        }
    }
}

@Composable
private fun SyncGroup(
    status: SyncStatus,
    lastSyncedAt: Long,
    isTv: Boolean,
    pairedTvName: String?,
    working: Boolean,
    onConnect: () -> Unit,
    onSyncNow: () -> Unit,
    onSignInTv: () -> Unit,
    onTvHelp: () -> Unit,
    onDisconnect: () -> Unit
) {
    val progress: @Composable () -> Unit = {
        CircularProgressIndicator(color = MoviepireRed, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
    }
    val busyTrailing = if (working) progress else null
    val items = when (status) {
        SyncStatus.NotConfigured -> listOf(
            Material3SettingsItem(
                icon = Icons.Default.CloudOff,
                title = stringResource(R.string.sync_not_available),
                description = stringResource(R.string.sync_not_available_desc)
            )
        )
        SyncStatus.Off -> listOfNotNull(
            Material3SettingsItem(
                icon = Icons.Default.Cloud,
                title = stringResource(R.string.sync_connect),
                description = stringResource(R.string.sync_connect_desc),
                trailingContent = busyTrailing,
                onClick = onConnect
            ),
            if (isTv) Material3SettingsItem(
                icon = Icons.Default.PhoneAndroid,
                title = stringResource(R.string.sync_tv_phone_title),
                description = stringResource(R.string.sync_tv_phone_desc),
                onClick = onTvHelp
            ) else null
        )
        SyncStatus.Connecting -> listOf(
            Material3SettingsItem(
                icon = Icons.Default.Sync,
                title = stringResource(R.string.sync_connecting),
                description = stringResource(R.string.sync_connecting_desc),
                trailingContent = progress
            )
        )
        is SyncStatus.On -> listOfNotNull(
            Material3SettingsItem(
                icon = Icons.Default.CloudDone,
                title = stringResource(R.string.sync_on, status.email),
                description = if (lastSyncedAt > 0L) {
                    stringResource(
                        R.string.sync_last_synced,
                        DateUtils.getRelativeTimeSpanString(lastSyncedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
                    )
                } else stringResource(R.string.sync_waiting)
            ),
            Material3SettingsItem(
                icon = Icons.Default.Sync,
                title = stringResource(R.string.sync_now),
                description = stringResource(R.string.sync_now_desc),
                trailingContent = busyTrailing,
                onClick = onSyncNow
            ),
            if (!isTv && !pairedTvName.isNullOrBlank()) Material3SettingsItem(
                icon = Icons.Default.Tv,
                title = stringResource(R.string.sync_sign_in_tv, pairedTvName),
                description = stringResource(R.string.sync_sign_in_tv_desc),
                onClick = onSignInTv
            ) else null,
            Material3SettingsItem(
                icon = Icons.AutoMirrored.Filled.Logout,
                title = stringResource(R.string.sync_disconnect),
                description = stringResource(R.string.sync_disconnect_desc),
                onClick = onDisconnect
            )
        )
        is SyncStatus.SignInAgain -> listOf(
            Material3SettingsItem(
                icon = Icons.Default.ErrorOutline,
                title = stringResource(R.string.sync_sign_in_again),
                description = stringResource(R.string.sync_sign_in_again_desc, status.email),
                trailingContent = busyTrailing,
                onClick = onConnect
            ),
            Material3SettingsItem(
                icon = Icons.AutoMirrored.Filled.Logout,
                title = stringResource(R.string.sync_disconnect),
                description = stringResource(R.string.sync_disconnect_desc),
                onClick = onDisconnect
            )
        )
    }
    Column {
        Material3SettingsGroup(title = stringResource(R.string.account_group_sync), items = items)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.sync_what_is_synced),
            color = TextMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}
