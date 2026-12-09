package com.pokerlanka.mixflix.core.remote

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.google.gson.Gson
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.network.NetworkModule
import com.pokerlanka.mixflix.core.util.AppLog
import com.pokerlanka.mixflix.core.util.ErrorMessages
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

/**
 * Runs on Phone: discovers Moviepire TV instances on the local Wi-Fi,
 * pairs with a PIN, and sends PLAY_MEDIA commands so the TV loads video directly.
 */
class PhoneRemoteClient(private val context: Context) {

    private val gson = Gson()
    private var nsdManager: NsdManager? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var webSocket: WebSocket? = null

    /** Pings the TV so a dropped Wi-Fi connection is noticed within about 30 seconds. */
    private val webSocketClient by lazy {
        NetworkModule.okHttpClient.newBuilder()
            .pingInterval(15, TimeUnit.SECONDS)
            .build()
    }

    private val _discoveredTvs = MutableStateFlow<List<DiscoveredTv>>(emptyList())
    val discoveredTvs: StateFlow<List<DiscoveredTv>> = _discoveredTvs.asStateFlow()

    private val _pairedTvName = MutableStateFlow<String?>(null)
    val pairedTvName: StateFlow<String?> = _pairedTvName.asStateFlow()

    private val _connectionError = MutableStateFlow<String?>(null)
    val connectionError: StateFlow<String?> = _connectionError.asStateFlow()

    private val _tvNowPlaying = MutableStateFlow<String?>(null)
    val tvNowPlaying: StateFlow<String?> = _tvNowPlaying.asStateFlow()

    /** The TV's answer after [sendGoogleSignIn]. */
    private val _signInResults = MutableSharedFlow<RemoteSignInResult>(extraBufferCapacity = 4)
    val signInResults: SharedFlow<RemoteSignInResult> = _signInResults.asSharedFlow()

    fun startDiscovery() {
        stopDiscovery()
        runCatching {
            val manager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
            nsdManager = manager
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {}
                override fun onServiceFound(service: NsdServiceInfo) {
                    if (service.serviceType.contains("moviepire")) {
                        @Suppress("DEPRECATION")
                        manager.resolveService(service, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                                AppLog.w("Could not resolve TV ${serviceInfo.serviceName} (NSD error $errorCode)")
                            }
                            override fun onServiceResolved(resolved: NsdServiceInfo) {
                                @Suppress("DEPRECATION")
                                val host = resolved.host?.hostAddress ?: return
                                val tv = DiscoveredTv(
                                    deviceId = "$host:${resolved.port}",
                                    name = resolved.serviceName.removePrefix("MoviepireTV-"),
                                    host = host,
                                    port = resolved.port
                                )
                                val current = _discoveredTvs.value.toMutableList()
                                if (current.none { it.deviceId == tv.deviceId }) {
                                    current.add(tv)
                                    _discoveredTvs.value = current
                                }
                            }
                        })
                    }
                }

                override fun onServiceLost(service: NsdServiceInfo) {
                    val cleanName = service.serviceName.removePrefix("MoviepireTV-")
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

    fun connectAndPair(host: String, port: Int = TvRemoteServer.DEFAULT_PORT, pin: String) {
        disconnect()
        tvAddress = host
        _connectionError.value = null
        val req = Request.Builder().url("ws://$host:$port/ws").build()
        webSocket = webSocketClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                val pairCmd = RemoteCommand(
                    action = "PAIR",
                    pin = pin.trim(),
                    deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
                )
                ws.send(gson.toJson(pairCmd))
            }

            override fun onMessage(ws: WebSocket, text: String) {
                val resp = runCatching { gson.fromJson(text, RemoteResponse::class.java) }.getOrNull() ?: return
                when (resp.type) {
                    "PAIR_OK" -> {
                        _pairedTvName.value = resp.tvName ?: host
                        _connectionError.value = null
                    }
                    "PAIR_FAIL" -> {
                        _pairedTvName.value = null
                        _connectionError.value = resp.message ?: "Invalid PIN"
                        ws.close(1000, "Pair failed")
                    }
                    "STATUS" -> {
                        _tvNowPlaying.value = resp.playingTitle
                    }
                    "SIGN_IN_RESULT" -> {
                        _signInResults.tryEmit(RemoteSignInResult(resp.success, resp.message.orEmpty()))
                    }
                }
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                if (webSocket === ws) webSocket = null
                _pairedTvName.value = null
                AppLog.w("TV connection to $host:$port failed", t)
                _connectionError.value = context.getString(ErrorMessages.from(t))
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                if (webSocket === ws) webSocket = null
                _pairedTvName.value = null
            }
        })
    }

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
                ?.map { RemoteSubtitle(url = it.url, label = it.label, language = it.language) }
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

    fun disconnect() {
        runCatching { webSocket?.close(1000, "Disconnected") }
        webSocket = null
        _pairedTvName.value = null
        _tvNowPlaying.value = null
    }
}
