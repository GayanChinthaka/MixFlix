package com.pokerlanka.mixflix.core.remote

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.google.gson.Gson
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.SubtitleTrack
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.ApplicationEngine
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketSession
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.util.AppLog
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.random.Random

/**
 * Runs on Android TV: advertises via NSD/mDNS and accepts WebSocket commands
 * from paired phones so the TV loads and plays videos directly.
 */
class TvRemoteServer(private val context: Context) {

    companion object {
        const val SERVICE_TYPE = "_moviepire._tcp."
        const val SERVICE_NAME_PREFIX = "MoviepireTV-"
        /** The TXT record that carries the TV's id, so a phone finds it after its address changes. */
        const val TXT_ID = "id"
        const val DEFAULT_PORT = 8765
        private const val SESSION_CLOSE_TIMEOUT_MS = 300L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gson = Gson()
    private var server: ApplicationEngine? = null
    private var nsdManager: NsdManager? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private val sessions = CopyOnWriteArraySet<WebSocketSession>()
    private val pairingGuard = PairingGuard()

    private val prefs = context.getSharedPreferences("mixflix_tv_prefs", Context.MODE_PRIVATE)

    val pairingPin: String = prefs.getString("pairing_pin", null) ?: Random.nextInt(100000, 999999).toString().also {
        prefs.edit().putString("pairing_pin", it).apply()
    }

    /** This TV's own id. A phone keeps it, and finds the TV by it when the router gives the TV a new address. */
    val tvId: String = prefs.getString("tv_id", null) ?: java.util.UUID.randomUUID().toString().also {
        prefs.edit().putString("tv_id", it).apply()
    }
    val tvDisplayName: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

    fun getLocalIpAddress(): String? = runCatching {
        java.net.NetworkInterface.getNetworkInterfaces().toList()
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { !it.isLoopbackAddress && it is java.net.Inet4Address }
            ?.hostAddress
    }.getOrNull()

    private val _connectedClients = MutableStateFlow(0)
    val connectedClients: StateFlow<Int> = _connectedClients.asStateFlow()

    private val _playRequests = MutableSharedFlow<PlayOnTvRequest>(extraBufferCapacity = 8)
    val playRequests: SharedFlow<PlayOnTvRequest> = _playRequests.asSharedFlow()

    private val _controlRequests = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val controlRequests: SharedFlow<String> = _controlRequests.asSharedFlow()

    /**
     * Signs this TV in to Google with an ID token a paired phone sent, so the TV syncs too.
     * Set by the screen layer; without it the TV answers that it can't sign in.
     */
    @Volatile
    var onGoogleSignIn: (suspend (idToken: String) -> RemoteSignInResult)? = null

    fun start() {
        if (server != null) return
        server = embeddedServer(CIO, port = DEFAULT_PORT) {
            install(WebSockets)
            routing {
                webSocket("/ws") {
                    var isPaired = false
                    var wrongPinsHere = 0
                    sessions.add(this)
                    _connectedClients.value = sessions.size
                    try {
                        for (frame in incoming) {
                            if (frame !is Frame.Text) continue
                            val cmd = runCatching {
                                gson.fromJson(frame.readText(), RemoteCommand::class.java)
                            }.getOrNull() ?: continue

                            when (cmd.action) {
                                "PAIR" -> {
                                    if (pairingGuard.isLocked()) {
                                        sendPairFail(context.getString(R.string.pair_locked))
                                    } else if (cmd.pin == pairingPin) {
                                        pairingGuard.recordSuccess()
                                        isPaired = true
                                        send(
                                            Frame.Text(
                                                gson.toJson(
                                                    RemoteResponse(
                                                        type = "PAIR_OK",
                                                        tvName = tvDisplayName,
                                                        tvId = tvId,
                                                        message = context.getString(R.string.pair_ok, tvDisplayName)
                                                    )
                                                )
                                            )
                                        )
                                    } else {
                                        pairingGuard.recordFailure()
                                        wrongPinsHere++
                                        AppLog.w("Wrong pairing PIN ($wrongPinsHere on this connection)")
                                        sendPairFail(context.getString(R.string.pair_invalid_pin))
                                        if (wrongPinsHere >= PairingGuard.PER_CONNECTION_LIMIT) {
                                            close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Too many wrong PINs"))
                                            return@webSocket
                                        }
                                    }
                                }
                                "PLAY_MEDIA" -> {
                                    if (!isPaired) continue
                                    val id = cmd.mediaId ?: continue
                                    val type = if (cmd.mediaType == "tv") MediaType.TV else MediaType.MOVIE
                                    val headersMap: Map<String, String> = cmd.streamHeadersJson?.let { json ->
                                        runCatching {
                                            val type = object : com.google.gson.reflect.TypeToken<Map<String, String>>() {}.type
                                            gson.fromJson<Map<String, String>>(json, type)
                                        }.getOrNull()
                                    } ?: emptyMap()

                                    _playRequests.tryEmit(
                                        PlayOnTvRequest(
                                            mediaId = id,
                                            mediaType = type,
                                            title = cmd.title ?: context.getString(R.string.remote_untitled, id),
                                            season = cmd.season,
                                            episode = cmd.episode,
                                            positionMs = cmd.positionMs,
                                            streamUrl = cmd.streamUrl,
                                            streamHeaders = headersMap,
                                            profileId = cmd.profileId,
                                            // Only web addresses: a message must not make the TV open its own files.
                                            subtitles = cmd.subtitles.orEmpty().mapNotNull { sub ->
                                                val url = sub?.url?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                                                    ?: return@mapNotNull null
                                                SubtitleTrack(url = url, label = sub.label ?: "Subtitle", language = sub.language ?: "und")
                                            },
                                            posterUrl = cmd.posterUrl?.takeIf { it.startsWith("https://") },
                                            backdropUrl = cmd.backdropUrl?.takeIf { it.startsWith("https://") }
                                        )
                                    )
                                }
                                "GOOGLE_SIGN_IN" -> {
                                    if (!isPaired) continue
                                    val token = cmd.idToken ?: continue
                                    val result = onGoogleSignIn?.invoke(token)
                                        ?: RemoteSignInResult(false, context.getString(R.string.sync_error_not_configured))
                                    send(
                                        Frame.Text(
                                            gson.toJson(
                                                RemoteResponse(
                                                    type = "SIGN_IN_RESULT",
                                                    tvName = tvDisplayName,
                                                    message = result.message,
                                                    success = result.success
                                                )
                                            )
                                        )
                                    )
                                }
                                "CONTROL" -> {
                                    if (!isPaired) continue
                                    cmd.controlType?.let { _controlRequests.tryEmit(it) }
                                }
                            }
                        }
                    } finally {
                        sessions.remove(this)
                        _connectedClients.value = sessions.size
                    }
                }
            }
        }.start(wait = false)

        registerNsdService()
    }

    private suspend fun WebSocketSession.sendPairFail(message: String) {
        send(Frame.Text(gson.toJson(RemoteResponse(type = "PAIR_FAIL", message = message))))
    }

    /** [message]: why the video stopped, which the phone shows. An older phone app ignores it. */
    fun broadcastStatus(playingTitle: String?, isPlaying: Boolean, message: String? = null) {
        val payload = gson.toJson(
            RemoteResponse(
                type = "STATUS",
                tvName = tvDisplayName,
                playingTitle = playingTitle,
                isPlaying = isPlaying,
                message = message
            )
        )
        scope.launch {
            sessions.forEach { session ->
                runCatching { session.send(Frame.Text(payload)) }
            }
        }
    }

    private fun registerNsdService() {
        runCatching {
            val manager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
            nsdManager = manager
            val serviceInfo = NsdServiceInfo().apply {
                serviceName = "$SERVICE_NAME_PREFIX$tvDisplayName"
                serviceType = SERVICE_TYPE
                port = DEFAULT_PORT
                setAttribute(TXT_ID, tvId)
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(info: NsdServiceInfo) {}
                override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                    AppLog.w("TV could not advertise itself on the Wi-Fi (NSD error $errorCode); phones must pair by IP")
                }
                override fun onServiceUnregistered(info: NsdServiceInfo) {}
                override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
            }
            registrationListener = listener
            manager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    fun disconnectAll() {
        scope.launch {
            sessions.forEach { session ->
                runCatching { session.close(io.ktor.websocket.CloseReason(io.ktor.websocket.CloseReason.Codes.NORMAL, "Disconnected by TV")) }
            }
            sessions.clear()
            _connectedClients.value = 0
        }
    }

    fun stop() {
        runCatching {
            registrationListener?.let { nsdManager?.unregisterService(it) }
        }
        // Tell connected phones the TV is going away, then stop the engine.
        val open = sessions.toList()
        if (open.isNotEmpty()) {
            runCatching {
                kotlinx.coroutines.runBlocking(Dispatchers.IO) {
                    kotlinx.coroutines.withTimeoutOrNull(SESSION_CLOSE_TIMEOUT_MS) {
                        open.forEach { session ->
                            runCatching { session.close(CloseReason(CloseReason.Codes.GOING_AWAY, "TV app closed")) }
                        }
                    }
                }
            }.onFailure { AppLog.w("Could not close phone connections cleanly", it) }
        }
        runCatching { server?.stop(500, 1000) }
        server = null
        sessions.clear()
        _connectedClients.value = 0
        scope.cancel()
    }
}
