package com.pokerlanka.mixflix.core.sync

import com.pokerlanka.mixflix.core.database.ProfileEntity
import com.pokerlanka.mixflix.core.database.WatchHistoryEntity
import com.pokerlanka.mixflix.core.database.WatchedEntity
import com.pokerlanka.mixflix.core.database.WatchlistEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SyncCodecTest {

    @Test
    fun `list items survive the trip to the cloud and back`() {
        val watchlist = WatchlistEntity("p1", "movie_603", 603, "movie", "The Matrix", "poster", null, 8.2, "1999", 111L)
        assertEquals(watchlist, SyncCodec.watchlistFrom(SyncCodec.watchlist(watchlist)))

        val watched = WatchedEntity("p1", "tv_1399", 1399, "tv", "Game of Thrones", null, "backdrop", 8.4, "2011", 222L)
        assertEquals(watched, SyncCodec.watchedFrom(SyncCodec.watched(watched)))

        val history = WatchHistoryEntity("p1", "tv_1399", 1399, "tv", "Game of Thrones", null, null, 2, 5, "S2 E5", 61_000L, 3_000_000L, 333L)
        assertEquals(history, SyncCodec.historyFrom(SyncCodec.history(history)))

        val profile = ProfileEntity("p1", "Amma", 3, "pbkdf2_sha256$5000\$aa\$bb", 10L, 20L)
        assertEquals(profile, SyncCodec.profileFrom("p1", SyncCodec.profile(profile)))
    }

    @Test
    fun `numbers come back as any number type`() {
        // Firestore returns whole numbers as Long and others as Double.
        val data = mapOf<String, Any?>(
            "profileId" to "p1", "key" to "movie_1", "mediaId" to 1L, "mediaType" to "movie",
            "title" to "T", "rating" to 7L, "releaseYear" to "2020", "addedAt" to 5.0
        )
        val item = SyncCodec.watchlistFrom(data)!!
        assertEquals(1, item.mediaId)
        assertEquals(7.0, item.rating, 0.0)
        assertEquals(5L, item.addedAt)
    }

    @Test
    fun `a document missing what it needs is skipped`() {
        assertNull(SyncCodec.watchlistFrom(mapOf("profileId" to "p1", "key" to "movie_1")))
        assertNull(SyncCodec.historyFrom(null))
        assertNull(SyncCodec.profileFrom("p1", mapOf("name" to "A")))
        assertNull(SyncCodec.accountFrom(mapOf("name" to "Home")))
    }

    @Test
    fun `item ids come from the fields, or else from the document id`() {
        assertEquals("p1" to "movie_1", SyncCodec.itemIds("x", mapOf("profileId" to "p1", "key" to "movie_1")))
        assertEquals("p-2" to "tv_9", SyncCodec.itemIds(SyncCodec.itemDocId("p-2", "tv_9"), null))
        assertNull(SyncCodec.itemIds("no-separator", null))
        assertNull(SyncCodec.itemIds("__movie_1", null))
    }

    @Test
    fun `account settings round trip`() {
        val account = SyncedAccount("Home", "pbkdf2_sha256\$5000\$aa\$bb", 99L)
        assertEquals(account, SyncCodec.accountFrom(SyncCodec.account(account)))
    }
}
