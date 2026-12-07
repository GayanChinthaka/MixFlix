package com.pokerlanka.mixflix.core.network

import java.io.IOException

/** A web page answered with an error status. Retrofit calls throw its own HttpException instead. */
class HttpStatusException(val code: Int, url: String) : IOException("HTTP $code from $url")
