package com.pokerlanka.mixflix.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Tells a dead server apart from a dead internet connection. */
object ConnectivityCheck {

    /**
     * WebView errors that a missing or broken connection also gives. Any one of them can
     * also mean the server alone is down, so check [isOnline] before blaming either.
     */
    private val NETWORK_ERRORS = listOf(
        "ERR_INTERNET_DISCONNECTED",
        "ERR_NAME_NOT_RESOLVED",
        "ERR_NAME_RESOLUTION_FAILED",
        "ERR_ADDRESS_UNREACHABLE",
        "ERR_NETWORK_CHANGED",
        "ERR_CONNECTION_TIMED_OUT",
        "ERR_TIMED_OUT",
        "ERR_CONNECTION_RESET",
        "ERR_CONNECTION_CLOSED",
        "ERR_CONNECTION_FAILED",
        "ERR_PROXY_CONNECTION_FAILED"
    )

    /** The address Android itself uses to check that a network reaches the internet. */
    private const val PROBE_URL = "https://connectivitycheck.gstatic.com/generate_204"

    // Not the shared client: its ad-block interceptor answers some addresses with a fake 204.
    private val probeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .callTimeout(6, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    fun isNetworkError(reason: String): Boolean = NETWORK_ERRORS.any { reason.contains(it) }

    /**
     * True when the device can reach the internet now. Asks a real server, because a network
     * can be marked as working while its name lookups fail.
     */
    suspend fun isOnline(context: Context): Boolean = withContext(Dispatchers.IO) {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            return@withContext false
        }
        runCatching {
            probeClient.newCall(Request.Builder().url(PROBE_URL).build()).execute().use { it.code == 204 }
        }.getOrDefault(false)
    }
}
