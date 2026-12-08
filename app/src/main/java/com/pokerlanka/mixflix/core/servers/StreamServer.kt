package com.pokerlanka.mixflix.core.servers

import com.pokerlanka.mixflix.core.model.MediaType
import java.net.URI

/**
 * One embed server from servers.json. Its address templates take {id} (the TMDB id), and
 * for TV also {season} and {episode}. A server without a template for a type cannot play it.
 */
data class StreamServer(
    val id: String,
    val name: String,
    val movie: String? = null,
    val tv: String? = null,
    /** Hosts the server's page may move to on its own, such as vidfast.pro → vidfast.vc. */
    val hosts: List<String> = emptyList()
) {
    fun templateFor(type: MediaType): String? = if (type == MediaType.MOVIE) movie else tv

    fun supports(type: MediaType): Boolean = templateFor(type) != null

    /** The page to load for one title, or null when this server has no template for [type]. */
    fun urlFor(type: MediaType, tmdbId: Int, season: Int = 1, episode: Int = 1): String? =
        templateFor(type)
            ?.replace("{id}", tmdbId.toString())
            ?.replace("{season}", season.toString())
            ?.replace("{episode}", episode.toString())

    /** The server ready to load for one title, or null when it cannot play [type]. */
    fun forTitle(type: MediaType, tmdbId: Int, season: Int = 1, episode: Int = 1): PlayerServer? {
        val url = urlFor(type, tmdbId, season, episode) ?: return null
        val own = hostOf(url)
        return PlayerServer(id = id, name = name, url = url, allowedHosts = (listOfNotNull(own) + hosts).toSet())
    }

    companion object {
        fun hostOf(url: String): String? = runCatching { URI(url).host }.getOrNull()?.lowercase()
    }
}

/** A server's page for one title, as the player loads it. */
data class PlayerServer(
    val id: String,
    val name: String,
    val url: String,
    /** Hosts the page may open as its main page; any other is blocked as an ad redirect. */
    val allowedHosts: Set<String> = emptySet()
) {
    /** True when the page may move its main frame to [host]. "www." and subdomains count as the same site. */
    fun allowsHost(host: String): Boolean {
        val h = host.lowercase().removePrefix("www.")
        if (h.isEmpty()) return true
        return allowedHosts.any { allowed ->
            val a = allowed.lowercase().removePrefix("www.")
            h == a || h.endsWith(".$a") || a.endsWith(".$h")
        }
    }
}
