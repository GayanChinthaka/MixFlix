package com.pokerlanka.mixflix.core.servers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerRankerTest {

    private fun server(id: String) = StreamServer(id = id, name = id, movie = "https://$id.example/movie/{id}")

    private val a = server("a")
    private val b = server("b")
    private val c = server("c")
    private val d = server("d")
    private val all = listOf(a, b, c, d)
    private val now = 1_000_000_000L

    private fun stats(successes: Int, attempts: Int, averageMs: Long = 5_000, failuresInRow: Int = 0, lastFailureAt: Long = 0) =
        ServerStats(
            attempts = attempts, successes = successes, averageMs = if (successes > 0) averageMs else 0,
            failuresInRow = failuresInRow, lastFailureAt = lastFailureAt
        )

    private fun ids(list: List<StreamServer>) = list.map { it.id }

    @Test
    fun `with no statistics the list order is kept in every mode`() {
        ServerMode.entries.forEach { mode ->
            assertEquals(mode.name, listOf("a", "b", "c", "d"), ids(ServerRanker.rank(all, emptyMap(), mode, now = now)))
        }
    }

    @Test
    fun `stable puts the servers that worked most often first`() {
        val s = mapOf(
            "a" to stats(successes = 2, attempts = 10, averageMs = 2_000),
            "b" to stats(successes = 9, attempts = 10, averageMs = 9_000),
            "c" to stats(successes = 5, attempts = 10, averageMs = 3_000)
        )
        assertEquals(listOf("b", "c", "d", "a"), ids(ServerRanker.rank(all, s, ServerMode.STABLE, now = now)))
    }

    @Test
    fun `fastest puts quick servers that usually work first, and quick unreliable ones after`() {
        val s = mapOf(
            "a" to stats(successes = 1, attempts = 10, averageMs = 1_000), // quick but rarely works
            "b" to stats(successes = 8, attempts = 10, averageMs = 6_000),
            "c" to stats(successes = 8, attempts = 10, averageMs = 2_500)
        )
        // d has no statistics: assumed 12 s, so after the known quick ones.
        assertEquals(listOf("c", "b", "d", "a"), ids(ServerRanker.rank(all, s, ServerMode.FASTEST, now = now)))
    }

    @Test
    fun `best weighs success against speed`() {
        val s = mapOf(
            "a" to stats(successes = 9, attempts = 10, averageMs = 20_000), // reliable but very slow
            "b" to stats(successes = 9, attempts = 10, averageMs = 3_000),  // reliable and quick
            "c" to stats(successes = 1, attempts = 10, averageMs = 1_000)   // quick but rarely works
        )
        val order = ids(ServerRanker.rank(all, s, ServerMode.BEST, now = now))
        assertEquals("b", order.first())
        assertEquals("c", order.last())
    }

    @Test
    fun `manual puts the chosen server first and ranks the rest as best`() {
        val s = mapOf("b" to stats(successes = 9, attempts = 10, averageMs = 2_000))
        assertEquals(listOf("d", "b", "a", "c"), ids(ServerRanker.rank(all, s, ServerMode.MANUAL, manualId = "d", now = now)))
        // A chosen server that is no longer in the list is ignored.
        assertEquals("b", ids(ServerRanker.rank(all, s, ServerMode.MANUAL, manualId = "gone", now = now)).first())
    }

    @Test
    fun `a server that keeps failing rests at the end, then comes back`() {
        val failing = stats(successes = 9, attempts = 12, averageMs = 1_000, failuresInRow = 3, lastFailureAt = now - 60_000)
        val s = mapOf("a" to failing)
        assertEquals("a", ids(ServerRanker.rank(all, s, ServerMode.BEST, now = now)).last())
        val later = now + ServerStats.REST_MS
        assertEquals("a", ids(ServerRanker.rank(all, s, ServerMode.BEST, now = later)).first())
    }

    @Test
    fun `statistics update with each try`() {
        val first = ServerStats().afterSuccess(4_000, now)
        assertEquals(4_000, first.averageMs)
        val second = first.afterSuccess(8_000, now)
        assertEquals(5_200, second.averageMs) // 70% of the old average, 30% of the new time
        val failed = second.afterFailure(now).afterFailure(now)
        assertEquals(2, failed.failuresInRow)
        assertEquals(4, failed.attempts)
        assertEquals(2, failed.successes)
        assertFalse(failed.isResting(now))
        assertTrue(failed.afterFailure(now).isResting(now))
        assertEquals(0, failed.afterSuccess(3_000, now).failuresInRow)
    }
}
