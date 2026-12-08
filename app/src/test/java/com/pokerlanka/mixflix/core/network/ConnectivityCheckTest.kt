package com.pokerlanka.mixflix.core.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectivityCheckTest {

    @Test
    fun connectionErrorsFromTheWebViewAreNetworkErrors() {
        assertTrue(ConnectivityCheck.isNetworkError("net::ERR_NAME_NOT_RESOLVED"))
        assertTrue(ConnectivityCheck.isNetworkError("net::ERR_INTERNET_DISCONNECTED"))
        assertTrue(ConnectivityCheck.isNetworkError("net::ERR_CONNECTION_TIMED_OUT"))
    }

    @Test
    fun serverAnswersAreNotNetworkErrors() {
        assertFalse(ConnectivityCheck.isNetworkError("Moviepire • VidFast returned HTTP 404"))
        assertFalse(ConnectivityCheck.isNetworkError("net::ERR_CONNECTION_REFUSED"))
        assertFalse(ConnectivityCheck.isNetworkError("Media not found on this server (may not be released yet)."))
    }
}
