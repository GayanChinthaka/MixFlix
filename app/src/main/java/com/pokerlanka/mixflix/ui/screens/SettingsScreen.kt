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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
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
    onPairTv: (host: String, port: Int, pin: String) -> Unit,
    onDisconnectTv: () -> Unit,
    onDisconnectAllPhones: () -> Unit = {},
    onClearCache: () -> Long,
    onClearHistory: () -> Unit,
    onCheckUpdates: () -> Unit
) {
    var activeSection by remember { mutableStateOf(SettingsSection.MAIN) }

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
            onPairTv = onPairTv,
            onDisconnectTv = onDisconnectTv,
            onDisconnectAllPhones = onDisconnectAllPhones
        )
        SettingsSection.STORAGE -> StorageSettingsSubScreen(
            initialCacheBytes = cacheSizeBytes,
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
    onNavigate: (SettingsSection) -> Unit
) {
    val context = LocalContext.current
    val qualityLabel = if (settings.defaultQuality == 0) "Auto (Best)" else "${settings.defaultQuality}p"
    val subLabel = when (settings.defaultSubtitleLang) {
        "si" -> "සිංහල (Sinhala)"
        "en" -> "English"
        else -> "Off"
    }
    val deviceDesc = if (isTv) {
        if (tvConnectedClients > 0) "$tvConnectedClients phone(s) connected" else "Pair with phone via 6-digit PIN or QR"
    } else {
        if (!pairedTvName.isNullOrBlank()) "Connected to $pairedTvName" else "Pair with Android TV"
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
                text = "Settings",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }

        item {
            Material3SettingsGroup(
                title = "Content & Playback",
                items = listOf(
                    Material3SettingsItem(
                        icon = Icons.Default.Language,
                        title = "Stream Source",
                        description = settings.selectedSource.displayName,
                        onClick = { onNavigate(SettingsSection.STREAM_SOURCE) }
                    ),
                    Material3SettingsItem(
                        icon = Icons.Default.PlayCircle,
                        title = "Player",
                        description = "Quality: $qualityLabel • Subtitles: $subLabel",
                        onClick = { onNavigate(SettingsSection.PLAYER) }
                    )
                )
            )
        }

        item {
            Material3SettingsGroup(
                title = "Devices & Data",
                items = listOf(
                    Material3SettingsItem(
                        icon = Icons.Default.Devices,
                        title = "Connect Device",
                        description = deviceDesc,
                        onClick = { onNavigate(SettingsSection.CONNECT_DEVICE) }
                    ),
                    Material3SettingsItem(
                        icon = Icons.Default.Storage,
                        title = "Storage",
                        description = "Cache: ${Formatter.formatShortFileSize(context, cacheSizeBytes)}",
                        onClick = { onNavigate(SettingsSection.STORAGE) }
                    )
                )
            )
        }

        item {
            Material3SettingsGroup(
                title = "App & Updates",
                items = listOf(
                    Material3SettingsItem(
                        icon = Icons.Default.SystemUpdate,
                        title = "Updater",
                        description = "Current version: v${BuildConfig.VERSION_NAME}",
                        onClick = { onNavigate(SettingsSection.UPDATER) }
                    ),
                    Material3SettingsItem(
                        icon = Icons.Default.Info,
                        title = "About",
                        description = "MixFlix • ${BuildConfig.APPLICATION_ID}",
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
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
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

    SubScreenScaffold(title = "Stream Source", onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionCard("Select Primary Source") {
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
                SectionCard("Add Custom Site URL") {
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        placeholder = { Text("Site Name (optional)", color = Color.Gray) },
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
                        Text("Save Custom URL")
                    }

                    if (settings.customSites.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Text("Saved Custom Sites", color = Color.LightGray, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Gray)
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
    val qualities = listOf(0 to "Auto (Best)", 1080 to "1080p Full HD", 720 to "720p HD", 480 to "480p SD")
    val subLanguages = listOf("off" to "Off", "en" to "English", "si" to "සිංහල")
    val timeouts = listOf(10, 15, 25, 40)

    SubScreenScaffold(title = "Player", onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionCard("Picture-in-Picture (PiP)") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable PiP Mode", color = Color.White, fontSize = 15.sp)
                            Text("Minimize video into a floating window when leaving the app", color = Color.Gray, fontSize = 12.sp)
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
                SectionCard("Default Video Quality") {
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
                SectionCard("Preferred Subtitle Language") {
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
                SectionCard("Stream Load Timeout") {
                    Text(
                        text = "Wait time per server before trying the next server (increase for slower internet or TV)",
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
                                    text = "${sec}s",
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
    onPairTv: (host: String, port: Int, pin: String) -> Unit,
    onDisconnectTv: () -> Unit,
    onDisconnectAllPhones: () -> Unit
) {
    val context = LocalContext.current
    var manualHost by remember { mutableStateOf("") }
    var pinInput by remember { mutableStateOf("") }
    var selectedTv by remember { mutableStateOf<DiscoveredTv?>(null) }
    var scanError by remember { mutableStateOf<String?>(null) }

    SubScreenScaffold(title = "Connect Device", onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isTv) {
                item {
                    SectionCard("Pair Your Phone with This TV") {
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
                                    contentDescription = "Pairing QR Code",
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
                                    Text(tvName ?: "Android TV", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.height(8.dp))
                                Text("6-Digit Pairing Code", color = Color.Gray, fontSize = 12.sp)
                                Text(
                                    text = tvPairingPin ?: "------",
                                    color = Color(0xFFFFD54F),
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 4.sp
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "IP: ${tvIpAddress ?: "Detecting..."}:${TvRemoteServer.DEFAULT_PORT}",
                                    color = Color.LightGray,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "Connected Phones: $tvConnectedClients",
                                    color = if (tvConnectedClients > 0) Color(0xFF4CAF50) else Color.Gray,
                                    fontSize = 12.sp
                                )
                                if (tvConnectedClients > 0) {
                                    Spacer(Modifier.height(10.dp))
                                    OutlinedButton(onClick = onDisconnectAllPhones) {
                                        Text("Disconnect Phones", color = MoviepireRed, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    if (!pairedTvName.isNullOrBlank()) {
                        SectionCard("Connected TV") {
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
                                        Text("Video loads on TV only", color = Color(0xFF4CAF50), fontSize = 12.sp)
                                    }
                                }
                                OutlinedButton(onClick = onDisconnectTv) {
                                    Text("Disconnect", color = MoviepireRed)
                                }
                            }
                        }
                    } else {
                        SectionCard("Available TVs on Wi-Fi") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Auto-Discovery (Same Wi-Fi)", color = Color.LightGray, fontSize = 13.sp)
                                IconButton(onClick = onRefreshTvs) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Scan", tint = Color.White)
                                }
                            }

                            if (discoveredTvs.isEmpty()) {
                                Text(
                                    "Scanning for MixFlix TVs... You can also enter your TV's IP address below.",
                                    color = Color.Gray,
                                    fontSize = 12.sp
                                )
                            } else {
                                discoveredTvs.forEach { tv ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedTv = tv
                                                manualHost = tv.host
                                            }
                                            .padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = selectedTv?.deviceId == tv.deviceId,
                                            onClick = {
                                                selectedTv = tv
                                                manualHost = tv.host
                                            },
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
                                                manualHost = host
                                                pinInput = pin
                                                onPairTv(host, port, pin)
                                            } else {
                                                scanError = "Invalid MixFlix TV QR code"
                                            }
                                        }
                                        .addOnFailureListener { err ->
                                            scanError = err.localizedMessage ?: "QR scanner unavailable"
                                        }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Scan QR Code on TV", color = Color.White)
                            }
                            if (!scanError.isNullOrBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(scanError!!, color = MoviepireRed, fontSize = 12.sp)
                            }
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = manualHost,
                                onValueChange = { manualHost = it },
                                placeholder = { Text("TV IP Address (e.g. 192.168.1.50)", color = Color.Gray) },
                                singleLine = true,
                                colors = textFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(12.dp))
                            Text("Enter 6-Digit Pairing Code", color = Color.LightGray, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            SixDigitPinInput(
                                pin = pinInput,
                                onPinChange = { newPin ->
                                    pinInput = newPin
                                    if (newPin.length == 6) {
                                        val host = manualHost.trim().ifBlank { selectedTv?.host.orEmpty() }
                                        val port = selectedTv?.port ?: TvRemoteServer.DEFAULT_PORT
                                        if (host.isNotBlank()) {
                                            onPairTv(host, port, newPin)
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
                                    val host = manualHost.trim().ifBlank { selectedTv?.host.orEmpty() }
                                    val port = selectedTv?.port ?: TvRemoteServer.DEFAULT_PORT
                                    if (host.isNotBlank() && pinInput.length == 6) {
                                        onPairTv(host, port, pinInput)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Connect & Pair TV", fontWeight = FontWeight.Bold)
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
    initialCacheBytes: Long,
    onBack: () -> Unit,
    onClearCache: () -> Long,
    onClearHistory: () -> Unit
) {
    val context = LocalContext.current
    var cacheBytes by remember { mutableLongStateOf(initialCacheBytes) }
    var historyCleared by remember { mutableStateOf(false) }

    SubScreenScaffold(title = "Storage", onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionCard("App Cache") {
                    Text(
                        text = "Cached images & subtitle files: ${Formatter.formatShortFileSize(context, cacheBytes)}",
                        color = Color.LightGray,
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { cacheBytes = onClearCache() },
                        colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed)
                    ) {
                        Text("Clear Cache")
                    }
                }
            }
            item {
                SectionCard("Watch History") {
                    Text(
                        text = if (historyCleared) "Watch history cleared." else "Remove all Continue Watching progress from this device.",
                        color = Color.LightGray,
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = {
                        onClearHistory()
                        historyCleared = true
                    }) {
                        Text("Clear Watch History", color = Color.White)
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

    SubScreenScaffold(title = "Updater", onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionCard("MixFlix Updates") {
                    Text("Installed Version: v${BuildConfig.VERSION_NAME}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Repository: ${MixFlixUpdater.GITHUB_REPO}", color = Color.Gray, fontSize = 12.sp)
                    Spacer(Modifier.height(14.dp))

                    when (updateState) {
                        UpdateCheckState.Idle -> {
                            Button(
                                onClick = onCheckUpdates,
                                colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Check for Updates")
                            }
                        }
                        UpdateCheckState.Checking -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(color = MoviepireRed, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("Checking GitHub Releases...", color = Color.LightGray, fontSize = 14.sp)
                            }
                        }
                        is UpdateCheckState.UpToDate -> {
                            Text("You are on the latest version (v${updateState.currentVersion}).", color = Color(0xFF4CAF50), fontSize = 14.sp)
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(onClick = onCheckUpdates) {
                                Text("Check Again", color = Color.White)
                            }
                        }
                        is UpdateCheckState.UpdateAvailable -> {
                            val rel = updateState.release
                            Text("New Update Available: ${rel.tagName}", color = Color(0xFFFFD54F), fontSize = 16.sp, fontWeight = FontWeight.Bold)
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
                                Text("Download APK (${rel.tagName})")
                            }
                        }
                        is UpdateCheckState.Error -> {
                            Text(updateState.message, color = MoviepireRed, fontSize = 13.sp)
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(onClick = onCheckUpdates) {
                                Text("Retry", color = Color.White)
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
    SubScreenScaffold(title = "About", onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Material3SettingsGroup(
                    items = listOf(
                        Material3SettingsItem(
                            icon = Icons.Default.Tv,
                            title = "MixFlix",
                            description = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                        ),
                        Material3SettingsItem(
                            icon = Icons.Default.Person,
                            title = "Developer",
                            description = "Gayan Chinthaka • Pokerlanka"
                        ),
                        Material3SettingsItem(
                            icon = Icons.Default.Info,
                            title = "Package Name",
                            description = BuildConfig.APPLICATION_ID
                        ),
                        Material3SettingsItem(
                            icon = Icons.Default.Code,
                            title = "GitHub Repository",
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
