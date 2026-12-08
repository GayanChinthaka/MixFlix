package com.pokerlanka.mixflix.core.account

import org.junit.Assert.assertEquals
import org.junit.Test

class AttemptGuardTest {

    private var now = 0L
    private val guard = AttemptGuard(maxFailures = 3, lockoutMs = 30_000L, clock = { now })

    @Test
    fun `allows tries until the limit`() {
        repeat(2) { guard.recordFailure() }
        assertEquals(0L, guard.remainingLockMs())
    }

    @Test
    fun `pauses after too many wrong tries, then allows one more`() {
        repeat(3) { guard.recordFailure() }
        assertEquals(30_000L, guard.remainingLockMs())
        now += 10_000L
        assertEquals(20_000L, guard.remainingLockMs())
        now += 20_000L
        assertEquals(0L, guard.remainingLockMs())
        // Still wrong: pause again at once.
        guard.recordFailure()
        assertEquals(30_000L, guard.remainingLockMs())
    }

    @Test
    fun `a right answer starts again`() {
        repeat(3) { guard.recordFailure() }
        guard.recordSuccess()
        assertEquals(0L, guard.remainingLockMs())
        repeat(2) { guard.recordFailure() }
        assertEquals(0L, guard.remainingLockMs())
    }
}
