package com.pokerlanka.mixflix.ui.screens

import android.content.Intent
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Sd
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Dns
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.SwitchAccount
import com.pokerlanka.mixflix.ui.components.GuestAvatar
import com.pokerlanka.mixflix.ui.components.ProfileAvatar
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.pokerlanka.mixflix.core.settings.ThemeMode
import com.pokerlanka.mixflix.ui.theme.IsAppThemeDark
import android.graphics.Bitmap
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.pokerlanka.mixflix.BuildConfig
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.SourceProvider
import com.pokerlanka.mixflix.core.player.EmbedUrlBuilder
import com.pokerlanka.mixflix.core.player.TimeoutAction
import com.pokerlanka.mixflix.core.remote.DiscoveredTv
import com.pokerlanka.mixflix.core.remote.TvRemoteServer
import com.pokerlanka.mixflix.core.settings.UserSettings
import com.pokerlanka.mixflix.core.updater.MixFlixUpdater
import com.pokerlanka.mixflix.core.updater.UpdateCheckState
import com.pokerlanka.mixflix.ui.component.Material3SettingsGroup
import com.pokerlanka.mixflix.ui.component.Material3SettingsItem
import com.pokerlanka.mixflix.ui.theme.AppBackground
import com.pokerlanka.mixflix.ui.theme.AppBorder
import com.pokerlanka.mixflix.ui.theme.AppGold
import com.pokerlanka.mixflix.ui.theme.AppInfo
import com.pokerlanka.mixflix.ui.theme.AppSuccess
import com.pokerlanka.mixflix.ui.theme.AppSurface
import com.pokerlanka.mixflix.ui.theme.AppSurfaceVariant
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.ui.theme.TextSecondary
import com.pokerlanka.mixflix.ui.theme.MoviepireRed

/** The person using the app, shown at the top of Settings. */
data class AccountHeader(
    /** Null for Guest. */
    val profileName: String?,
    val avatar: Int,
    val syncSummary: String
)

private enum class SettingsSection {
    MAIN,
    ACCOUNT,
    STREAM_SOURCE,
    PLAYER,
    CONNECT_DEVICE,
    STORAGE,
    THEME,
    UPDATER,
    ABOUT
}

@Composable
fun SettingsScreen(
    settings: UserSettings,
    isTv: Boolean,
    accountHeader: AccountHeader,
    onSwitchProfile: () -> Unit,
    accountScreen: @Composable (onBack: () -> Unit) -> Unit,
    tvPairingPin: String?,
    tvName: String?,
    tvIpAddress: String?,
    tvConnectedClients: Int,
    discoveredTvs: List<DiscoveredTv>,
    pairedTvName: String?,
    pairingError: String?,
    cacheSizeBytes: Long,
    updateState: UpdateCheckState,
    onSelectSource: (SourceProvider) -> Unit,
    onSetDefaultQuality: (Int) -> Unit,
    onSetDefaultSubtitleLang: (String) -> Unit,
    onSetPipEnabled: (Boolean) -> Unit,
    onSetStreamTimeoutSeconds: (Int) -> Unit,
    onSetTimeoutAction: (TimeoutAction) -> Unit,
    onSetPreferredServer: (SourceProvider, String?) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    onRefreshTvs: () -> Unit,
    onStopTvDiscovery: () -> Unit = {},
    onPairTv: (host: String, port: Int, pin: String) -> Unit,
    onDisconnectTv: () -> Unit,
    onDisconnectAllPhones: () -> Unit = {},
    onRefreshCacheSize: () -> Unit = {},
    hiddenTvRows: Int = 0,
    onShowTvRows: () -> Unit = {},
    onClearCache: () -> Unit,
    onClearHistory: () -> Unit,
    onCheckUpdates: () -> Unit
) {
    var activeSection by remember { mutableStateOf(SettingsSection.MAIN) }

    // Measured in the background each time Settings opens, not on every redraw.
    LaunchedEffect(Unit) { onRefreshCacheSize() }

    if (activeSection != SettingsSection.MAIN) {
        BackHandler { activeSection = SettingsSection.MAIN }
    }

    when (activeSection) {
        SettingsSection.MAIN -> SettingsMainMenu(
            settings = settings,
            isTv = isTv,
            accountHeader = accountHeader,
            onSwitchProfile = onSwitchProfile,
            pairedTvName = pairedTvName,
            tvConnectedClients = tvConnectedClients,
            cacheSizeBytes = cacheSizeBytes,
            updateState = updateState,
            hiddenTvRows = hiddenTvRows,
            onShowTvRows = onShowTvRows,
            onNavigate = { activeSection = it }
        )
        SettingsSection.ACCOUNT -> accountScreen { activeSection = SettingsSection.MAIN }
        SettingsSection.STREAM_SOURCE -> StreamSourceSettingsSubScreen(
            settings = settings,
            onBack = { activeSection = SettingsSection.MAIN },
            onSelectSource = onSelectSource,
            onSetPreferredServer = onSetPreferredServer
        )
        SettingsSection.PLAYER -> PlayerSettingsSubScreen(
            settings = settings,
            isTv = isTv,
            onBack = { activeSection = SettingsSection.MAIN },
            onSetDefaultQuality = onSetDefaultQuality,
            onSetDefaultSubtitleLang = onSetDefaultSubtitleLang,
            onSetPipEnabled = onSetPipEnabled,
            onSetStreamTimeoutSeconds = onSetStreamTimeoutSeconds,
            onSetTimeoutAction = onSetTimeoutAction
        )
        SettingsSection.CONNECT_DEVICE -> ConnectDeviceSubScreen(
            isTv = isTv,
            tvPairingPin = tvPairingPin,
            tvName = tvName,
            tvIpAddress = tvIpAddress,
            tvConnectedClients = tvConnectedClients,
            discoveredTvs = discoveredTvs,
            pairedTvName = pairedTvName,
            pairingError = pairingError,
            onBack = { activeSection = SettingsSection.MAIN },
            onRefreshTvs = onRefreshTvs,
            onStopTvDiscovery = onStopTvDiscovery,
            onPairTv = onPairTv,
            onDisconnectTv = onDisconnectTv,
            onDisconnectAllPhones = onDisconnectAllPhones
        )
        SettingsSection.STORAGE -> StorageSettingsSubScreen(
            cacheBytes = cacheSizeBytes,
            onBack = { activeSection = SettingsSection.MAIN },
            onClearCache = onClearCache,
            onClearHistory = onClearHistory
        )
        SettingsSection.THEME -> ThemeSubScreen(
            selected = settings.themeMode,
            onBack = { activeSection = SettingsSection.MAIN },
            onSelect = onSetThemeMode
        )
        SettingsSection.UPDATER -> UpdaterSubScreen(
            updateState = updateState,
            autoCheckUpdates = settings.autoCheckUpdates,
            onBack = { activeSection = SettingsSection.MAIN },
            onCheckUpdates = onCheckUpdates,
            onSetAutoCheckUpdates = onSetAutoCheckUpdates
        )
        SettingsSection.ABOUT -> AboutSubScreen(
            onBack = { activeSection = SettingsSection.MAIN }
        )
    }
}

