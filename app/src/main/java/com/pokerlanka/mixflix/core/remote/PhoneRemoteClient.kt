package com.pokerlanka.mixflix.core.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.google.gson.Gson
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.network.NetworkModule
import com.pokerlanka.mixflix.core.util.AppLog
import com.pokerlanka.mixflix.core.util.ErrorMessages
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** A TV this phone paired with, as saved in the settings. [tvId] is null for a TV app before 5.3. */
data class SavedTv(val host: String, val port: Int, val pin: String, val name: String, val tvId: String?)

/** How the phone stands with the TV it saved. */
enum class TvLinkState {
    /** No TV is saved. */
    NONE,
    CONNECTING,
    CONNECTED,

    /** Not found on this Wi-Fi now; the phone keeps trying while the app is open. */
    UNREACHABLE,

    /** The TV refused the saved PIN (its app was reinstalled or its data cleared): pair again. */
    PIN_REJECTED
}

/**
 * Runs on Phone: discovers MixFlix TVs on the local Wi-Fi, pairs with a PIN, and sends
 * PLAY_MEDIA commands so the TV loads video directly.
 *
 * Once a TV is saved ([setSavedTv]), the phone stays connected to it while the app is open:
 * it tries again after the TV app restarts, the Wi-Fi drops or the app comes back to the
 * front, waiting longer after each failed try (up to a minute). When the TV is not at its
 * saved address, it is looked for on the Wi-Fi by its id, as a router can give it a new one.
 */
class PhoneRemoteClient(private val context: Context) {

    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var nsdManager: NsdManager? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    @Volatile
    private var webSocket: WebSocket? = null

    /** Pings the TV so a dropped Wi-Fi connection is noticed within about 30 seconds. */
    private val webSocketClient by lazy {
        NetworkModule.okHttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT_S, TimeUnit.SECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .build()
    }

    private val _discoveredTvs = MutableStateFlow<List<DiscoveredTv>>(emptyList())
    val discoveredTvs: StateFlow<List<DiscoveredTv>> = _discoveredTvs.asStateFlow()

    private val _pairedTvName = MutableStateFlow<String?>(null)
    /** The connected TV's name, or null while no TV is connected. */
    val pairedTvName: StateFlow<String?> = _pairedTvName.asStateFlow()

    private val _connectionError = MutableStateFlow<String?>(null)
    val connectionError: StateFlow<String?> = _connectionError.asStateFlow()

    private val _tvNowPlaying = MutableStateFlow<String?>(null)
    val tvNowPlaying: StateFlow<String?> = _tvNowPlaying.asStateFlow()

    private val _tvNotices = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** Messages from the TV to show here, such as why it stopped a video. */
    val tvNotices: SharedFlow<String> = _tvNotices.asSharedFlow()

    private val _linkState = MutableStateFlow(TvLinkState.NONE)
    val linkState: StateFlow<TvLinkState> = _linkState.asStateFlow()

    /** Each time a TV accepts the PIN: where it is now, to save. */
    private val _paired = MutableSharedFlow<SavedTv>(extraBufferCapacity = 4)
    val paired: SharedFlow<SavedTv> = _paired.asSharedFlow()

    /** The TV's answer after [sendGoogleSignIn]. */
    private val _signInResults = MutableSharedFlow<RemoteSignInResult>(extraBufferCapacity = 4)
    val signInResults: SharedFlow<RemoteSignInResult> = _signInResults.asSharedFlow()

    // ---- Staying connected to the saved TV --------------------------------------------------

    @Volatile
    private var savedTv: SavedTv? = null

    @Volatile
    private var inForeground = true

    /** The saved TV refused its PIN: no more tries until it is paired again. */
    @Volatile
    private var rejectedTv: SavedTv? = null

    /** The error shown came from the loop (the saved PIN was refused), not from a pairing. */
    @Volatile
    private var errorFromLoop = false

    /** Wakes the reconnect loop: a new saved TV, the app in front, a new network, a lost connection. */
    private val wake = Channel<Unit>(Channel.CONFLATED)

