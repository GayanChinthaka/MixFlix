package com.pokerlanka.mixflix.core.remote

import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.SubtitleTrack

data class DiscoveredTv(
    val deviceId: String,
    val name: String,
    val host: String,
    val port: Int,
    /** The TV's own id, which stays when its address changes. Null from a TV app before 5.3. */
    val tvId: String? = null
)

data class RemoteCommand(
    val action: String, // PAIR, PLAY_MEDIA, CONTROL, GOOGLE_SIGN_IN
    val pin: String? = null,
    val deviceName: String? = null,
    val mediaId: Int? = null,
    val mediaType: String? = null,
    val title: String? = null,
    val season: Int = 1,
    val episode: Int = 1,
    /** The stream source of versions before 4.0. Not sent or read since; a 3.x TV takes no value as Moviepire. */
    val source: String? = null,
    val positionMs: Long = 0L,
    val streamUrl: String? = null,
    val streamHeadersJson: String? = null,
    val controlType: String? = null, // TOGGLE_PLAY, SEEK_FORWARD, SEEK_BACKWARD, STOP
    /** The phone's profile (or Guest), so the TV saves progress to it when the TV has it too (sync). */
    val profileId: String? = null,
    /** GOOGLE_SIGN_IN: a Google ID token the TV signs in to sync with. */
    val idToken: String? = null,
    /**
     * PLAY_MEDIA: subtitles to show with [streamUrl], such as those saved with a download the
     * phone serves. A TV before 5.0 ignores them.
     */
    val subtitles: List<RemoteSubtitle>? = null,
    /** PLAY_MEDIA: the title's poster and backdrop, for the TV's Continue Watching. An older phone sends none. */
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
)

/** A subtitle file a phone sends with a video. Gson fills it, so any field can be null. */
data class RemoteSubtitle(
    val url: String? = null,
    val label: String? = null,
    val language: String? = null
)

data class RemoteResponse(
    val type: String, // PAIR_OK, PAIR_FAIL, STATUS, SIGN_IN_RESULT
    /** PAIR_FAIL and SIGN_IN_RESULT: what happened. STATUS: why a video stopped, for the phone to show. */
    val message: String? = null,
    val tvName: String? = null,
    /** PAIR_OK: the TV's own id, which stays when its address changes. A TV app before 5.3 sends none. */
    val tvId: String? = null,
    val playingTitle: String? = null,
    val isPlaying: Boolean = false,
    /** SIGN_IN_RESULT: whether the TV is now syncing. */
    val success: Boolean = false
)

data class PlayOnTvRequest(
    val mediaId: Int,
    val mediaType: MediaType,
    val title: String,
    val season: Int = 1,
    val episode: Int = 1,
    val positionMs: Long = 0L,
    val streamUrl: String? = null,
    val streamHeaders: Map<String, String> = emptyMap(),
    val profileId: String? = null,
    val subtitles: List<SubtitleTrack> = emptyList(),
    val posterUrl: String? = null,
    val backdropUrl: String? = null
)

/** What a TV answered when a phone asked it to sign in to Google. */
data class RemoteSignInResult(val success: Boolean, val message: String)
