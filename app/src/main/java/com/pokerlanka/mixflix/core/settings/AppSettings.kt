package com.pokerlanka.mixflix.core.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pokerlanka.mixflix.core.adblock.AdBlockEngine
import com.pokerlanka.mixflix.core.model.SourceProvider
import com.pokerlanka.mixflix.core.player.TimeoutAction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "mixflix_settings")

/** Light or dark look. Android TV and the video player always stay dark. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class UserSettings(
    val selectedSource: SourceProvider = SourceProvider.FILMPIRE,
    val defaultQuality: Int = 0, // 0 = Auto, 1080, 720, 480
    val defaultSubtitleLang: String = "si", // "si", "en", "off"
    val pipEnabled: Boolean = false,
    val streamTimeoutSeconds: Int = 15,
    /** Ask by default: on slow internet a server that is slow to start may still be the best one. */
    val timeoutAction: TimeoutAction = TimeoutAction.ASK,
    /** Dark by default: the app was dark-only before, and films look best on dark. */
    val themeMode: ThemeMode = ThemeMode.DARK,
    /** Look for a new release on GitHub each time the app starts. */
    val autoCheckUpdates: Boolean = true,
    val savedTvHost: String = "",
    val savedTvPort: Int = 8765,
    val savedTvPin: String = "",
    val savedTvName: String = "",
    /** Label of the last server that gave a stream, per source name. Tried first next time. */
    val lastGoodServers: Map<String, String> = emptyMap(),
    /** Label of the server the viewer chose to try first, per source name. None means automatic. */
    val preferredServers: Map<String, String> = emptyMap()
)

class AppSettingsRepository(private val context: Context) {

    private object Keys {
        val SELECTED_SOURCE = stringPreferencesKey("selected_source")
        val DEFAULT_QUALITY = intPreferencesKey("default_quality")
        val DEFAULT_SUBTITLE_LANG = stringPreferencesKey("default_subtitle_lang")
        val PIP_ENABLED = booleanPreferencesKey("pip_enabled")
        val STREAM_TIMEOUT_SECONDS = intPreferencesKey("stream_timeout_seconds")
        val TIMEOUT_ACTION = stringPreferencesKey("stream_timeout_action")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val SAVED_TV_HOST = stringPreferencesKey("saved_tv_host")
        val SAVED_TV_PORT = intPreferencesKey("saved_tv_port")
        val SAVED_TV_PIN = stringPreferencesKey("saved_tv_pin")
        val SAVED_TV_NAME = stringPreferencesKey("saved_tv_name")
        fun lastGoodServer(source: SourceProvider) = stringPreferencesKey("last_good_server_${source.name}")
        fun preferredServer(source: SourceProvider) = stringPreferencesKey("preferred_server_${source.name}")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        AdBlockEngine.isEnabled = true
        val sourceName = prefs[Keys.SELECTED_SOURCE] ?: SourceProvider.FILMPIRE.name
        val source = runCatching { SourceProvider.valueOf(sourceName) }.getOrDefault(SourceProvider.FILMPIRE)

        UserSettings(
            selectedSource = source,
            defaultQuality = prefs[Keys.DEFAULT_QUALITY] ?: 0,
            defaultSubtitleLang = prefs[Keys.DEFAULT_SUBTITLE_LANG] ?: "si",
            pipEnabled = prefs[Keys.PIP_ENABLED] ?: false,
            streamTimeoutSeconds = prefs[Keys.STREAM_TIMEOUT_SECONDS] ?: 15,
            timeoutAction = prefs[Keys.TIMEOUT_ACTION]
                ?.let { name -> TimeoutAction.entries.firstOrNull { it.name == name } }
                ?: TimeoutAction.ASK,
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
                ?: ThemeMode.DARK,
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            savedTvHost = prefs[Keys.SAVED_TV_HOST] ?: "",
            savedTvPort = prefs[Keys.SAVED_TV_PORT] ?: 8765,
            savedTvPin = prefs[Keys.SAVED_TV_PIN] ?: "",
            savedTvName = prefs[Keys.SAVED_TV_NAME] ?: "",
            lastGoodServers = SourceProvider.entries.mapNotNull { src ->
                prefs[Keys.lastGoodServer(src)]?.let { src.name to it }
            }.toMap(),
            preferredServers = SourceProvider.entries.mapNotNull { src ->
                prefs[Keys.preferredServer(src)]?.let { src.name to it }
            }.toMap()
        )
    }

    suspend fun setLastGoodServer(source: SourceProvider, serverLabel: String) {
        context.dataStore.edit { it[Keys.lastGoodServer(source)] = serverLabel }
    }

    /** Sets the server to try first for [source]; null goes back to automatic. */
    suspend fun setPreferredServer(source: SourceProvider, serverLabel: String?) {
        context.dataStore.edit {
            if (serverLabel == null) it.remove(Keys.preferredServer(source))
            else it[Keys.preferredServer(source)] = serverLabel
        }
    }

    suspend fun setTimeoutAction(action: TimeoutAction) {
        context.dataStore.edit { it[Keys.TIMEOUT_ACTION] = action.name }
    }

    suspend fun savePairedTv(host: String, port: Int, pin: String, name: String) {
        context.dataStore.edit {
            it[Keys.SAVED_TV_HOST] = host
            it[Keys.SAVED_TV_PORT] = port
            it[Keys.SAVED_TV_PIN] = pin
            it[Keys.SAVED_TV_NAME] = name
        }
    }

    suspend fun clearPairedTv() {
        context.dataStore.edit {
            it.remove(Keys.SAVED_TV_HOST)
            it.remove(Keys.SAVED_TV_PORT)
            it.remove(Keys.SAVED_TV_PIN)
            it.remove(Keys.SAVED_TV_NAME)
        }
    }

    suspend fun setPipEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PIP_ENABLED] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun setStreamTimeoutSeconds(seconds: Int) {
        context.dataStore.edit { it[Keys.STREAM_TIMEOUT_SECONDS] = seconds }
    }

    suspend fun setSource(provider: SourceProvider) {
        context.dataStore.edit { it[Keys.SELECTED_SOURCE] = provider.name }
    }

    suspend fun setDefaultQuality(height: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_QUALITY] = height }
    }

    suspend fun setDefaultSubtitleLang(lang: String) {
        context.dataStore.edit { it[Keys.DEFAULT_SUBTITLE_LANG] = lang }
    }
}
