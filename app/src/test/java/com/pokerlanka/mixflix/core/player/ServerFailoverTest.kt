package com.pokerlanka.mixflix.core.player

import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.SourceProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerFailoverTest {

    @Test
    fun nextUntriedIsTheNextServerWhenNothingElseWasTried() {
        assertEquals(1, ServerFailover.nextUntried(current = 0, count = 4, statuses = mapOf(0 to ServerStatus.FAILED)))
    }

    @Test
    fun nextUntriedSkipsServersAlreadyTriedAndWrapsAround() {
        // The viewer jumped to server 3; servers 0 and 1 already failed or timed out.
        val statuses = mapOf(
            0 to ServerStatus.FAILED,
            1 to ServerStatus.TIMED_OUT,
            3 to ServerStatus.FAILED
        )
        assertEquals(2, ServerFailover.nextUntried(current = 3, count = 4, statuses = statuses))
    }

    @Test
    fun nextUntriedIsNullWhenEveryOtherServerWasTried() {
        val statuses = mapOf(0 to ServerStatus.FAILED, 1 to ServerStatus.TIMED_OUT, 2 to ServerStatus.FAILED)
        assertNull(ServerFailover.nextUntried(current = 2, count = 3, statuses = statuses))
        assertNull(ServerFailover.nextUntried(current = 0, count = 1, statuses = emptyMap()))
    }

    @Test
    fun preferredServersGoFirstInTheGivenOrder() {
        val labels = EmbedUrlBuilder.buildCandidateUrls(
            mediaId = 1, mediaType = MediaType.MOVIE, season = 1, episode = 1,
            source = SourceProvider.FILMPIRE,
            preferredLabels = listOf("Filmpire • Server 1", "Filmpire • Server 3")
        ).map { it.first }
        assertEquals(listOf("Filmpire • Server 1", "Filmpire • Server 3", "Filmpire • Server 2"), labels)
    }

    @Test
    fun preferredServerMissingForThisMediaTypeIsIgnored() {
        // VidCore has movies only, so for a TV show the server that worked last time goes first.
        val labels = EmbedUrlBuilder.buildCandidateUrls(
            mediaId = 1, mediaType = MediaType.TV, season = 1, episode = 2,
            source = SourceProvider.MOVIEPIRE,
            preferredLabels = listOf("Moviepire • VidCore", "Moviepire • VAPlayer")
        ).map { it.first }
        assertEquals("Moviepire • VAPlayer", labels.first())
        assertEquals(EmbedUrlBuilder.serverLabels(SourceProvider.MOVIEPIRE, MediaType.TV).toSet(), labels.toSet())
    }
}
