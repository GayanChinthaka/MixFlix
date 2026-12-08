package com.pokerlanka.mixflix.core.player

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
    fun aRaceStartsWithTheFirstServersInOrder() {
        assertEquals(listOf(0, 1, 2), ServerFailover.fillRace(from = 0, count = 10, statuses = emptyMap(), loading = emptyList(), want = 3))
    }

    @Test
    fun aRaceIsToppedUpWithUntriedServersOnly() {
        // Server 1 failed while 0 and 2 load: 3 takes its place, and 1 is not tried again.
        val statuses = mapOf(1 to ServerStatus.FAILED)
        assertEquals(listOf(0, 2, 3), ServerFailover.fillRace(from = 0, count = 5, statuses = statuses, loading = listOf(0, 2), want = 3))
    }

    @Test
    fun aRaceWrapsAroundFromTheChosenServer() {
        // The viewer chose server 3 of 5: the race goes on with 4, then 0.
        assertEquals(listOf(3, 4, 0), ServerFailover.fillRace(from = 3, count = 5, statuses = emptyMap(), loading = listOf(3), want = 3))
    }

    @Test
    fun aRaceShrinksWhenTooFewServersAreLeft() {
        val statuses = mapOf(0 to ServerStatus.FAILED, 1 to ServerStatus.TIMED_OUT)
        assertEquals(listOf(2), ServerFailover.fillRace(from = 0, count = 3, statuses = statuses, loading = emptyList(), want = 3))
        assertEquals(emptyList<Int>(), ServerFailover.fillRace(from = 0, count = 0, statuses = emptyMap(), loading = emptyList(), want = 3))
        // A single-server load stays single.
        assertEquals(listOf(4), ServerFailover.fillRace(from = 4, count = 9, statuses = emptyMap(), loading = listOf(4), want = 1))
    }
}
