package com.pokerlanka.mixflix.core.account

import android.content.Context
import androidx.room.withTransaction
import com.pokerlanka.mixflix.core.database.AppDatabase
import com.pokerlanka.mixflix.core.database.WatchHistoryEntity
import com.pokerlanka.mixflix.core.database.WatchedEntity
import com.pokerlanka.mixflix.core.database.WatchlistEntity
import com.pokerlanka.mixflix.core.model.MediaDetails
import com.pokerlanka.mixflix.core.sync.SyncManager
import kotlinx.coroutines.flow.Flow

/**
 * A profile's watchlist, Watched list and Continue Watching. Each change is saved here and
 * sent to sync, so the same profile on another device gets it too.
 */
class LibraryRepository(context: Context) {

    private val db = AppDatabase.getInstance(context)
    private val sync = SyncManager.get(context)

    fun watchlist(profileId: String): Flow<List<WatchlistEntity>> = db.watchlistDao().observeAll(profileId)
    fun watched(profileId: String): Flow<List<WatchedEntity>> = db.watchedDao().observeAll(profileId)
    fun history(profileId: String): Flow<List<WatchHistoryEntity>> = db.watchHistoryDao().observeRecent(profileId)
    fun isInWatchlist(profileId: String, key: String): Flow<Boolean> = db.watchlistDao().observeIsSaved(profileId, key)
    fun isWatched(profileId: String, key: String): Flow<Boolean> = db.watchedDao().observeIsWatched(profileId, key)

    suspend fun getHistory(profileId: String, key: String): WatchHistoryEntity? = db.watchHistoryDao().get(profileId, key)

    /** Adds the title to the watchlist, or takes it off. Adding it clears its Watched mark. */
    suspend fun toggleWatchlist(profileId: String, details: MediaDetails) {
        val key = keyOf(details)
        var added: WatchlistEntity? = null
        var clearedWatched = false
        db.withTransaction {
            if (db.watchlistDao().get(profileId, key) != null) {
                db.watchlistDao().delete(profileId, key)
            } else {
                added = WatchlistEntity(
                    profileId = profileId,
                    key = key,
                    mediaId = details.id,
                    mediaType = details.mediaType.apiPath,
                    title = details.title,
                    posterUrl = details.posterUrl,
                    backdropUrl = details.backdropUrl,
                    rating = details.rating,
                    releaseYear = details.releaseYear
                ).also { db.watchlistDao().insert(it) }
                if (db.watchedDao().get(profileId, key) != null) {
                    db.watchedDao().delete(profileId, key)
                    clearedWatched = true
                }
            }
        }
        val item = added
        if (item == null) {
            sync.removeWatchlist(profileId, key)
        } else {
            sync.pushWatchlist(item)
            if (clearedWatched) sync.removeWatched(profileId, key)
        }
    }

    /** Marks the title as watched, or clears the mark. Marking it takes it off the watchlist. */
    suspend fun toggleWatched(profileId: String, details: MediaDetails) {
        val key = keyOf(details)
        var added: WatchedEntity? = null
        var clearedWatchlist = false
        db.withTransaction {
            if (db.watchedDao().get(profileId, key) != null) {
                db.watchedDao().delete(profileId, key)
            } else {
                added = WatchedEntity(
                    profileId = profileId,
                    key = key,
                    mediaId = details.id,
                    mediaType = details.mediaType.apiPath,
                    title = details.title,
                    posterUrl = details.posterUrl,
                    backdropUrl = details.backdropUrl,
                    rating = details.rating,
                    releaseYear = details.releaseYear
                ).also { db.watchedDao().insert(it) }
                if (db.watchlistDao().get(profileId, key) != null) {
                    db.watchlistDao().delete(profileId, key)
                    clearedWatchlist = true
                }
            }
        }
        val item = added
        if (item == null) {
            sync.removeWatched(profileId, key)
        } else {
            sync.pushWatched(item)
            if (clearedWatchlist) sync.removeWatchlist(profileId, key)
        }
    }

    suspend fun removeFromWatchlist(profileId: String, key: String) {
        db.watchlistDao().delete(profileId, key)
        sync.removeWatchlist(profileId, key)
    }

    suspend fun removeFromWatched(profileId: String, key: String) {
        db.watchedDao().delete(profileId, key)
        sync.removeWatched(profileId, key)
    }

    /** Saves playback progress. [final] is the last save as the player closes, sent to the cloud at once. */
    suspend fun saveProgress(item: WatchHistoryEntity, final: Boolean) {
        val saved = if (item.posterUrl == null || item.backdropUrl == null) {
            db.watchHistoryDao().get(item.profileId, item.key)
        } else null
        val entry = item.withArtworkFrom(saved)
        db.watchHistoryDao().upsert(entry)
        sync.pushHistory(entry, immediate = final)
    }

    /** Entries of every profile on this device that have no poster. */
    fun historyWithoutPoster(): Flow<List<WatchHistoryEntity>> = db.watchHistoryDao().observeWithoutPoster()

    /**
     * Adds a poster and backdrop to a Continue Watching entry that was saved without them, and
     * sends it to sync. False when the entry is gone or already has a poster.
     */
    suspend fun fillArtwork(profileId: String, key: String, posterUrl: String, backdropUrl: String?): Boolean {
        val entry = db.withTransaction {
            val saved = db.watchHistoryDao().get(profileId, key)?.takeIf { it.posterUrl == null }
                ?: return@withTransaction null
            // One millisecond newer, so other devices take it; the row keeps its place.
            saved.copy(
                posterUrl = posterUrl,
                backdropUrl = saved.backdropUrl ?: backdropUrl,
                updatedAt = saved.updatedAt + 1
            ).also { db.watchHistoryDao().upsert(it) }
        } ?: return false
        sync.pushHistory(entry, immediate = false)
        return true
    }

    suspend fun removeFromHistory(profileId: String, key: String) {
        db.watchHistoryDao().delete(profileId, key)
        sync.removeHistory(profileId, key)
    }

    /** Clears Continue Watching for one profile. */
    suspend fun clearHistory(profileId: String) {
        val keys = db.withTransaction {
            db.watchHistoryDao().getAllFor(profileId).map { it.key }.also { db.watchHistoryDao().deleteAllFor(profileId) }
        }
        keys.forEach { sync.removeHistory(profileId, it) }
    }

    private fun keyOf(details: MediaDetails) = "${details.mediaType.apiPath}_${details.id}"
}
