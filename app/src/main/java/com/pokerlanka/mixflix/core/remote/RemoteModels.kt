package com.pokerlanka.mixflix.core.remote

import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.SourceProvider

data class DiscoveredTv(
    val deviceId: String,
    val name: String,
    val host: String,
    val port: Int
)

data class RemoteCommand(
    val action: String, // PAIR, PLAY_MEDIA, CONTROL
    val pin: String? = null,
    val deviceName: String? = null,
    val mediaId: Int? = null,
    val mediaType: String? = null,
    val title: String? = null,
    val season: Int = 1,
    val episode: Int = 1,
    val source: String? = null,
    val customUrl: String? = null,
    val positionMs: Long = 0L,
    val streamUrl: String? = null,
    val streamHeadersJson: String? = null,
    val controlType: String? = null, // TOGGLE_PLAY, SEEK_FORWARD, SEEK_BACKWARD, STOP
)

data class RemoteResponse(
    val type: String, // PAIR_OK, PAIR_FAIL, STATUS
    val message: String? = null,
    val tvName: String? = null,
    val playingTitle: String? = null,
    val isPlaying: Boolean = false
)

data class PlayOnTvRequest(
    val mediaId: Int,
    val mediaType: MediaType,
    val title: String,
    val season: Int = 1,
    val episode: Int = 1,
    val source: SourceProvider,
    val customUrl: String? = null,
    val positionMs: Long = 0L,
    val streamUrl: String? = null,
    val streamHeaders: Map<String, String> = emptyMap()
)
