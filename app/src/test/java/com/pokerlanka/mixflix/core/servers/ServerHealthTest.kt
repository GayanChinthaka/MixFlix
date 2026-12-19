package com.pokerlanka.mixflix.core.servers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerHealthTest {

    private val now = 1_000_000_000L

    private fun server(id: String) = StreamServer(id = id, name = id, movie = "https://$id.example/movie/{id}")

    @Test
    fun `labels each kind of server`() {
        assertEquals(ServerHealth.UNTESTED, ServerHealth.of(null, now))
        assertEquals(ServerHealth.DOWN, ServerHealth.of(ServerStats(attempts = 2, successes = 0), now))
        assertEquals(ServerHealth.UNRELIABLE, ServerHealth.of(ServerStats(attempts = 4, successes = 2, averageMs = 3_000), now))
        assertEquals(ServerHealth.SLOW, ServerHealth.of(ServerStats(attempts = 2, successes = 2, averageMs = 3_000, averageKbps = 1_200), now))
        assertEquals(ServerHealth.SLOW, ServerHealth.of(ServerStats(attempts = 2, successes = 2, averageMs = 14_000), now))
        assertEquals(ServerHealth.GOOD, ServerHealth.of(ServerStats(attempts = 2, successes = 2, averageMs = 3_000, averageKbps = 9_000), now))
        // Speed not measured yet: judged by the time to find the video alone.
        assertEquals(ServerHealth.GOOD, ServerHealth.of(ServerStats(attempts = 1, successes = 1, averageMs = 3_000), now))
    }

    @Test
    fun `a server that failed three times in a row just now is down`() {
        val s = ServerStats(attempts = 10, successes = 7, averageMs = 3_000, failuresInRow = 3, lastFailureAt = now - 60_000)
        assertEquals(ServerHealth.DOWN, ServerHealth.of(s, now))
    }

    @Test
    fun `picks the fastest and the most reliable`() {
        val servers = listOf(server("a"), server("b"), server("c"))
        val stats = mapOf(
            "a" to ServerStats(attempts = 6, successes = 6, averageMs = 6_000, averageKbps = 8_000),
            "b" to ServerStats(attempts = 4, successes = 3, averageMs = 2_000, averageKbps = 9_000),
            // Quickest to find, but its video is too slow to count as fastest.
            "c" to ServerStats(attempts = 2, successes = 2, averageMs = 1_000, averageKbps = 900)
        )
        assertEquals("b", ServerHealth.fastest(servers, stats, now)?.id)
        assertEquals("a", ServerHealth.mostReliable(servers, stats, now)?.id)
    }

    @Test
    fun `no pick before any server was tried`() {
        val servers = listOf(server("a"), server("b"))
        assertNull(ServerHealth.fastest(servers, emptyMap(), now))
        assertNull(ServerHealth.mostReliable(servers, emptyMap(), now))
    }
}
