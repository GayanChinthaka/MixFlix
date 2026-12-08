package com.pokerlanka.mixflix.core.sync

import com.pokerlanka.mixflix.core.database.ProfileEntity
import com.pokerlanka.mixflix.core.database.WatchHistoryEntity
import com.pokerlanka.mixflix.core.database.WatchedEntity
import com.pokerlanka.mixflix.core.database.WatchlistEntity

/** The synced fields of the account. Google sign-in details stay on each device. */
data class SyncedAccount(
    val name: String,
    val pinHash: String?,
    val updatedAt: Long
)

/**
 * Turns saved rows into cloud documents and back. Cloud numbers come back as Long or
 * Double whatever was written, so every number is read through [Number]. A document that
 * is missing a needed field gives null and is skipped.
 *
 * Cloud layout, all under `users/{google uid}`:
 * - the account itself: the user document;
 * - `profiles/{profileId}`;
 * - `watchlist`, `watched` and `history`, each `{profileId}__{mediaType}_{mediaId}`. Guest's
 *   lists use the profile id `guest`, so Guest is the same on every device.
 */
object SyncCodec {
    const val SCHEMA_VERSION = 1

    fun itemDocId(profileId: String, key: String) = "${profileId}__$key"

    /** The (profile, key) of an item document, from its fields or else from its id. */
    fun itemIds(docId: String, data: Map<String, Any?>?): Pair<String, String>? {
        val profileId = data?.get("profileId") as? String
        val key = data?.get("key") as? String
        if (!profileId.isNullOrBlank() && !key.isNullOrBlank()) return profileId to key
        val split = docId.indexOf("__")
        if (split <= 0 || split + 2 >= docId.length) return null
        return docId.substring(0, split) to docId.substring(split + 2)
    }

    fun account(a: SyncedAccount): Map<String, Any?> = mapOf(
        "name" to a.name,
        "pinHash" to a.pinHash,
        "updatedAt" to a.updatedAt,
        "schema" to SCHEMA_VERSION
    )

    fun accountFrom(data: Map<String, Any?>?): SyncedAccount? {
        data ?: return null
        return SyncedAccount(
            name = data["name"] as? String ?: return null,
            pinHash = data["pinHash"] as? String,
            updatedAt = data.long("updatedAt") ?: return null
        )
    }

    fun profile(p: ProfileEntity): Map<String, Any?> = mapOf(
        "name" to p.name,
        "avatar" to p.avatar,
        "pinHash" to p.pinHash,
        "createdAt" to p.createdAt,
        "updatedAt" to p.updatedAt
    )

    fun profileFrom(id: String, data: Map<String, Any?>?): ProfileEntity? {
        data ?: return null
        return ProfileEntity(
            id = id,
            name = data["name"] as? String ?: return null,
            avatar = data.long("avatar")?.toInt() ?: 0,
            pinHash = data["pinHash"] as? String,
            createdAt = data.long("createdAt") ?: return null,
            updatedAt = data.long("updatedAt") ?: return null
        )
    }

    fun watchlist(e: WatchlistEntity): Map<String, Any?> = mapOf(
        "profileId" to e.profileId,
        "key" to e.key,
        "mediaId" to e.mediaId,
        "mediaType" to e.mediaType,
        "title" to e.title,
        "posterUrl" to e.posterUrl,
        "backdropUrl" to e.backdropUrl,
        "rating" to e.rating,
        "releaseYear" to e.releaseYear,
        "addedAt" to e.addedAt
    )

    fun watchlistFrom(data: Map<String, Any?>?): WatchlistEntity? {
        data ?: return null
        return WatchlistEntity(
            profileId = data["profileId"] as? String ?: return null,
            key = data["key"] as? String ?: return null,
            mediaId = data.long("mediaId")?.toInt() ?: return null,
            mediaType = data["mediaType"] as? String ?: return null,
            title = data["title"] as? String ?: "",
            posterUrl = data["posterUrl"] as? String,
            backdropUrl = data["backdropUrl"] as? String,
            rating = (data["rating"] as? Number)?.toDouble() ?: 0.0,
            releaseYear = data["releaseYear"] as? String ?: "",
            addedAt = data.long("addedAt") ?: return null
        )
    }

    fun watched(e: WatchedEntity): Map<String, Any?> = mapOf(
        "profileId" to e.profileId,
        "key" to e.key,
        "mediaId" to e.mediaId,
        "mediaType" to e.mediaType,
        "title" to e.title,
        "posterUrl" to e.posterUrl,
        "backdropUrl" to e.backdropUrl,
        "rating" to e.rating,
        "releaseYear" to e.releaseYear,
        "watchedAt" to e.watchedAt
    )

    fun watchedFrom(data: Map<String, Any?>?): WatchedEntity? {
        data ?: return null
        return WatchedEntity(
            profileId = data["profileId"] as? String ?: return null,
            key = data["key"] as? String ?: return null,
            mediaId = data.long("mediaId")?.toInt() ?: return null,
            mediaType = data["mediaType"] as? String ?: return null,
            title = data["title"] as? String ?: "",
            posterUrl = data["posterUrl"] as? String,
            backdropUrl = data["backdropUrl"] as? String,
            rating = (data["rating"] as? Number)?.toDouble() ?: 0.0,
            releaseYear = data["releaseYear"] as? String ?: "",
            watchedAt = data.long("watchedAt") ?: return null
        )
    }

    fun history(e: WatchHistoryEntity): Map<String, Any?> = mapOf(
        "profileId" to e.profileId,
        "key" to e.key,
        "mediaId" to e.mediaId,
        "mediaType" to e.mediaType,
        "title" to e.title,
        "posterUrl" to e.posterUrl,
        "backdropUrl" to e.backdropUrl,
        "seasonNumber" to e.seasonNumber,
        "episodeNumber" to e.episodeNumber,
        "episodeTitle" to e.episodeTitle,
        "positionMs" to e.positionMs,
        "durationMs" to e.durationMs,
        "updatedAt" to e.updatedAt
    )

    fun historyFrom(data: Map<String, Any?>?): WatchHistoryEntity? {
        data ?: return null
        return WatchHistoryEntity(
            profileId = data["profileId"] as? String ?: return null,
            key = data["key"] as? String ?: return null,
            mediaId = data.long("mediaId")?.toInt() ?: return null,
            mediaType = data["mediaType"] as? String ?: return null,
            title = data["title"] as? String ?: "",
            posterUrl = data["posterUrl"] as? String,
            backdropUrl = data["backdropUrl"] as? String,
            seasonNumber = data.long("seasonNumber")?.toInt() ?: 1,
            episodeNumber = data.long("episodeNumber")?.toInt() ?: 1,
            episodeTitle = data["episodeTitle"] as? String,
            positionMs = data.long("positionMs") ?: 0L,
            durationMs = data.long("durationMs") ?: 0L,
            updatedAt = data.long("updatedAt") ?: return null
        )
    }

    private fun Map<String, Any?>.long(name: String): Long? = (this[name] as? Number)?.toLong()
}
