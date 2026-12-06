package com.pokerlanka.mixflix.core.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.pokerlanka.mixflix.core.adblock.AdBlockEngine
import com.pokerlanka.mixflix.core.model.CustomSiteConfig
import com.pokerlanka.mixflix.core.model.SourceProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "mixflix_settings")

data class UserSettings(
    val selectedSource: SourceProvider = SourceProvider.FILMPIRE,
    val activeCustomSiteId: String? = null,
    val customSites: List<CustomSiteConfig> = emptyList(),
    val defaultQuality: Int = 0, // 0 = Auto, 1080, 720, 480
    val defaultSubtitleLang: String = "si", // "si", "en", "off"
    val pipEnabled: Boolean = false,
    val streamTimeoutSeconds: Int = 15,
    val savedTvHost: String = "",
    val savedTvPort: Int = 8765,
    val savedTvPin: String = "",
    val savedTvName: String = "",
    /** Label of the last server that gave a stream, per source name. Tried first next time. */
    val lastGoodServers: Map<String, String> = emptyMap()
) {
    val activeCustomSite: CustomSiteConfig?
        get() = customSites.firstOrNull { it.id == activeCustomSiteId } ?: customSites.firstOrNull()
}

class AppSettingsRepository(private val context: Context) {

    private val gson = Gson()

    private object Keys {
        val SELECTED_SOURCE = stringPreferencesKey("selected_source")
        val ACTIVE_CUSTOM_SITE_ID = stringPreferencesKey("active_custom_site_id")
        val CUSTOM_SITES_JSON = stringPreferencesKey("custom_sites_json")
        val DEFAULT_QUALITY = intPreferencesKey("default_quality")
        val DEFAULT_SUBTITLE_LANG = stringPreferencesKey("default_subtitle_lang")
        val PIP_ENABLED = booleanPreferencesKey("pip_enabled")
        val STREAM_TIMEOUT_SECONDS = intPreferencesKey("stream_timeout_seconds")
        val SAVED_TV_HOST = stringPreferencesKey("saved_tv_host")
        val SAVED_TV_PORT = intPreferencesKey("saved_tv_port")
        val SAVED_TV_PIN = stringPreferencesKey("saved_tv_pin")
        val SAVED_TV_NAME = stringPreferencesKey("saved_tv_name")
        fun lastGoodServer(source: SourceProvider) = stringPreferencesKey("last_good_server_${source.name}")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        AdBlockEngine.isEnabled = true
        val sourceName = prefs[Keys.SELECTED_SOURCE] ?: SourceProvider.FILMPIRE.name
        val source = runCatching { SourceProvider.valueOf(sourceName) }.getOrDefault(SourceProvider.FILMPIRE)
        val customJson = prefs[Keys.CUSTOM_SITES_JSON] ?: "[]"
        val listType = object : TypeToken<List<CustomSiteConfig>>() {}.type
        val customSites: List<CustomSiteConfig> = runCatching {
            gson.fromJson<List<CustomSiteConfig>>(customJson, listType) ?: emptyList()
        }.getOrDefault(emptyList())

        UserSettings(
            selectedSource = source,
            activeCustomSiteId = prefs[Keys.ACTIVE_CUSTOM_SITE_ID],
            customSites = customSites,
            defaultQuality = prefs[Keys.DEFAULT_QUALITY] ?: 0,
            defaultSubtitleLang = prefs[Keys.DEFAULT_SUBTITLE_LANG] ?: "si",
            pipEnabled = prefs[Keys.PIP_ENABLED] ?: false,
            streamTimeoutSeconds = prefs[Keys.STREAM_TIMEOUT_SECONDS] ?: 15,
            savedTvHost = prefs[Keys.SAVED_TV_HOST] ?: "",
            savedTvPort = prefs[Keys.SAVED_TV_PORT] ?: 8765,
            savedTvPin = prefs[Keys.SAVED_TV_PIN] ?: "",
            savedTvName = prefs[Keys.SAVED_TV_NAME] ?: "",
            lastGoodServers = SourceProvider.entries.mapNotNull { src ->
                prefs[Keys.lastGoodServer(src)]?.let { src.name to it }
            }.toMap()
        )
    }

    suspend fun setLastGoodServer(source: SourceProvider, serverLabel: String) {
        context.dataStore.edit { it[Keys.lastGoodServer(source)] = serverLabel }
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

    suspend fun addCustomSite(name: String, rawUrl: String) {
        val normalized = normalizeUrl(rawUrl)
        if (normalized.isBlank()) return
        val newSite = CustomSiteConfig(
            id = UUID.randomUUID().toString(),
            name = name.ifBlank { normalized.removePrefix("https://").removePrefix("http://").substringBefore("/") },
            baseUrl = normalized
        )
        context.dataStore.edit { prefs ->
            val current = parseSites(prefs[Keys.CUSTOM_SITES_JSON])
            val updated = current + newSite
            prefs[Keys.CUSTOM_SITES_JSON] = gson.toJson(updated)
            prefs[Keys.ACTIVE_CUSTOM_SITE_ID] = newSite.id
            prefs[Keys.SELECTED_SOURCE] = SourceProvider.CUSTOM.name
        }
    }

    suspend fun selectCustomSite(id: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ACTIVE_CUSTOM_SITE_ID] = id
            prefs[Keys.SELECTED_SOURCE] = SourceProvider.CUSTOM.name
        }
    }

    suspend fun removeCustomSite(id: String) {
        context.dataStore.edit { prefs ->
            val current = parseSites(prefs[Keys.CUSTOM_SITES_JSON]).filterNot { it.id == id }
            prefs[Keys.CUSTOM_SITES_JSON] = gson.toJson(current)
            if (prefs[Keys.ACTIVE_CUSTOM_SITE_ID] == id) {
                prefs[Keys.ACTIVE_CUSTOM_SITE_ID] = current.firstOrNull()?.id ?: ""
                if (current.isEmpty() && prefs[Keys.SELECTED_SOURCE] == SourceProvider.CUSTOM.name) {
                    prefs[Keys.SELECTED_SOURCE] = SourceProvider.FILMPIRE.name
                }
            }
        }
    }

    private fun parseSites(json: String?): List<CustomSiteConfig> {
        if (json.isNullOrBlank()) return emptyList()
        val listType = object : TypeToken<List<CustomSiteConfig>>() {}.type
        return runCatching { gson.fromJson<List<CustomSiteConfig>>(json, listType) ?: emptyList() }
            .getOrDefault(emptyList())
    }

    private fun normalizeUrl(url: String): String {
        val trimmed = url.trim().trimEnd('/')
        if (trimmed.isBlank()) return ""
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }
}
