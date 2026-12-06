package com.pokerlanka.mixflix.core.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingGuardTest {

    private var now = 0L
    private val guard = PairingGuard(clock = { now })

    @Test
    fun locksAfterTenWrongPinsAndUnlocksAfterAMinute() {
        repeat(9) { guard.recordFailure() }
        assertFalse(guard.isLocked())
        guard.recordFailure()
        assertTrue(guard.isLocked())

        now += PairingGuard.LOCKOUT_MS - 1
        assertTrue(guard.isLocked())
        now += 1
        assertFalse(guard.isLocked())
    }

    @Test
    fun oldFailuresDoNotCount() {
        repeat(9) { guard.recordFailure() }
        now += PairingGuard.WINDOW_MS + 1
        guard.recordFailure()
        assertFalse(guard.isLocked())
    }

    @Test
    fun successResetsTheCount() {
        repeat(9) { guard.recordFailure() }
        guard.recordSuccess()
        guard.recordFailure()
        assertFalse(guard.isLocked())
    }
}
