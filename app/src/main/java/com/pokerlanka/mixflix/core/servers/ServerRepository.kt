package com.pokerlanka.mixflix.core.servers

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.pokerlanka.mixflix.core.network.NetworkModule
import com.pokerlanka.mixflix.core.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException

/**
 * The server list and what each server did on this device.
 *
 * The list starts as the copy in the app's assets, or the copy last downloaded from GitHub
 * when that one is as new or newer. [refresh] downloads it again at most every few hours.
 */
class ServerRepository(private val context: Context) {

    private val cacheFile = File(context.filesDir, "servers.json")
    private val statsFile = File(context.filesDir, "server_stats.json")
    private val prefs = context.getSharedPreferences("servers", Context.MODE_PRIVATE)
    private val statsLock = Mutex()

    private val _list = MutableStateFlow(loadInitialList())
    val list: StateFlow<ServerList> = _list.asStateFlow()

    private val _stats = MutableStateFlow(loadStats())
    val stats: StateFlow<Map<String, ServerStats>> = _stats.asStateFlow()

    private fun loadInitialList(): ServerList {
        val bundled = runCatching {
            context.assets.open(ASSET_NAME).bufferedReader().use { it.readText() }
        }.getOrNull()?.let(ServerList::parse)
            ?: error("The app's servers.json is missing or broken")
        val cached = runCatching { cacheFile.readText() }.getOrNull()?.let(ServerList::parse)
        return if (cached != null && cached.version >= bundled.version) cached else bundled
    }

    /** Downloads the list from GitHub unless it was checked in the last few hours, or [force]. */
    suspend fun refresh(force: Boolean = false) = withContext(Dispatchers.IO) {
        val last = prefs.getLong(KEY_LAST_CHECK, 0L)
        if (!force && System.currentTimeMillis() - last < CHECK_EVERY_MS) return@withContext
        try {
            val request = Request.Builder().url(REMOTE_URL).build()
            val text = NetworkModule.okHttpClient.newCall(request).execute().use { r ->
                if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                r.body?.string().orEmpty()
            }
            prefs.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
            val remote = ServerList.parse(text)
            when {
                remote == null -> AppLog.w("The server list on GitHub is not usable; keeping version ${_list.value.version}")
                remote.version < _list.value.version ->
                    AppLog.i("The server list on GitHub (version ${remote.version}) is older than ours (${_list.value.version})")
                else -> {
                    cacheFile.writeText(text)
                    if (remote != _list.value) AppLog.i("Server list updated to version ${remote.version}: ${remote.servers.size} servers")
                    _list.value = remote
                }
            }
        } catch (e: IOException) {
            AppLog.w("Could not download the server list", e)
        }
    }

    suspend fun recordSuccess(serverId: String, ms: Long) =
        updateStats(serverId) { it.afterSuccess(ms, System.currentTimeMillis()) }

    suspend fun recordFailure(serverId: String) =
        updateStats(serverId) { it.afterFailure(System.currentTimeMillis()) }

    /** How fast the server's video downloaded in the server test, in kilobits a second. */
    suspend fun recordSpeed(serverId: String, kbps: Long) =
        updateStats(serverId) { it.afterSpeed(kbps) }

    suspend fun clearStats() = statsLock.withLock {
        _stats.value = emptyMap()
        withContext(Dispatchers.IO) { statsFile.delete() }
    }

    private suspend fun updateStats(serverId: String, change: (ServerStats) -> ServerStats) = statsLock.withLock {
        _stats.update { it + (serverId to change(it[serverId] ?: ServerStats())) }
        val snapshot = _stats.value
        withContext(Dispatchers.IO) {
            runCatching { statsFile.writeText(Gson().toJson(snapshot)) }
                .onFailure { AppLog.w("Could not save server statistics", it) }
        }
    }

    private fun loadStats(): Map<String, ServerStats> = runCatching {
        val type = object : TypeToken<Map<String, ServerStats>>() {}.type
        Gson().fromJson<Map<String, ServerStats>>(statsFile.readText(), type).orEmpty()
    }.getOrDefault(emptyMap())

    companion object {
        private const val ASSET_NAME = "servers.json"

        /** The same file as the app's assets copy, on the main branch. Edit it there to change every installed app. */
        const val REMOTE_URL = "https://raw.githubusercontent.com/GayanChinthaka/MixFlix/main/app/src/main/assets/servers.json"

        private const val KEY_LAST_CHECK = "last_check"
        private const val CHECK_EVERY_MS = 6 * 60 * 60 * 1000L
    }
}
