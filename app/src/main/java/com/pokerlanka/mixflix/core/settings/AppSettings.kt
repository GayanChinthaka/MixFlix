package com.pokerlanka.mixflix.core.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pokerlanka.mixflix.core.adblock.AdBlockEngine
import com.pokerlanka.mixflix.core.player.TimeoutAction
import com.pokerlanka.mixflix.core.servers.ServerMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "mixflix_settings")

/** Light or dark look. Android TV and the video player always stay dark. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class UserSettings(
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
    /** The saved TV's own id, to find it when its address changes. Empty for a TV app before 5.3. */
    val savedTvId: String = "",
    /** How the player orders servers. */
    val serverMode: ServerMode = ServerMode.BEST,
    /** The server the viewer chose to play first, used when [serverMode] is [ServerMode.MANUAL]. */
    val manualServerId: String? = null
)

class AppSettingsRepository(private val context: Context) {

    private object Keys {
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
        val SAVED_TV_ID = stringPreferencesKey("saved_tv_id")
        val SERVER_MODE = stringPreferencesKey("server_mode")
        val MANUAL_SERVER = stringPreferencesKey("manual_server")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        AdBlockEngine.isEnabled = true
        UserSettings(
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
            savedTvId = prefs[Keys.SAVED_TV_ID] ?: "",
            serverMode = prefs[Keys.SERVER_MODE]
                ?.let { name -> ServerMode.entries.firstOrNull { it.name == name } }
                ?: ServerMode.BEST,
            manualServerId = prefs[Keys.MANUAL_SERVER]
        )
    }

    suspend fun setServerMode(mode: ServerMode) {
        context.dataStore.edit { it[Keys.SERVER_MODE] = mode.name }
    }

    /** Plays [serverId] first from now on: sets it and switches to [ServerMode.MANUAL]. */
    suspend fun chooseServer(serverId: String) {
        context.dataStore.edit {
            it[Keys.MANUAL_SERVER] = serverId
            it[Keys.SERVER_MODE] = ServerMode.MANUAL.name
        }
    }

    suspend fun setTimeoutAction(action: TimeoutAction) {
        context.dataStore.edit { it[Keys.TIMEOUT_ACTION] = action.name }
    }

    suspend fun savePairedTv(host: String, port: Int, pin: String, name: String, tvId: String?) {
        context.dataStore.edit {
            it[Keys.SAVED_TV_HOST] = host
            it[Keys.SAVED_TV_PORT] = port
            it[Keys.SAVED_TV_PIN] = pin
            it[Keys.SAVED_TV_NAME] = name
            if (tvId.isNullOrBlank()) it.remove(Keys.SAVED_TV_ID) else it[Keys.SAVED_TV_ID] = tvId
        }
    }

    suspend fun clearPairedTv() {
        context.dataStore.edit {
            it.remove(Keys.SAVED_TV_HOST)
            it.remove(Keys.SAVED_TV_PORT)
            it.remove(Keys.SAVED_TV_PIN)
            it.remove(Keys.SAVED_TV_NAME)
            it.remove(Keys.SAVED_TV_ID)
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

    suspend fun setDefaultQuality(height: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_QUALITY] = height }
    }

    suspend fun setDefaultSubtitleLang(lang: String) {
        context.dataStore.edit { it[Keys.DEFAULT_SUBTITLE_LANG] = lang }
    }
}
