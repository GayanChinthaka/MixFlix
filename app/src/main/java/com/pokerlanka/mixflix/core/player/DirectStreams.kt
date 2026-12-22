package com.pokerlanka.mixflix.core.player

import com.pokerlanka.mixflix.core.download.DownloadHttp
import com.pokerlanka.mixflix.core.model.StreamResult
import com.pokerlanka.mixflix.core.servers.PlayerServer
import com.pokerlanka.mixflix.core.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

/**
 * Reads a video's address from a server with plain requests, without loading its page in
 * a hidden browser: about a second instead of ten or more. Only for servers whose pages
 * are known; the others are still found by their pages.
 *
 * VixSrc: "/api/tv/{id}/{s}/{e}" (or "/api/movie/{id}") gives the address of its player
 * page, valid for a few seconds; that page names the playlist with a token valid for weeks.
 */
object DirectStreams {

    private const val VIXSRC = "vixsrc"
    private const val TIMEOUT_MS = 15_000L
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    fun supports(server: PlayerServer): Boolean = server.id == VIXSRC

    /** The video on [server], or null when it does not have it or cannot be read this way. */
    suspend fun resolve(server: PlayerServer): StreamResult? {
        if (!supports(server)) return null
        return try {
            withTimeoutOrNull(TIMEOUT_MS) { vixsrc(server) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Direct link from ${server.name} failed: ${e.message}")
            null
        }
    }

    private suspend fun vixsrc(server: PlayerServer): StreamResult? {
        val page = server.url.toHttpUrlOrNull() ?: return null
        val origin = "${page.scheme}://${page.host}"
        val pageHeaders = mapOf("User-Agent" to USER_AGENT, "Referer" to server.url)
        val api = page.newBuilder().encodedPath("/api" + page.encodedPath).query(null).build()
        val src = JSONObject(DownloadHttp.fetchText(api.toString(), pageHeaders).second).optString("src")
        if (src.isBlank()) return null
        val player = page.resolve(src) ?: return null
        val html = DownloadHttp.fetchText(player.toString(), pageHeaders).second
        val playlist = vixsrcPlaylist(html) ?: return null
        AppLog.i("Direct link from ${server.name} for ${page.encodedPath}")
        return StreamResult(
            streamUrl = playlist,
            headers = mapOf("User-Agent" to USER_AGENT, "Referer" to "$origin/", "Origin" to origin),
            sourceLabel = server.name
        )
    }

    /**
     * The playlist address in a VixSrc player page: `window.masterPlaylist`'s url with its
     * token and expiry, "h=1" when the page allows full HD, and English as the language.
     */
    internal fun vixsrcPlaylist(html: String): String? {
        val block = html.substringAfter("window.masterPlaylist", "").takeIf { it.isNotEmpty() } ?: return null
        fun value(name: String) = Regex("""['"]?$name['"]?\s*:\s*['"]([^'"]*)['"]""").find(block)?.groupValues?.get(1)
        val url = value("url")?.toHttpUrlOrNull() ?: return null
        val token = value("token")?.takeIf { it.isNotBlank() } ?: return null
        val expires = value("expires")?.takeIf { it.isNotBlank() } ?: return null
        val fullHd = Regex("""canPlayFHD\s*=\s*true""").containsMatchIn(html)
        return url.newBuilder()
            .addQueryParameter("token", token)
            .addQueryParameter("expires", expires)
            .apply { if (fullHd) addQueryParameter("h", "1") }
            .addQueryParameter("lang", "en")
            .build()
            .toString()
    }
}
