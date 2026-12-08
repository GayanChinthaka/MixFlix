package com.pokerlanka.mixflix.core.util

import androidx.annotation.StringRes
import androidx.media3.common.PlaybackException
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.network.HttpStatusException
import retrofit2.HttpException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * Turns an exception into a message a viewer can act on. The technical detail goes to the
 * log (see [AppLog]); the screen shows only the string returned here.
 */
object ErrorMessages {

    @StringRes
    fun from(error: Throwable?): Int = when (error) {
        is UnknownHostException, is ConnectException, is NoRouteToHostException -> R.string.error_no_internet
        is InterruptedIOException -> R.string.error_timeout // includes SocketTimeoutException
        is SSLException -> R.string.error_secure_connection
        is HttpException -> fromHttpStatus(error.code())
        is HttpStatusException -> fromHttpStatus(error.code)
        else -> R.string.error_generic
    }

    @StringRes
    fun fromHttpStatus(code: Int): Int = when (code) {
        401, 403 -> R.string.error_service_unavailable
        404 -> R.string.error_not_found
        429 -> R.string.error_too_many_requests
        in 500..599 -> R.string.error_server
        else -> R.string.error_generic
    }

    /** True when the video stopped because the connection dropped or was too slow. */
    fun isConnectionProblem(error: PlaybackException): Boolean =
        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT

    /** Message for a video that was found but would not play. */
    @StringRes
    fun forPlayback(error: PlaybackException): Int = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> R.string.player_error_connection
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> R.string.player_error_format
        else -> R.string.player_error_server
    }
}