@Composable
private fun SettingsMainMenu(
    settings: UserSettings,
    isTv: Boolean,
    accountHeader: AccountHeader,
    onSwitchProfile: () -> Unit,
    pairedTvName: String?,
    tvConnectedClients: Int,
    cacheSizeBytes: Long,
    updateState: UpdateCheckState,
    hiddenTvRows: Int,
    onShowTvRows: () -> Unit,
    onNavigate: (SettingsSection) -> Unit
) {
    val context = LocalContext.current
    val qualityLabel = if (settings.defaultQuality == 0) stringResource(R.string.settings_quality_auto) else stringResource(R.string.settings_quality_value, settings.defaultQuality)
    val subLabel = when (settings.defaultSubtitleLang) {
        "si" -> stringResource(R.string.settings_subtitle_sinhala_long)
        "en" -> stringResource(R.string.settings_subtitle_english)
        else -> stringResource(R.string.settings_subtitle_off)
    }
    val deviceDesc = if (isTv) {
        if (tvConnectedClients > 0) pluralStringResource(R.plurals.settings_phones_connected, tvConnectedClients, tvConnectedClients) else stringResource(R.string.settings_pair_phone_desc)
    } else {
        if (!pairedTvName.isNullOrBlank()) stringResource(R.string.settings_connected_to, pairedTvName) else stringResource(R.string.settings_pair_android_tv)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                color = TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }

        item {
            Material3SettingsGroup(
                title = stringResource(R.string.settings_group_account),
                items = listOf(
                    Material3SettingsItem(
                        icon = Icons.Default.SwitchAccount,
                        title = accountHeader.profileName ?: stringResource(R.string.profiles_guest),
                        description = stringResource(R.string.settings_switch_profile),
                        trailingContent = {
                            val name = accountHeader.profileName
                            if (name == null) GuestAvatar(32.dp) else ProfileAvatar(name, accountHeader.avatar, 32.dp)
                        },
                        onClick = onSwitchProfile
                    ),
                    Material3SettingsItem(
                        icon = Icons.Default.ManageAccounts,
                        title = stringResource(R.string.account_title),
                        description = accountHeader.syncSummary,
                        onClick = { onNavigate(SettingsSection.ACCOUNT) }
                    )
                )
            )
        }

        item {
            Material3SettingsGroup(
                title = stringResource(R.string.settings_group_content_playback),
                items = listOf(
                    Material3SettingsItem(
                        icon = Icons.Default.Language,
                        title = stringResource(R.string.settings_section_stream_source),
                        description = settings.selectedSource.displayName,
                        onClick = { onNavigate(SettingsSection.STREAM_SOURCE) }
                    ),
                    Material3SettingsItem(
                        icon = Icons.Default.PlayCircle,
                        title = stringResource(R.string.settings_section_player),
                        description = stringResource(R.string.settings_player_summary, qualityLabel, subLabel),
                        onClick = { onNavigate(SettingsSection.PLAYER) }
                    )
                )
            )
        }

        item {
            Material3SettingsGroup(
                title = stringResource(R.string.settings_group_devices_data),
                items = listOfNotNull(
                    if (isTv) Material3SettingsItem(
                        icon = Icons.Default.Tv,
                        title = stringResource(R.string.settings_tv_home_rows),
                        description = if (hiddenTvRows > 0) {
                            pluralStringResource(R.plurals.settings_tv_home_rows_hidden, hiddenTvRows, hiddenTvRows)
                        } else stringResource(R.string.settings_tv_home_rows_all_shown),
                        onClick = {
                            if (hiddenTvRows > 0) {
                                onShowTvRows()
                            } else {
                                // Every row is showing: open the TV's own home screen settings,
                                // where rows are hidden or moved.
                                runCatching {
                                    context.startActivity(
                                        Intent(android.provider.Settings.ACTION_HOME_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }.onFailure {
                                    Toast.makeText(context, R.string.settings_tv_home_rows_no_settings, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    ) else null,
                    Material3SettingsItem(
                        icon = Icons.Default.Devices,
                        title = stringResource(R.string.settings_section_connect_device),
                        description = deviceDesc,
                        onClick = { onNavigate(SettingsSection.CONNECT_DEVICE) }
                    ),
                    Material3SettingsItem(
                        icon = Icons.Default.Storage,
                        title = stringResource(R.string.settings_section_storage),
                        description = stringResource(R.string.settings_cache_summary, Formatter.formatShortFileSize(context, cacheSizeBytes)),
                        onClick = { onNavigate(SettingsSection.STORAGE) }
                    )
                )
            )
        }

        // Android TV always stays dark, so the choice is offered on phones only.
        if (!isTv) {
            item {
                Material3SettingsGroup(
                    title = stringResource(R.string.settings_group_appearance),
                    items = listOf(
                        Material3SettingsItem(
                            icon = themeIcon(settings.themeMode),
                            title = stringResource(R.string.settings_section_theme),
                            description = stringResource(themeLabel(settings.themeMode)),
                            onClick = { onNavigate(SettingsSection.THEME) }
                        )
                    )
                )
            }
        }

        item {
            Material3SettingsGroup(
                title = stringResource(R.string.settings_group_app_updates),
                items = listOf(
                    Material3SettingsItem(
                        icon = Icons.Default.SystemUpdate,
                        title = stringResource(R.string.settings_section_updater),
                        description = if (updateState is UpdateCheckState.UpdateAvailable) {
                            stringResource(R.string.settings_update_ready_summary, updateState.release.tagName)
                        } else stringResource(R.string.settings_current_version, BuildConfig.VERSION_NAME),
                        onClick = { onNavigate(SettingsSection.UPDATER) }
                    ),
                    Material3SettingsItem(
                        icon = Icons.Default.Info,
                        title = stringResource(R.string.settings_section_about),
                        description = stringResource(R.string.settings_about_summary, BuildConfig.APPLICATION_ID),
                        onClick = { onNavigate(SettingsSection.ABOUT) }
                    )
                )
            )
        }
    }
}

@Composable
internal fun SubScreenScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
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
            Text(title, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            content()
        }
    }
}

private fun themeLabel(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.settings_theme_system
    ThemeMode.LIGHT -> R.string.settings_theme_light
    ThemeMode.DARK -> R.string.settings_theme_dark
}

private fun themeIcon(mode: ThemeMode): ImageVector = when (mode) {
    ThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
    ThemeMode.LIGHT -> Icons.Default.LightMode
    ThemeMode.DARK -> Icons.Default.DarkMode
}

@Composable
private fun ThemeSubScreen(
    selected: ThemeMode,
    onBack: () -> Unit,
    onSelect: (ThemeMode) -> Unit
) {
    SubScreenScaffold(title = stringResource(R.string.settings_section_theme), onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(ThemeMode.entries.size) { index ->
                val mode = ThemeMode.entries[index]
                val isSelected = mode == selected
                val desc = when (mode) {
                    ThemeMode.SYSTEM -> R.string.settings_theme_system_desc
                    ThemeMode.LIGHT -> R.string.settings_theme_light_desc
                    ThemeMode.DARK -> R.string.settings_theme_dark_desc
                }
                Surface(
                    color = AppSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) MoviepireRed else AppBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(mode) })
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isSelected) MoviepireRed else AppSurfaceVariant,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    themeIcon(mode),
                                    contentDescription = null,
                                    tint = if (isSelected) Color.White else TextSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(themeLabel(mode)), color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(desc), color = TextMuted, fontSize = 12.sp)
                        }
                        RadioButton(
                            selected = isSelected,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = MoviepireRed, unselectedColor = TextMuted)
                        )
                    }
                }
            }
            item {
                Text(
                    text = stringResource(R.string.settings_theme_note),
                    color = TextMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun StreamSourceSettingsSubScreen(
    settings: UserSettings,
    onBack: () -> Unit,
    onSelectSource: (SourceProvider) -> Unit,
    onSetPreferredServer: (SourceProvider, String?) -> Unit
) {
    SubScreenScaffold(title = stringResource(R.string.settings_section_stream_source), onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionCard(stringResource(R.string.settings_select_primary_source)) {
                    SourceProvider.entries.forEach { provider ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectSource(provider) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.selectedSource == provider,
                                onClick = { onSelectSource(provider) },
                                colors = RadioButtonDefaults.colors(selectedColor = MoviepireRed)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(provider.displayName, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                if (provider.baseUrl.isNotBlank()) {
                                    Text(provider.baseUrl, color = TextMuted, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
            item {
                PreferredServerCard(
                    source = settings.selectedSource,
                    preferred = settings.preferredServers[settings.selectedSource.name],
                    onSelect = { label -> onSetPreferredServer(settings.selectedSource, label) }
                )
            }
        }
    }
}

/** The server of [source] to try first, or automatic (the server that worked last time). */
@Composable
private fun PreferredServerCard(
    source: SourceProvider,
    preferred: String?,
    onSelect: (String?) -> Unit
) {
    val movieServers = remember(source) { EmbedUrlBuilder.serverLabels(source, MediaType.MOVIE) }
    val tvServers = remember(source) { EmbedUrlBuilder.serverLabels(source, MediaType.TV) }
    val allServers = remember(source) { (movieServers + tvServers).distinct() }
    val moviesOnly = stringResource(R.string.settings_preferred_server_movies_only)
    val tvOnly = stringResource(R.string.settings_preferred_server_tv_only)
    val options: List<Triple<String?, String, String?>> =
        listOf(Triple(null, stringResource(R.string.settings_preferred_server_auto), stringResource(R.string.settings_preferred_server_auto_desc))) +
            allServers.map { label ->
                val note = when {
                    label !in tvServers -> moviesOnly
                    label !in movieServers -> tvOnly
                    else -> null
                }
                Triple(label, label, note)
            }
    // A server that is no longer in the list counts as automatic.
    val selected = preferred?.takeIf { it in allServers }

    SectionCard(stringResource(R.string.settings_preferred_server)) {
        Text(stringResource(R.string.settings_preferred_server_desc), color = TextMuted, fontSize = 12.sp, lineHeight = 16.sp)
        Spacer(Modifier.height(6.dp))
        options.forEach { (value, title, note) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(value) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = selected == value,
                    onClick = { onSelect(value) },
                    colors = RadioButtonDefaults.colors(selectedColor = MoviepireRed)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    if (note != null) {
                        Text(note, color = TextMuted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerSettingsSubScreen(
    settings: UserSettings,
    isTv: Boolean,
    onBack: () -> Unit,
    onSetDefaultQuality: (Int) -> Unit,
    onSetDefaultSubtitleLang: (String) -> Unit,
    onSetPipEnabled: (Boolean) -> Unit,
    onSetStreamTimeoutSeconds: (Int) -> Unit,
    onSetTimeoutAction: (TimeoutAction) -> Unit
) {
    val qualities = listOf(
        PlayerOption(0, stringResource(R.string.settings_quality_auto), stringResource(R.string.settings_quality_auto_desc), Icons.Default.AutoAwesome),
        PlayerOption(1080, stringResource(R.string.settings_quality_1080), stringResource(R.string.settings_quality_1080_desc), Icons.Default.HighQuality),
        PlayerOption(720, stringResource(R.string.settings_quality_720), stringResource(R.string.settings_quality_720_desc), Icons.Default.Hd),
        PlayerOption(480, stringResource(R.string.settings_quality_480), stringResource(R.string.settings_quality_480_desc), Icons.Default.Sd)
    )
    val subLanguages = listOf(
        "off" to stringResource(R.string.settings_subtitle_off),
        "en" to stringResource(R.string.settings_subtitle_english),
        "si" to stringResource(R.string.settings_subtitle_sinhala)
    )
    val timeouts = listOf(10, 15, 25, 40)

    SubScreenScaffold(title = stringResource(R.string.settings_section_player), onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Picture-in-picture is a phone feature; Android TV never uses it.
            if (!isTv) {
                item {
                    Material3SettingsGroup(
                        title = stringResource(R.string.settings_pip_title),
                        items = listOf(
                            Material3SettingsItem(
                                icon = Icons.Default.PictureInPictureAlt,
                                title = stringResource(R.string.settings_pip_enable),
                                description = stringResource(R.string.settings_pip_desc),
                                trailingContent = {
                                    Switch(
                                        checked = settings.pipEnabled,
                                        onCheckedChange = onSetPipEnabled,
                                        thumbContent = {
                                            Icon(
                                                if (settings.pipEnabled) Icons.Default.Check else Icons.Default.Close,
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize)
                                            )
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedIconColor = MoviepireRed,
                                            checkedTrackColor = MoviepireRed
                                        )
                                    )
                                },
                                onClick = { onSetPipEnabled(!settings.pipEnabled) }
                            )
                        )
                    )
                }
            }

            item { GroupTitle(stringResource(R.string.settings_default_quality)) }
            items(qualities.size) { index ->
                val option = qualities[index]
                OptionRow(
                    option = option,
                    selected = settings.defaultQuality == option.value,
                    shape = groupedShape(index, qualities.size),
                    onClick = { onSetDefaultQuality(option.value) }
                )
            }

            item { GroupTitle(stringResource(R.string.settings_subtitle_language)) }
            item {
                ChoiceCard(icon = Icons.Default.Subtitles, description = stringResource(R.string.settings_subtitle_language_desc)) {
                    subLanguages.forEach { (code, label) ->
                        ChoicePill(
                            label = label,
                            selected = settings.defaultSubtitleLang == code,
                            onClick = { onSetDefaultSubtitleLang(code) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item { GroupTitle(stringResource(R.string.settings_stream_timeout)) }
            item {
                ChoiceCard(
                    icon = Icons.Default.Timer,
                    description = stringResource(R.string.settings_stream_timeout_desc),
                    note = if (isTv) stringResource(R.string.settings_stream_timeout_tv_note) else null
                ) {
                    timeouts.forEach { sec ->
                        ChoicePill(
                            label = stringResource(R.string.settings_timeout_seconds, sec),
                            selected = settings.streamTimeoutSeconds == sec,
                            onClick = { onSetStreamTimeoutSeconds(sec) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item { GroupTitle(stringResource(R.string.settings_timeout_action)) }
            item {
                ChoiceCard(icon = Icons.Default.Dns, description = stringResource(R.string.settings_timeout_action_desc)) {
                    listOf(
                        TimeoutAction.ASK to stringResource(R.string.settings_timeout_action_ask),
                        TimeoutAction.AUTO_SWITCH to stringResource(R.string.settings_timeout_action_auto)
                    ).forEach { (action, label) ->
                        ChoicePill(
                            label = label,
                            selected = settings.timeoutAction == action,
                            onClick = { onSetTimeoutAction(action) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

private data class PlayerOption(val value: Int, val label: String, val description: String, val icon: ImageVector)

/** The rounded corners of one row in a group: big at the group's ends, small between rows. */
private fun groupedShape(index: Int, count: Int): RoundedCornerShape = when {
    count == 1 -> RoundedCornerShape(24.dp)
    index == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    index == count - 1 -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
    else -> RoundedCornerShape(6.dp)
}

@Composable
private fun GroupTitle(text: String) {
    Text(
        text = text,
        color = MoviepireRed,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 0.dp)
    )
}

@Composable
private fun OptionRow(
    option: PlayerOption,
    selected: Boolean,
    shape: RoundedCornerShape,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Surface(
        color = if (selected) MoviepireRed.copy(alpha = 0.10f) else AppSurface,
        shape = shape,
        // A clear outline for the TV remote's focus; the chosen row gets a thin red one.
        border = when {
            focused -> BorderStroke(2.dp, TextPrimary)
            selected -> BorderStroke(1.dp, MoviepireRed.copy(alpha = 0.6f))
            else -> null
        },
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = if (selected) MoviepireRed else AppSurfaceVariant,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        option.icon,
                        contentDescription = null,
                        tint = if (selected) Color.White else TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(option.label, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(option.description, color = TextMuted, fontSize = 12.sp)
            }
            if (selected) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MoviepireRed, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun ChoiceCard(
    icon: ImageVector,
    description: String,
    note: String? = null,
    choices: @Composable RowScope.() -> Unit
) {
    Surface(color = AppSurface, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MoviepireRed, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Text(description, color = TextMuted, fontSize = 12.sp, lineHeight = 16.sp)
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = choices
            )
            if (note != null) {
                Spacer(Modifier.height(10.dp))
                Text(note, color = TextMuted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(14.dp)
    Surface(
        color = if (selected) MoviepireRed else AppSurfaceVariant,
        shape = shape,
        border = if (focused) BorderStroke(2.dp, TextPrimary) else null,
        modifier = modifier
            .clip(shape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp)
        ) {
            if (selected) {
                Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                color = if (selected) Color.White else TextPrimary,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ConnectDeviceSubScreen(
    isTv: Boolean,
    tvPairingPin: String?,
    tvName: String?,
    tvIpAddress: String?,
    tvConnectedClients: Int,
    discoveredTvs: List<DiscoveredTv>,
    pairedTvName: String?,
    pairingError: String?,
    onBack: () -> Unit,
    onRefreshTvs: () -> Unit,
    onStopTvDiscovery: () -> Unit,
    onPairTv: (host: String, port: Int, pin: String) -> Unit,
    onDisconnectTv: () -> Unit,
    onDisconnectAllPhones: () -> Unit
) {
    val context = LocalContext.current
    if (!isTv) {
        // Look for TVs on the Wi-Fi only while this screen is open; it uses battery.
        DisposableEffect(Unit) {
            onRefreshTvs()
            onDispose { onStopTvDiscovery() }
        }
    }
    var pinInput by remember { mutableStateOf("") }
    var selectedTv by remember(discoveredTvs) { mutableStateOf(discoveredTvs.firstOrNull()) }
    var scanError by remember { mutableStateOf<String?>(null) }
    val invalidQrMessage = stringResource(R.string.settings_invalid_qr)
    val scannerUnavailableMessage = stringResource(R.string.settings_qr_scanner_unavailable)

    SubScreenScaffold(title = stringResource(R.string.settings_section_connect_device), onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isTv) {
                item {
                    TvPairingPanel(
                        tvPairingPin = tvPairingPin,
                        tvName = tvName,
                        tvIpAddress = tvIpAddress,
                        tvConnectedClients = tvConnectedClients,
                        onDisconnectAllPhones = onDisconnectAllPhones
                    )
                }
            } else {
                item {
                    if (!pairedTvName.isNullOrBlank()) {
                        SectionCard(stringResource(R.string.settings_connected_tv)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Cast, contentDescription = null, tint = AppInfo, modifier = Modifier.size(28.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(pairedTvName, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                        Text(stringResource(R.string.settings_video_on_tv_only), color = AppSuccess, fontSize = 12.sp)
                                    }
                                }
                                OutlinedButton(onClick = onDisconnectTv) {
                                    Text(stringResource(R.string.settings_disconnect), color = MoviepireRed)
                                }
                            }
                        }
                    } else {
                        SectionCard(stringResource(R.string.settings_available_tvs)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(stringResource(R.string.settings_auto_discovery), color = TextSecondary, fontSize = 13.sp)
                                IconButton(onClick = onRefreshTvs) {
                                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.settings_scan), tint = TextPrimary)
                                }
                            }

                            if (discoveredTvs.isEmpty()) {
                                Text(
                                    stringResource(R.string.settings_scanning_tvs),
                                    color = TextMuted,
                                    fontSize = 12.sp
                                )
                            } else {
                                discoveredTvs.forEach { tv ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedTv = tv }
                                            .padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = selectedTv?.deviceId == tv.deviceId,
                                            onClick = { selectedTv = tv },
                                            colors = RadioButtonDefaults.colors(selectedColor = MoviepireRed)
                                        )
                                        Column {
                                            Text(tv.name, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                            Text("${tv.host}:${tv.port}", color = TextMuted, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    scanError = null
                                    val options = GmsBarcodeScannerOptions.Builder()
                                        .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                                        .build()
                                    GmsBarcodeScanning.getClient(context, options)
                                        .startScan()
                                        .addOnSuccessListener { barcode ->
                                            val raw = barcode.rawValue.orEmpty()
                                            val uri = runCatching { Uri.parse(raw) }.getOrNull()
                                            val host = uri?.getQueryParameter("host").orEmpty()
                                            val port = uri?.getQueryParameter("port")?.toIntOrNull() ?: TvRemoteServer.DEFAULT_PORT
                                            val pin = uri?.getQueryParameter("pin").orEmpty()
                                            if (host.isNotBlank() && pin.length == 6) {
                                                pinInput = pin
                                                onPairTv(host, port, pin)
                                            } else {
                                                scanError = invalidQrMessage
                                            }
                                        }
                                        .addOnFailureListener { err ->
                                            scanError = err.localizedMessage ?: scannerUnavailableMessage
                                        }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.settings_scan_qr_on_tv), color = TextPrimary)
                            }
                            if (!scanError.isNullOrBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(scanError!!, color = MoviepireRed, fontSize = 12.sp)
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(R.string.settings_enter_pairing_code), color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            SixDigitPinInput(
                                pin = pinInput,
                                onPinChange = { newPin ->
                                    pinInput = newPin
                                    if (newPin.length == 6) {
                                        val tv = selectedTv ?: discoveredTvs.firstOrNull()
                                        if (tv != null) {
                                            onPairTv(tv.host, tv.port, newPin)
                                        }
                                    }
                                }
                            )
                            if (!pairingError.isNullOrBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(pairingError, color = MoviepireRed, fontSize = 12.sp)
                            }
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    val tv = selectedTv ?: discoveredTvs.firstOrNull()
                                    if (tv != null && pinInput.length == 6) {
                                        onPairTv(tv.host, tv.port, pinInput)
                                    }
                                },
                                enabled = (selectedTv ?: discoveredTvs.firstOrNull()) != null && pinInput.length == 6,
                                colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.settings_connect_pair_tv), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

        }
    }
}

/**
 * The TV side of pairing, made to be read from the sofa: a large QR code, the three steps,
 * and the code in big separate digits for anyone who types it instead.
 */
@Composable
private fun TvPairingPanel(
    tvPairingPin: String?,
    tvName: String?,
    tvIpAddress: String?,
    tvConnectedClients: Int,
    onDisconnectAllPhones: () -> Unit
) {
    val ready = !tvIpAddress.isNullOrBlank() && !tvPairingPin.isNullOrBlank()
    val qrPayload = "mixflix://pair?host=${tvIpAddress.orEmpty()}&port=${TvRemoteServer.DEFAULT_PORT}&pin=${tvPairingPin.orEmpty()}"
    val qrBitmap = remember(qrPayload, ready) { if (ready) generateQrBitmap(qrPayload, 600) else null }

    Surface(
        color = AppSurface,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(36.dp)
        ) {
            // The QR code on white, with room round it, so phone cameras read it from afar.
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(3.dp, MoviepireRed.copy(alpha = 0.85f)),
                    modifier = Modifier.size(260.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(14.dp)) {
                        if (qrBitmap != null) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = stringResource(R.string.settings_pairing_qr_code),
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = MoviepireRed, modifier = Modifier.size(36.dp))
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    stringResource(R.string.settings_pair_waiting_network),
                                    color = Color(0xFF444450),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = TextMuted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.settings_pair_qr_caption), color = TextMuted, fontSize = 13.sp)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Tv, contentDescription = null, tint = MoviepireRed, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        tvName ?: stringResource(R.string.settings_android_tv),
                        color = TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.settings_pair_phone_title), color = TextSecondary, fontSize = 14.sp)
                Spacer(Modifier.height(18.dp))

                listOf(
                    R.string.settings_pair_step_open,
                    R.string.settings_pair_step_settings,
                    R.string.settings_pair_step_scan
                ).forEachIndexed { index, step ->
                    PairingStep(number = index + 1, text = stringResource(step))
                    Spacer(Modifier.height(10.dp))
                }

                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.settings_pairing_code_label), color = TextMuted, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val digits = tvPairingPin.orEmpty().padEnd(6, '-').take(6)
                    digits.forEach { digit ->
                        Surface(
                            color = AppSurfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(width = 46.dp, height = 58.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = digit.toString(),
                                    color = AppGold,
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (tvConnectedClients > 0) AppSuccess else TextMuted)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_connected_phones, tvConnectedClients),
                        color = if (tvConnectedClients > 0) AppSuccess else TextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = stringResource(
                            R.string.settings_tv_ip,
                            tvIpAddress ?: stringResource(R.string.settings_detecting),
                            TvRemoteServer.DEFAULT_PORT
                        ),
                        color = TextMuted,
                        fontSize = 13.sp
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.settings_pair_same_wifi), color = TextMuted, fontSize = 12.sp)
                if (tvConnectedClients > 0) {
                    Spacer(Modifier.height(14.dp))
                    OutlinedButton(onClick = onDisconnectAllPhones, border = BorderStroke(1.dp, MoviepireRed)) {
                        Text(stringResource(R.string.settings_disconnect_phones), color = MoviepireRed, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PairingStep(number: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(MoviepireRed)
        ) {
            Text(number.toString(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Text(text, color = TextPrimary, fontSize = 16.sp)
    }
}

@Composable
private fun StorageSettingsSubScreen(
    cacheBytes: Long,
    onBack: () -> Unit,
    onClearCache: () -> Unit,
    onClearHistory: () -> Unit
) {
    val context = LocalContext.current
    var historyCleared by remember { mutableStateOf(false) }

    SubScreenScaffold(title = stringResource(R.string.settings_section_storage), onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionCard(stringResource(R.string.settings_app_cache)) {
                    Text(
                        text = stringResource(R.string.settings_cached_files, Formatter.formatShortFileSize(context, cacheBytes)),
                        color = TextSecondary,
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onClearCache,
                        colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed)
                    ) {
                        Text(stringResource(R.string.settings_clear_cache))
                    }
                }
            }
            item {
                SectionCard(stringResource(R.string.settings_watch_history)) {
                    Text(
                        text = if (historyCleared) stringResource(R.string.settings_watch_history_cleared) else stringResource(R.string.settings_watch_history_desc),
                        color = TextSecondary,
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = {
                        onClearHistory()
                        historyCleared = true
                    }) {
                        Text(stringResource(R.string.settings_clear_watch_history), color = TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdaterSubScreen(
    updateState: UpdateCheckState,
    autoCheckUpdates: Boolean,
    onBack: () -> Unit,
    onCheckUpdates: () -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit
) {
    val context = LocalContext.current
    // Check on opening, unless a check has already given an answer this session.
    LaunchedEffect(Unit) {
        if (updateState == UpdateCheckState.Idle || updateState is UpdateCheckState.Error) onCheckUpdates()
    }
    val checking = updateState == UpdateCheckState.Checking
    val release = (updateState as? UpdateCheckState.UpdateAvailable)?.release
    val hasUpdate = release != null

    SubScreenScaffold(title = stringResource(R.string.settings_section_updater), onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Surface(
                    color = if (hasUpdate) MaterialTheme.colorScheme.primaryContainer else AppSurface,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                    ) {
                        val onCard = if (hasUpdate) MaterialTheme.colorScheme.onPrimaryContainer else TextPrimary
                        Surface(
                            shape = CircleShape,
                            color = when {
                                hasUpdate -> MoviepireRed
                                updateState is UpdateCheckState.Error -> MoviepireRed.copy(alpha = 0.12f)
                                updateState is UpdateCheckState.UpToDate -> AppSuccess.copy(alpha = 0.15f)
                                else -> MoviepireRed.copy(alpha = 0.12f)
                            },
                            modifier = Modifier.size(72.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                when {
                                    checking -> CircularProgressIndicator(
                                        color = MoviepireRed,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    hasUpdate -> Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
                                    updateState is UpdateCheckState.Error -> Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MoviepireRed, modifier = Modifier.size(36.dp))
                                    updateState is UpdateCheckState.UpToDate -> Icon(Icons.Default.CheckCircle, contentDescription = null, tint = AppSuccess, modifier = Modifier.size(36.dp))
                                    else -> Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = MoviepireRed, modifier = Modifier.size(36.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = when {
                                checking -> stringResource(R.string.settings_update_checking)
                                hasUpdate -> stringResource(R.string.settings_update_available_title)
                                updateState is UpdateCheckState.Error -> stringResource(R.string.settings_update_check_failed_title)
                                updateState is UpdateCheckState.UpToDate -> stringResource(R.string.settings_update_up_to_date)
                                else -> stringResource(R.string.settings_check_for_updates)
                            },
                            color = onCard,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (release != null) {
                                stringResource(R.string.settings_update_new_version, release.tagName, BuildConfig.VERSION_NAME)
                            } else stringResource(R.string.settings_update_installed, BuildConfig.VERSION_NAME),
                            color = if (hasUpdate) onCard.copy(alpha = 0.8f) else TextMuted,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                        if (updateState is UpdateCheckState.Error) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(updateState.messageRes),
                                color = MoviepireRed,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(Modifier.height(20.dp))
                        if (release != null) {
                            Button(
                                onClick = {
                                    val url = release.downloadUrl ?: release.htmlUrl
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.settings_update_download), fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        OutlinedButton(
                            onClick = onCheckUpdates,
                            enabled = !checking,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (hasUpdate) onCard.copy(alpha = 0.4f) else AppBorder),
                            modifier = if (hasUpdate) Modifier.fillMaxWidth() else Modifier
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = onCard, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.settings_check_for_updates), color = onCard)
                        }
                    }
                }
            }

            if (release != null && release.body.isNotBlank()) {
                item {
                    SectionCard(stringResource(R.string.settings_update_whats_new, release.tagName)) {
                        if (release.publishedAt.isNotBlank()) {
                            Text(stringResource(R.string.settings_update_published, release.publishedAt), color = TextMuted, fontSize = 12.sp)
                            Spacer(Modifier.height(8.dp))
                        }
                        Text(release.body.trim().take(1500), color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
            }

            item {
                Material3SettingsGroup(
                    title = stringResource(R.string.settings_update_settings),
                    items = listOf(
                        Material3SettingsItem(
                            icon = Icons.Default.Sync,
                            title = stringResource(R.string.settings_update_auto_check),
                            description = stringResource(R.string.settings_update_auto_check_desc),
                            trailingContent = {
                                Switch(
                                    checked = autoCheckUpdates,
                                    onCheckedChange = onSetAutoCheckUpdates,
                                    thumbContent = {
                                        Icon(
                                            if (autoCheckUpdates) Icons.Default.Check else Icons.Default.Close,
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize)
                                        )
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedIconColor = MoviepireRed,
                                        checkedTrackColor = MoviepireRed
                                    )
                                )
                            },
                            onClick = { onSetAutoCheckUpdates(!autoCheckUpdates) }
                        ),
                        Material3SettingsItem(
                            icon = Icons.Default.NewReleases,
                            title = stringResource(R.string.settings_update_release_page),
                            description = MixFlixUpdater.GITHUB_RELEASES_URL.removePrefix("https://"),
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(MixFlixUpdater.GITHUB_RELEASES_URL)))
                                }
                            }
                        )
                    )
                )
            }
        }
    }
}

private const val DEVELOPER_NAME = "Gayan Chinthaka"
private const val DEVELOPER_AVATAR_URL = "https://github.com/GayanChinthaka.png"
private const val COMPANY_NAME = "Pokerlanka"

@Composable
private fun AboutSubScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    SubScreenScaffold(title = stringResource(R.string.settings_section_about), onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(104.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_foreground),
                        contentDescription = stringResource(R.string.settings_about_app_name),
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(Modifier.height(20.dp))
            }
            item {
                Text(
                    text = stringResource(R.string.settings_about_app_name),
                    color = TextPrimary,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                    color = TextMuted,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(32.dp))
            }
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.widthIn(max = 520.dp)
                ) {
                    AboutInfoCard(
                        title = stringResource(R.string.settings_about_developer),
                        value = DEVELOPER_NAME
                    ) {
                        Surface(shape = CircleShape, color = AppSurfaceVariant, modifier = Modifier.size(44.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = TextMuted, modifier = Modifier.size(24.dp))
                                AsyncImage(
                                    model = DEVELOPER_AVATAR_URL,
                                    contentDescription = DEVELOPER_NAME,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                    AboutInfoCard(
                        title = stringResource(R.string.settings_about_company),
                        value = COMPANY_NAME
                    ) { AboutIconBadge(Icons.Default.Business) }
                    AboutInfoCard(
                        title = stringResource(R.string.settings_about_github_repo),
                        value = MixFlixUpdater.GITHUB_REPO,
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(MixFlixUpdater.GITHUB_REPO_URL)))
                            }
                        }
                    ) { AboutIconBadge(Icons.Default.Code) }
                }
                Spacer(Modifier.height(40.dp))
            }
            item {
                Text(stringResource(R.string.settings_about_copyright), color = TextMuted, fontSize = 12.sp)
                Spacer(Modifier.height(2.dp))
                Text(BuildConfig.APPLICATION_ID, color = TextMuted.copy(alpha = 0.7f), fontSize = 11.sp)
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun AboutIconBadge(icon: ImageVector) {
    Surface(shape = CircleShape, color = MoviepireRed.copy(alpha = 0.12f), modifier = Modifier.size(44.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = MoviepireRed, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun AboutInfoCard(
    title: String,
    value: String,
    onClick: (() -> Unit)? = null,
    leading: @Composable () -> Unit
) {
    Surface(
        color = AppSurface,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = if (IsAppThemeDark) 0.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(16.dp)
        ) {
            leading()
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = TextMuted, fontSize = 12.sp)
                Text(value, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (onClick != null) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun SixDigitPinInput(
    pin: String,
    onPinChange: (String) -> Unit
) {
    BasicTextField(
        value = pin,
        onValueChange = { raw ->
            val digits = raw.filter { it.isDigit() }.take(6)
            onPinChange(digits)
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        decorationBox = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(6) { index ->
                    val char = pin.getOrNull(index)?.toString().orEmpty()
                    val isFocused = pin.length == index || (pin.length == 6 && index == 5)
                    Surface(
                        color = AppBackground,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            width = if (isFocused) 1.5.dp else 1.dp,
                            color = if (isFocused) MoviepireRed else AppBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = char,
                                color = TextPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    )
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        color = AppSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

/** A QR code as a bitmap: black on white, with a one-module quiet zone. */
private fun generateQrBitmap(content: String, sizePx: Int): Bitmap? = runCatching {
    val hints = mapOf(
        EncodeHintType.MARGIN to 1,
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M
    )
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
    val pixels = IntArray(sizePx * sizePx) { i ->
        if (matrix[i % sizePx, i / sizePx]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.RGB_565)
}.getOrNull()
