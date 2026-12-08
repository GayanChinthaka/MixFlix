package com.pokerlanka.mixflix.core.servers

import com.google.gson.Gson
import com.google.gson.JsonParseException

/**
 * The servers the app may play from, read from servers.json. The app carries a copy in its
 * assets and replaces it with the copy on GitHub when that one has the same or a higher
 * [version], so servers can be added, removed or moved without a new release.
 */
data class ServerList(val version: Int, val servers: List<StreamServer>) {

    companion object {
        /**
         * Reads servers.json. Entries without an id, a name or a usable template are left out,
         * as are entries with "enabled": false. Null when the text is not a server list or
         * no entry is usable, so a broken download never replaces a working list.
         */
        fun parse(json: String): ServerList? {
            val dto = try {
                Gson().fromJson(json, ListDto::class.java)
            } catch (e: JsonParseException) {
                null
            } ?: return null
            val version = dto.version ?: return null
            val seen = HashSet<String>()
            val servers = dto.servers.orEmpty().mapNotNull { it?.toServer() }.filter { seen.add(it.id) }
            return if (servers.isEmpty()) null else ServerList(version, servers)
        }

        private fun ServerDto.toServer(): StreamServer? {
            if (enabled == false) return null
            val id = id?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val name = name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val movie = movie?.takeIf { isTemplate(it, tv = false) }
            val tv = tv?.takeIf { isTemplate(it, tv = true) }
            if (movie == null && tv == null) return null
            return StreamServer(
                id = id,
                name = name,
                movie = movie,
                tv = tv,
                hosts = hosts.orEmpty().map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            )
        }

        private fun isTemplate(t: String, tv: Boolean): Boolean =
            t.startsWith("https://") && "{id}" in t && (!tv || ("{season}" in t && "{episode}" in t)) &&
                StreamServer.hostOf(t.replace(PLACEHOLDER, "0")) != null

        // Android's regex engine needs the closing brace escaped too.
        private val PLACEHOLDER = Regex("""\{\w+\}""")
    }

    // Every field is nullable: Gson leaves a missing field null even when Kotlin says it cannot be.
    private data class ListDto(val version: Int?, val servers: List<ServerDto?>?)

    private data class ServerDto(
        val id: String?,
        val name: String?,
        val movie: String?,
        val tv: String?,
        val hosts: List<String>?,
        val enabled: Boolean?
    )
}
