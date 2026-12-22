package com.pokerlanka.mixflix.core.account

import com.pokerlanka.mixflix.core.database.WatchedEntity
import com.pokerlanka.mixflix.core.database.WatchlistEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MyListBackupTest {

    private val listed = WatchlistEntity(
        profileId = "guest", key = "movie_603", mediaId = 603, mediaType = "movie", title = "The Matrix",
        posterUrl = "https://image.tmdb.org/t/p/w500/m.jpg", backdropUrl = null, rating = 8.2, releaseYear = "1999",
        addedAt = 1_000L
    )
    private val seen = WatchedEntity(
        profileId = "guest", key = "tv_1396", mediaId = 1396, mediaType = "tv", title = "Breaking Bad",
        posterUrl = null, backdropUrl = null, rating = 8.9, releaseYear = "2008", watchedAt = 2_000L
    )

    private fun entry(key: String) = MyListEntry(
        mediaId = key.substringAfter('_').toInt(), mediaType = key.substringBefore('_'), title = key,
        posterUrl = null, backdropUrl = null, rating = 0.0, releaseYear = "", addedAt = 1L
    )

    @Test
    fun aFileReadsBackAsItWasWritten() {
        val file = MyListBackup.decode(MyListBackup.encode(listOf(listed), listOf(seen), exportedAt = 5L))
        assertEquals(
            listOf(MyListEntry(603, "movie", "The Matrix", "https://image.tmdb.org/t/p/w500/m.jpg", null, 8.2, "1999", 1_000L)),
            file.watchlist
        )
        assertEquals(listOf(MyListEntry(1396, "tv", "Breaking Bad", null, null, 8.9, "2008", 2_000L)), file.watched)
    }

    @Test
    fun titlesWithoutANumberTypeOrNameAreLeftOut() {
        val text = """
            {"kind":"mixflix-my-list","version":1,"watchlist":[
              {"mediaId":603,"mediaType":"movie","title":"The Matrix"},
              {"mediaType":"movie","title":"No number"},
              {"mediaId":7,"mediaType":"book","title":"Wrong type"},
              {"mediaId":8,"mediaType":"tv","title":" "},
              null
            ]}
        """.trimIndent()
        assertEquals(listOf("movie_603"), MyListBackup.decode(text).watchlist.map { it.key })
    }

    @Test
    fun otherFilesAreRefused() {
        assertThrows(MyListFileException::class.java) { MyListBackup.decode("""{"watchlist":[]}""") }
        assertThrows(MyListFileException::class.java) { MyListBackup.decode("not json at all {") }
        assertThrows(MyListFileException::class.java) { MyListBackup.decode("") }
        assertThrows(MyListFileException::class.java) { MyListBackup.decode("""{"kind":"mixflix-my-list","version":2}""") }
    }

    @Test
    fun importAddsOnlyTitlesOnNeitherList() {
        val file = MyListFile(
            watchlist = listOf(entry("movie_1"), entry("movie_2"), entry("tv_3")),
            watched = listOf(entry("movie_4"), entry("tv_3"))
        )
        val plan = MyListBackup.plan(file, listedKeys = setOf("movie_2", "movie_4"))
        // tv_3 is on both lists in the file: it goes on Watched only.
        assertEquals(listOf("movie_1"), plan.watchlist.map { it.key })
        assertEquals(listOf("tv_3"), plan.watched.map { it.key })
        assertEquals(2, plan.alreadyListed)
    }
}
