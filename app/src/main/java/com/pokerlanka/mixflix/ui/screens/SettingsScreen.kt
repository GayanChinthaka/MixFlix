package com.pokerlanka.mixflix.ui.screens

import android.content.Intent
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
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
import com.pokerlanka.mixflix.core.model.SourceProvider
import com.pokerlanka.mixflix.core.remote.DiscoveredTv
import com.pokerlanka.mixflix.core.remote.TvRemoteServer
import com.pokerlanka.mixflix.core.settings.UserSettings
import com.pokerlanka.mixflix.core.updater.MixFlixUpdater
import com.pokerlanka.mixflix.core.updater.UpdateCheckState
import com.pokerlanka.mixflix.ui.component.Material3SettingsGroup
import com.pokerlanka.mixflix.ui.component.Material3SettingsItem
import com.pokerlanka.mixflix.ui.theme.DarkBackground
import com.pokerlanka.mixflix.ui.theme.DarkSurface
import com.pokerlanka.mixflix.ui.theme.MoviepireRed

private enum class SettingsSection {
    MAIN,
    STREAM_SOURCE,
    PLAYER,
    CONNECT_DEVICE,
    STORAGE,
    UPDATER,
    ABOUT
}

@Composable
fun SettingsScreen(
    settings: UserSettings,
    isTv: Boolean,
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
    onAddCustomSite: (name: String, url: String) -> Unit,
    onSelectCustomSite: (String) -> Unit,
    onRemoveCustomSite: (String) -> Unit,
    onSetDefaultQuality: (Int) -> Unit,
    onSetDefaultSubtitleLang: (String) -> Unit,
    onSetPipEnabled: (Boolean) -> Unit,
    onSetStreamTimeoutSeconds: (Int) -> Unit,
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
            pairedTvName = pairedTvName,
            tvConnectedClients = tvConnectedClients,
            cacheSizeBytes = cacheSizeBytes,
            hiddenTvRows = hiddenTvRows,
            onShowTvRows = onShowTvRows,
            onNavigate = { activeSection = it }
        )
        SettingsSection.STREAM_SOURCE -> StreamSourceSettingsSubScreen(
            settings = settings,
            onBack = { activeSection = SettingsSection.MAIN },
            onSelectSource = onSelectSource,
            onAddCustomSite = onAddCustomSite,
            onSelectCustomSite = onSelectCustomSite,
            onRemoveCustomSite = onRemoveCustomSite
        )
        SettingsSection.PLAYER -> PlayerSettingsSubScreen(
            settings = settings,
            onBack = { activeSection = SettingsSection.MAIN },
            onSetDefaultQuality = onSetDefaultQuality,
            onSetDefaultSubtitleLang = onSetDefaultSubtitleLang,
            onSetPipEnabled = onSetPipEnabled,
            onSetStreamTimeoutSeconds = onSetStreamTimeoutSeconds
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
        SettingsSection.UPDATER -> UpdaterSubScreen(
            updateState = updateState,
            onBack = { activeSection = SettingsSection.MAIN },
            onCheckUpdates = onCheckUpdates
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
    pairedTvName: String?,
    tvConnectedClients: Int,
    cacheSizeBytes: Long,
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
            .background(DarkBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 4.dp)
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
                        onClick = { if (hiddenTvRows > 0) onShowTvRows() }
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

        item {
            Material3SettingsGroup(
                title = stringResource(R.string.settings_group_app_updates),
                items = listOf(
                    Material3SettingsItem(
                        icon = Icons.Default.SystemUpdate,
                        title = stringResource(R.string.settings_section_updater),
                        description = stringResource(R.string.settings_current_version, BuildConfig.VERSION_NAME),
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
private fun SubScreenScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_back), tint = Color.White)
            }
            Spacer(Modifier.width(4.dp))
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun StreamSourceSettingsSubScreen(
    settings: UserSettings,
    onBack: () -> Unit,
    onSelectSource: (SourceProvider) -> Unit,
    onAddCustomSite: (name: String, url: String) -> Unit,
    onSelectCustomSite: (String) -> Unit,
    onRemoveCustomSite: (String) -> Unit
) {
    var customName by remember { mutableStateOf("") }
    var customUrl by remember { mutableStateOf("") }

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
                                Text(provider.displayName, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                if (provider.baseUrl.isNotBlank()) {
                                    Text(provider.baseUrl, color = Color.Gray, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(stringResource(R.string.settings_add_custom_site)) {
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        placeholder = { Text(stringResource(R.string.settings_site_name_hint), color = Color.Gray) },
                        singleLine = true,
                        colors = textFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customUrl,
                        onValueChange = { customUrl = it },
                        placeholder = { Text("https://example.com", color = Color.Gray) },
                        singleLine = true,
                        colors = textFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (customUrl.isNotBlank()) {
                                onAddCustomSite(customName, customUrl)
                                customName = ""
                                customUrl = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_save_custom_url))
                    }

                    if (settings.customSites.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Text(stringResource(R.string.settings_saved_custom_sites), color = Color.LightGray, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        settings.customSites.forEach { site ->
                            val isActive = settings.selectedSource == SourceProvider.CUSTOM &&
                                settings.activeCustomSite?.id == site.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectCustomSite(site.id) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isActive,
                                    onClick = { onSelectCustomSite(site.id) },
                                    colors = RadioButtonDefaults.colors(selectedColor = MoviepireRed)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(site.name, color = Color.White, fontSize = 14.sp)
                                    Text(site.baseUrl, color = Color.Gray, fontSize = 12.sp)
                                }
                                IconButton(onClick = { onRemoveCustomSite(site.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.settings_delete), tint = Color.Gray)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerSettingsSubScreen(
    settings: UserSettings,
    onBack: () -> Unit,
    onSetDefaultQuality: (Int) -> Unit,
    onSetDefaultSubtitleLang: (String) -> Unit,
    onSetPipEnabled: (Boolean) -> Unit,
    onSetStreamTimeoutSeconds: (Int) -> Unit
) {
    val qualities = listOf(
        0 to stringResource(R.string.settings_quality_auto),
        1080 to stringResource(R.string.settings_quality_1080),
        720 to stringResource(R.string.settings_quality_720),
        480 to stringResource(R.string.settings_quality_480)
    )
    val subLanguages = listOf(
        "off" to stringResource(R.string.settings_subtitle_off),
        "en" to stringResource(R.string.settings_subtitle_english),
        "si" to stringResource(R.string.settings_subtitle_sinhala)
    )
    val timeouts = listOf(10, 15, 25, 40)

    SubScreenScaffold(title = stringResource(R.string.settings_section_player), onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionCard(stringResource(R.string.settings_pip_title)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_pip_enable), color = Color.White, fontSize = 15.sp)
                            Text(stringResource(R.string.settings_pip_desc), color = Color.Gray, fontSize = 12.sp)
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = settings.pipEnabled,
                            onCheckedChange = onSetPipEnabled,
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = MoviepireRed)
                        )
                    }
                }
            }

            item {
                SectionCard(stringResource(R.string.settings_default_quality)) {
                    qualities.forEach { (height, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSetDefaultQuality(height) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.defaultQuality == height,
                                onClick = { onSetDefaultQuality(height) },
                                colors = RadioButtonDefaults.colors(selectedColor = MoviepireRed)
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Default.HighQuality, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(label, color = Color.White, fontSize = 15.sp)
                        }
                    }
                }
            }

            item {
                SectionCard(stringResource(R.string.settings_subtitle_language)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        subLanguages.forEach { (code, label) ->
                            val selected = settings.defaultSubtitleLang == code
                            Surface(
                                color = if (selected) MoviepireRed else DarkBackground,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (selected) MoviepireRed else Color.DarkGray),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSetDefaultSubtitleLang(code) }
                            ) {
                                Text(
                                    text = label,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(stringResource(R.string.settings_stream_timeout)) {
                    Text(
                        text = stringResource(R.string.settings_stream_timeout_desc),
                        color = Color.Gray,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        timeouts.forEach { sec ->
                            val selected = settings.streamTimeoutSeconds == sec
                            Surface(
                                color = if (selected) MoviepireRed else DarkBackground,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (selected) MoviepireRed else Color.DarkGray),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSetStreamTimeoutSeconds(sec) }
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_timeout_seconds, sec),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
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
                    SectionCard(stringResource(R.string.settings_pair_phone_title)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            val qrPayload = "mixflix://pair?host=${tvIpAddress.orEmpty()}&port=${TvRemoteServer.DEFAULT_PORT}&pin=${tvPairingPin.orEmpty()}"
                            val qrBitmap = remember(qrPayload) { generateQrBitmap(qrPayload, 320) }
                            if (qrBitmap != null) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = stringResource(R.string.settings_pairing_qr_code),
                                    modifier = Modifier
                                        .size(140.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White)
                                        .padding(6.dp)
                                )
                            }
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Tv, contentDescription = null, tint = MoviepireRed)
                                    Spacer(Modifier.width(8.dp))
                                    Text(tvName ?: stringResource(R.string.settings_android_tv), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(stringResource(R.string.settings_pairing_code_label), color = Color.Gray, fontSize = 12.sp)
                                Text(
                                    text = tvPairingPin ?: "------",
                                    color = Color(0xFFFFD54F),
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 4.sp
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = stringResource(
                                        R.string.settings_tv_ip,
                                        tvIpAddress ?: stringResource(R.string.settings_detecting),
                                        TvRemoteServer.DEFAULT_PORT
                                    ),
                                    color = Color.LightGray,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = stringResource(R.string.settings_connected_phones, tvConnectedClients),
                                    color = if (tvConnectedClients > 0) Color(0xFF4CAF50) else Color.Gray,
                                    fontSize = 12.sp
                                )
                                if (tvConnectedClients > 0) {
                                    Spacer(Modifier.height(10.dp))
                                    OutlinedButton(onClick = onDisconnectAllPhones) {
                                        Text(stringResource(R.string.settings_disconnect_phones), color = MoviepireRed, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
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
                                    Icon(Icons.Default.Cast, contentDescription = null, tint = Color(0xFF58A6FF), modifier = Modifier.size(28.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(pairedTvName, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                        Text(stringResource(R.string.settings_video_on_tv_only), color = Color(0xFF4CAF50), fontSize = 12.sp)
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
                                Text(stringResource(R.string.settings_auto_discovery), color = Color.LightGray, fontSize = 13.sp)
                                IconButton(onClick = onRefreshTvs) {
                                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.settings_scan), tint = Color.White)
                                }
                            }

                            if (discoveredTvs.isEmpty()) {
                                Text(
                                    stringResource(R.string.settings_scanning_tvs),
                                    color = Color.Gray,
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
                                            Text(tv.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                            Text("${tv.host}:${tv.port}", color = Color.Gray, fontSize = 12.sp)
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
                                Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.settings_scan_qr_on_tv), color = Color.White)
                            }
                            if (!scanError.isNullOrBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(scanError!!, color = MoviepireRed, fontSize = 12.sp)
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(R.string.settings_enter_pairing_code), color = Color.LightGray, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
                        color = Color.LightGray,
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
                        color = Color.LightGray,
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = {
                        onClearHistory()
                        historyCleared = true
                    }) {
                        Text(stringResource(R.string.settings_clear_watch_history), color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdaterSubScreen(
    updateState: UpdateCheckState,
    onBack: () -> Unit,
    onCheckUpdates: () -> Unit
) {
    val context = LocalContext.current

    SubScreenScaffold(title = stringResource(R.string.settings_section_updater), onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionCard(stringResource(R.string.settings_updates_title)) {
                    Text(stringResource(R.string.settings_installed_version, BuildConfig.VERSION_NAME), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.settings_repository, MixFlixUpdater.GITHUB_REPO), color = Color.Gray, fontSize = 12.sp)
                    Spacer(Modifier.height(14.dp))

                    when (updateState) {
                        UpdateCheckState.Idle -> {
                            Button(
                                onClick = onCheckUpdates,
                                colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.settings_check_for_updates))
                            }
                        }
                        UpdateCheckState.Checking -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(color = MoviepireRed, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(stringResource(R.string.settings_checking_releases), color = Color.LightGray, fontSize = 14.sp)
                            }
                        }
                        is UpdateCheckState.UpToDate -> {
                            Text(stringResource(R.string.settings_up_to_date, updateState.currentVersion), color = Color(0xFF4CAF50), fontSize = 14.sp)
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(onClick = onCheckUpdates) {
                                Text(stringResource(R.string.settings_check_again), color = Color.White)
                            }
                        }
                        is UpdateCheckState.UpdateAvailable -> {
                            val rel = updateState.release
                            Text(stringResource(R.string.settings_update_available, rel.tagName), color = Color(0xFFFFD54F), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            if (rel.body.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(rel.body.take(400), color = Color.LightGray, fontSize = 12.sp)
                            }
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    val url = rel.downloadUrl ?: rel.htmlUrl
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.settings_download_apk, rel.tagName))
                            }
                        }
                        is UpdateCheckState.Error -> {
                            Text(
                                stringResource(R.string.update_check_failed, stringResource(updateState.messageRes)),
                                color = MoviepireRed,
                                fontSize = 13.sp
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(onClick = onCheckUpdates) {
                                Text(stringResource(R.string.error_retry), color = Color.White)
                            }
                        }
                    }
                }
            }

        }
    }
}

@Composable
private fun AboutSubScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    SubScreenScaffold(title = stringResource(R.string.settings_section_about), onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Material3SettingsGroup(
                    items = listOf(
                        Material3SettingsItem(
                            icon = Icons.Default.Tv,
                            title = stringResource(R.string.settings_about_app_name),
                            description = stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
                        ),
                        Material3SettingsItem(
                            icon = Icons.Default.Person,
                            title = stringResource(R.string.settings_about_developer),
                            description = stringResource(R.string.settings_about_developer_name)
                        ),
                        Material3SettingsItem(
                            icon = Icons.Default.Info,
                            title = stringResource(R.string.settings_about_package_name),
                            description = BuildConfig.APPLICATION_ID
                        ),
                        Material3SettingsItem(
                            icon = Icons.Default.Code,
                            title = stringResource(R.string.settings_about_github_repo),
                            description = MixFlixUpdater.GITHUB_REPO_URL,
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(MixFlixUpdater.GITHUB_REPO_URL)))
                            }
                        )
                    )
                )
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
                        color = DarkBackground,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            width = if (isFocused) 1.5.dp else 1.dp,
                            color = if (isFocused) MoviepireRed else Color.DarkGray
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = char,
                                color = Color.White,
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
        color = DarkSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun textFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MoviepireRed,
    unfocusedBorderColor = Color.DarkGray,
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White
)

private fun generateQrBitmap(content: String, sizePx: Int): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
    for (x in 0 until sizePx) {
        for (y in 0 until sizePx) {
            bmp.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        }
    }
    bmp
}.getOrNull()
