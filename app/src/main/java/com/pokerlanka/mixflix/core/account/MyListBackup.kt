package com.pokerlanka.mixflix.core.account

import com.google.gson.GsonBuilder
import com.google.gson.JsonParseException
import com.pokerlanka.mixflix.core.database.WatchedEntity
import com.pokerlanka.mixflix.core.database.WatchlistEntity

/** One title in a My List file. */
data class MyListEntry(
    val mediaId: Int,
    /** "movie" or "tv". */
    val mediaType: String,
    val title: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val rating: Double,
    val releaseYear: String,
    /** When it was added to the watchlist, or marked as watched (ms since 1970). */
    val addedAt: Long
) {
    val key: String get() = "${mediaType}_$mediaId"
}

/** The Watchlist and Watched lists read from a My List file. */
data class MyListFile(val watchlist: List<MyListEntry>, val watched: List<MyListEntry>)

/** What an import adds to the profile's lists, and how many of the file's titles it leaves out. */
data class MyListImport(val watchlist: List<MyListEntry>, val watched: List<MyListEntry>, val alreadyListed: Int)

/** The file is not a My List file, or is damaged. */
class MyListFileException(message: String) : Exception(message)

/**
 * A profile's Watchlist and Watched lists as a file (JSON), to keep a copy or to move them
 * to another profile or device. Continue Watching is not in it.
 */
object MyListBackup {

    const val MIME_TYPE = "application/json"
    private const val KIND = "mixflix-my-list"
    private const val VERSION = 1

    private val gson = GsonBuilder().setPrettyPrinting().serializeNulls().create()

    // As written. Read with every field optional: the file may come from anywhere.
    private data class FileDto(
        val kind: String? = null,
        val version: Int? = null,
        val exportedAt: Long? = null,
        val watchlist: List<EntryDto?>? = null,
        val watched: List<EntryDto?>? = null
    )

    private data class EntryDto(
        val mediaId: Int? = null,
        val mediaType: String? = null,
        val title: String? = null,
        val posterUrl: String? = null,
        val backdropUrl: String? = null,
        val rating: Double? = null,
        val releaseYear: String? = null,
        val addedAt: Long? = null
    )

    fun encode(watchlist: List<WatchlistEntity>, watched: List<WatchedEntity>, exportedAt: Long): String = gson.toJson(
        FileDto(
            kind = KIND,
            version = VERSION,
            exportedAt = exportedAt,
            watchlist = watchlist.map {
                EntryDto(it.mediaId, it.mediaType, it.title, it.posterUrl, it.backdropUrl, it.rating, it.releaseYear, it.addedAt)
            },
            watched = watched.map {
                EntryDto(it.mediaId, it.mediaType, it.title, it.posterUrl, it.backdropUrl, it.rating, it.releaseYear, it.watchedAt)
            }
        )
    )

    /** Reads a My List file. Titles without a number, type or name are left out. */
    fun decode(text: String): MyListFile {
        val dto = try {
            gson.fromJson(text, FileDto::class.java)
        } catch (e: JsonParseException) {
            throw MyListFileException("not a JSON file: ${e.message}")
        } ?: throw MyListFileException("the file is empty")
        if (dto.kind != KIND) throw MyListFileException("not a MixFlix My List file")
        if ((dto.version ?: 0) > VERSION) throw MyListFileException("made by a newer MixFlix (version ${dto.version})")
        return MyListFile(
            watchlist = dto.watchlist.orEmpty().mapNotNull { it?.toEntry() },
            watched = dto.watched.orEmpty().mapNotNull { it?.toEntry() }
        )
    }

    private fun EntryDto.toEntry(): MyListEntry? {
        val id = mediaId?.takeIf { it > 0 } ?: return null
        val type = mediaType?.takeIf { it == "movie" || it == "tv" } ?: return null
        val name = title?.takeIf { it.isNotBlank() } ?: return null
        return MyListEntry(
            mediaId = id,
            mediaType = type,
            title = name,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            rating = rating ?: 0.0,
            releaseYear = releaseYear.orEmpty(),
            addedAt = addedAt ?: System.currentTimeMillis()
        )
    }

    /**
     * What to add from [file]: its titles that are on neither of the profile's lists
     * ([listedKeys]). A title stays where the profile has it. A title on both lists in the
     * file goes on Watched only, as a title is on one list at a time.
     */
    fun plan(file: MyListFile, listedKeys: Set<String>): MyListImport {
        val watched = file.watched.distinctBy { it.key }.filter { it.key !in listedKeys }
        val watchedKeys = file.watched.map { it.key }.toSet()
        val watchlist = file.watchlist.distinctBy { it.key }.filter { it.key !in listedKeys && it.key !in watchedKeys }
        val inFile = (file.watched.map { it.key } + file.watchlist.map { it.key }).toSet().size
        return MyListImport(watchlist, watched, alreadyListed = inFile - watchlist.size - watched.size)
    }
}
