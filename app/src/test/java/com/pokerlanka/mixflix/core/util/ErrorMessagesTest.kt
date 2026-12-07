package com.pokerlanka.mixflix.core.util

import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.network.HttpStatusException
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ErrorMessagesTest {

    private fun http(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody()))

    @Test
    fun offlineErrorsSayNoInternet() {
        assertEquals(R.string.error_no_internet, ErrorMessages.from(UnknownHostException("api.themoviedb.org")))
        assertEquals(R.string.error_no_internet, ErrorMessages.from(ConnectException()))
    }

    @Test
    fun timeoutsSaySlowServer() {
        assertEquals(R.string.error_timeout, ErrorMessages.from(SocketTimeoutException()))
    }

    @Test
    fun httpStatusesMapToTheirMessages() {
        assertEquals(R.string.error_service_unavailable, ErrorMessages.from(http(401)))
        assertEquals(R.string.error_not_found, ErrorMessages.from(http(404)))
        assertEquals(R.string.error_too_many_requests, ErrorMessages.from(http(429)))
        assertEquals(R.string.error_server, ErrorMessages.from(http(503)))
    }

    @Test
    fun webPageStatusesMapLikeApiStatuses() {
        assertEquals(R.string.error_not_found, ErrorMessages.from(HttpStatusException(404, "https://en.yts.lu/x")))
        assertEquals(R.string.error_server, ErrorMessages.from(HttpStatusException(503, "https://en.yts.lu/x")))
    }

    @Test
    fun anythingElseIsGeneric() {
        assertEquals(R.string.error_generic, ErrorMessages.from(IOException("boom")))
        assertEquals(R.string.error_generic, ErrorMessages.from(IllegalStateException()))
        assertEquals(R.string.error_generic, ErrorMessages.from(null))
    }
}