    /** One connection attempt at a time, from the loop or from pairing. */
    private val attemptLock = Mutex()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            wake.trySend(Unit)
        }
    }

    init {
        runCatching {
            context.getSystemService(ConnectivityManager::class.java)?.registerDefaultNetworkCallback(networkCallback)
        }.onFailure { AppLog.w("Could not watch for network changes", it) }
        scope.launch { keepConnected() }
    }

    /** The TV to stay connected to, from the settings; null when none is saved. */
    fun setSavedTv(tv: SavedTv?) {
        if (tv == savedTv) return
        savedTv = tv
        if (tv == null) {
            rejectedTv = null
            disconnect()
            _linkState.value = TvLinkState.NONE
        } else if (_linkState.value == TvLinkState.NONE) {
            _linkState.value = TvLinkState.CONNECTING
        }
        wake.trySend(Unit)
    }

    /** The app came to the front or went to the back. Tries are made only in front. */
    fun setForeground(foreground: Boolean) {
        inForeground = foreground
        if (foreground) wake.trySend(Unit)
    }

    /** Tries the saved TV again now, also after it refused the PIN. */
    fun retryNow() {
        rejectedTv = null
        wake.trySend(Unit)
    }

    private fun isConnected(): Boolean = webSocket != null && !_pairedTvName.value.isNullOrBlank()

    private suspend fun keepConnected() {
        var waitMs = FIRST_RETRY_MS
        while (scope.isActive) {
            val tv = savedTv
            if (tv == null || !inForeground || tv == rejectedTv || isConnected()) {
                wake.receive()
                continue
            }
            if (_linkState.value != TvLinkState.UNREACHABLE) _linkState.value = TvLinkState.CONNECTING
            var outcome = attemptLock.withLock {
                if (isConnected()) Outcome.CONNECTED else attempt(tv.host, tv.port, tv.pin, manual = false)
            }
            if (outcome == Outcome.UNREACHABLE) {
                // The router may have given the TV a new address: look for it on the Wi-Fi.
                val found = findTv(tv)
                if (found != null && found.host != tv.host) {
                    AppLog.i("${tv.name} is now at ${found.host}")
                    outcome = attemptLock.withLock { attempt(found.host, found.port, tv.pin, manual = false) }
                    // Found by name only (a TV app before 5.3): another TV of the same model
                    // may have answered, so a refused PIN does not mean this TV changed its PIN.
                    if (outcome == Outcome.REJECTED && found.tvId == null) outcome = Outcome.UNREACHABLE
                }
            }
            if (savedTv != tv) continue
            when (outcome) {
                Outcome.CONNECTED -> {
                    waitMs = FIRST_RETRY_MS
                    _linkState.value = TvLinkState.CONNECTED
                    if (errorFromLoop) {
                        errorFromLoop = false
                        _connectionError.value = null
                    }
                }
                Outcome.REJECTED -> {
                    AppLog.w("${tv.name} refused the saved PIN; it must be paired again")
                    rejectedTv = tv
                    _linkState.value = TvLinkState.PIN_REJECTED
                    _connectionError.value = context.getString(R.string.tv_pin_changed, tv.name)
                    errorFromLoop = true
                }
                Outcome.UNREACHABLE -> {
                    _linkState.value = TvLinkState.UNREACHABLE
                    val woken = withTimeoutOrNull(waitMs) { wake.receive() } != null
                    waitMs = if (woken) FIRST_RETRY_MS else (waitMs * 2).coerceAtMost(MAX_RETRY_MS)
                }
            }
        }
    }

    private enum class Outcome { CONNECTED, REJECTED, UNREACHABLE }

    /**
     * Opens a connection to the TV at [host] and sends the PIN. Returns once the TV answers,
     * the connection fails, or [ATTEMPT_TIMEOUT_MS] passes. [manual] is a pairing the viewer
     * started: only that shows its errors.
     */
    private suspend fun attempt(host: String, port: Int, pin: String, manual: Boolean): Outcome {
        disconnect()
        if (manual) {
            _connectionError.value = null
            errorFromLoop = false
        }
        val outcome = CompletableDeferred<Outcome>()
        val req = Request.Builder().url("ws://$host:$port/ws").build()
        val ws = webSocketClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                val pairCmd = RemoteCommand(
                    action = "PAIR",
                    pin = pin.trim(),
                    deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
                )
                ws.send(gson.toJson(pairCmd))
            }

            override fun onMessage(ws: WebSocket, text: String) {
                if (webSocket !== ws) return
                val resp = runCatching { gson.fromJson(text, RemoteResponse::class.java) }.getOrNull() ?: return
                when (resp.type) {
                    "PAIR_OK" -> {
                        val name = resp.tvName ?: host
                        tvAddress = host
                        _pairedTvName.value = name
                        // A pairing the viewer started clears its own error; a reconnect leaves
                        // the error of a pairing that just failed on screen.
                        if (manual) _connectionError.value = null
                        _linkState.value = TvLinkState.CONNECTED
                        rejectedTv = null
                        _paired.tryEmit(SavedTv(host, port, pin.trim(), name, resp.tvId))
                        outcome.complete(Outcome.CONNECTED)
                    }
                    "PAIR_FAIL" -> {
                        _pairedTvName.value = null
                        if (manual) _connectionError.value = resp.message ?: context.getString(R.string.pair_invalid_pin)
                        outcome.complete(Outcome.REJECTED)
                        ws.close(1000, "Pair failed")
                    }
                    "STATUS" -> {
                        _tvNowPlaying.value = resp.playingTitle
                        resp.message?.takeIf { it.isNotBlank() }?.let { _tvNotices.tryEmit(it.take(300)) }
                    }
                    "SIGN_IN_RESULT" -> {
                        _signInResults.tryEmit(RemoteSignInResult(resp.success, resp.message.orEmpty()))
                    }
                }
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                outcome.complete(Outcome.UNREACHABLE)
                // A late failure of an older connection must not clear the one in use.
                if (webSocket !== ws) return
                AppLog.w("TV connection to $host:$port failed", t)
                if (manual) _connectionError.value = context.getString(ErrorMessages.from(t))
                lost()
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                outcome.complete(Outcome.UNREACHABLE)
                if (webSocket !== ws) return
                AppLog.i("TV connection to $host:$port closed ($code $reason)")
                lost()
            }
        })
        webSocket = ws
        val result = withTimeoutOrNull(ATTEMPT_TIMEOUT_MS) { outcome.await() }
        if (result == null && webSocket === ws) {
            AppLog.w("No answer from the TV at $host:$port within ${ATTEMPT_TIMEOUT_MS / 1000}s")
            if (manual) _connectionError.value = context.getString(R.string.tv_no_answer)
            disconnect()
        }
        return result ?: Outcome.UNREACHABLE
    }

    /** The connection in use ended: the loop tries again. */
    private fun lost() {
        webSocket = null
        _pairedTvName.value = null
        _tvNowPlaying.value = null
        if (savedTv != null && _linkState.value == TvLinkState.CONNECTED) _linkState.value = TvLinkState.CONNECTING
        wake.trySend(Unit)
    }

    /**
     * Pairs with the TV at [host] with the PIN the viewer typed or scanned. On success the
     * TV comes through [paired] to be saved, however long the TV took to answer.
     */
    fun pair(host: String, port: Int = TvRemoteServer.DEFAULT_PORT, pin: String) {
        scope.launch {
            attemptLock.withLock { attempt(host, port, pin, manual = true) }
            // Back to the saved TV if this one refused.
            wake.trySend(Unit)
        }
    }

    /** Looks on the Wi-Fi for [tv] for a few seconds: by its id, or by its name for an older TV app. */
    private suspend fun findTv(tv: SavedTv): DiscoveredTv? = withTimeoutOrNull(FIND_TIMEOUT_MS) {
        suspendCancellableCoroutine { cont ->
            val manager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
            if (manager == null) {
                cont.resume(null)
                return@suspendCancellableCoroutine
            }
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {}
                override fun onServiceFound(service: NsdServiceInfo) {
                    if (!service.serviceType.contains("moviepire")) return
                    resolve(manager, service) { found ->
                        val matches = if (found.tvId != null && tv.tvId != null) found.tvId == tv.tvId else found.name == tv.name
                        if (matches && cont.isActive) cont.resume(found)
                    }
                }
                override fun onServiceLost(service: NsdServiceInfo) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    AppLog.w("Could not look for the TV on the Wi-Fi (NSD error $errorCode)")
                    if (cont.isActive) cont.resume(null)
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            }
            runCatching { manager.discoverServices(TvRemoteServer.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
                .onFailure { if (cont.isActive) cont.resume(null) }
            cont.invokeOnCancellation { runCatching { manager.stopServiceDiscovery(listener) } }
        }
    }

    /** Resolves [service] to an address, its name and, from a TV app 5.3 or later, its id. */
    private fun resolve(manager: NsdManager, service: NsdServiceInfo, onResolved: (DiscoveredTv) -> Unit) {
        @Suppress("DEPRECATION")
        manager.resolveService(service, object : NsdManager.ResolveListener {
            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                AppLog.w("Could not resolve TV ${serviceInfo.serviceName} (NSD error $errorCode)")
            }

            override fun onServiceResolved(resolved: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                val host = resolved.host?.hostAddress ?: return
                val tvId = resolved.attributes[TvRemoteServer.TXT_ID]?.let { String(it, Charsets.UTF_8) }?.takeIf { it.isNotBlank() }
                onResolved(
                    DiscoveredTv(
                        deviceId = tvId ?: "$host:${resolved.port}",
                        name = resolved.serviceName.removePrefix(TvRemoteServer.SERVICE_NAME_PREFIX),
                        host = host,
                        port = resolved.port,
                        tvId = tvId
                    )
                )
            }
        })
    }

    // ---- Finding TVs for the Connect device screen -------------------------------------------

    fun startDiscovery() {
        stopDiscovery()
        runCatching {
            val manager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
            nsdManager = manager
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {}
                override fun onServiceFound(service: NsdServiceInfo) {
                    if (!service.serviceType.contains("moviepire")) return
                    resolve(manager, service) { tv ->
                        val current = _discoveredTvs.value
                        if (current.none { it.deviceId == tv.deviceId }) _discoveredTvs.value = current + tv
                    }
                }

                override fun onServiceLost(service: NsdServiceInfo) {
                    val cleanName = service.serviceName.removePrefix(TvRemoteServer.SERVICE_NAME_PREFIX)
                    _discoveredTvs.value = _discoveredTvs.value.filterNot { it.name == cleanName }
                }

                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    AppLog.w("TV discovery could not start (NSD error $errorCode)")
                    _connectionError.value = context.getString(R.string.tv_discovery_failed, errorCode)
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            }
            discoveryListener = listener
            manager.discoverServices(TvRemoteServer.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    fun stopDiscovery() {
        runCatching {
            discoveryListener?.let { nsdManager?.stopServiceDiscovery(it) }
        }
        discoveryListener = null
    }

    /** The address of the TV this phone connects to. */
    @Volatile
    private var tvAddress: String? = null

    /** The paired TV's address on the Wi-Fi, or null when no TV is paired now. */
    val pairedTvHost: String?
        get() = tvAddress.takeIf { webSocket != null && !_pairedTvName.value.isNullOrBlank() }

    fun sendPlayToTv(req: PlayOnTvRequest): Boolean {
        val ws = webSocket ?: return false
        val cmd = RemoteCommand(
            action = "PLAY_MEDIA",
            mediaId = req.mediaId,
            mediaType = req.mediaType.apiPath,
            title = req.title,
            season = req.season,
            episode = req.episode,
            positionMs = req.positionMs,
            streamUrl = req.streamUrl,
            streamHeadersJson = if (req.streamHeaders.isNotEmpty()) gson.toJson(req.streamHeaders) else null,
            profileId = req.profileId,
            subtitles = req.subtitles.takeIf { it.isNotEmpty() }
                ?.map { RemoteSubtitle(url = it.url, label = it.label, language = it.language) },
            posterUrl = req.posterUrl,
            backdropUrl = req.backdropUrl
        )
        return ws.send(gson.toJson(cmd))
    }

    /**
     * Sends a Google ID token to the paired TV, which signs in with it to sync. The token goes
     * over the home Wi-Fi to the TV the viewer paired with its PIN, and expires within an hour.
     */
    fun sendGoogleSignIn(idToken: String): Boolean {
        val ws = webSocket ?: return false
        return ws.send(gson.toJson(RemoteCommand(action = "GOOGLE_SIGN_IN", idToken = idToken)))
    }

    fun sendControl(controlType: String): Boolean {
        val ws = webSocket ?: return false
        return ws.send(gson.toJson(RemoteCommand(action = "CONTROL", controlType = controlType)))
    }

    /** Closes the connection in use. The saved TV, if any, is tried again by the loop. */
    fun disconnect() {
        val ws = webSocket
        webSocket = null
        runCatching { ws?.close(1000, "Disconnected") }
        _pairedTvName.value = null
        _tvNowPlaying.value = null
    }

    /** Stops for good: the app is closing. */
    fun release() {
        runCatching { context.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(networkCallback) }
        stopDiscovery()
        disconnect()
        scope.cancel()
    }

    private companion object {
        const val CONNECT_TIMEOUT_S = 5L
        const val ATTEMPT_TIMEOUT_MS = 8_000L
        const val FIND_TIMEOUT_MS = 6_000L
        const val FIRST_RETRY_MS = 3_000L
        const val MAX_RETRY_MS = 60_000L
    }
}
