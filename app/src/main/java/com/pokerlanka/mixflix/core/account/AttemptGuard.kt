package com.pokerlanka.mixflix.core.account

import android.os.SystemClock

/**
 * Limits wrong guesses of a profile PIN or the account PIN. After [maxFailures] wrong tries
 * in a row, the next try must wait [lockoutMs]; each wrong try after that waits again.
 * A right answer starts the count again.
 */
class AttemptGuard(
    private val maxFailures: Int = 5,
    private val lockoutMs: Long = 30_000L,
    private val clock: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private var failures = 0
    private var lockedUntil = 0L

    /** Milliseconds left before another try is allowed; 0 when a try is allowed now. */
    @Synchronized
    fun remainingLockMs(): Long = (lockedUntil - clock()).coerceAtLeast(0L)

    @Synchronized
    fun recordFailure() {
        failures++
        if (failures >= maxFailures) lockedUntil = clock() + lockoutMs
    }

    @Synchronized
    fun recordSuccess() {
        failures = 0
        lockedUntil = 0L
    }
}
