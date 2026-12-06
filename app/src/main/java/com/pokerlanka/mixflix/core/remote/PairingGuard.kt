package com.pokerlanka.mixflix.core.remote

import android.os.SystemClock

/**
 * Limits wrong pairing-PIN guesses on the TV, so a device on the same Wi-Fi can't try all
 * one million PINs. A connection is closed after [PER_CONNECTION_LIMIT] wrong PINs, and after
 * [GLOBAL_LIMIT] wrong PINs within [WINDOW_MS] from any phone, pairing pauses for [LOCKOUT_MS].
 */
class PairingGuard(private val clock: () -> Long = { SystemClock.elapsedRealtime() }) {

    private val recentFailures = ArrayDeque<Long>()
    private var lockedUntil = 0L

    @Synchronized
    fun isLocked(): Boolean = clock() < lockedUntil

    @Synchronized
    fun recordFailure() {
        val now = clock()
        recentFailures.addLast(now)
        while (recentFailures.isNotEmpty() && now - recentFailures.first() > WINDOW_MS) {
            recentFailures.removeFirst()
        }
        if (recentFailures.size >= GLOBAL_LIMIT) {
            lockedUntil = now + LOCKOUT_MS
            recentFailures.clear()
        }
    }

    @Synchronized
    fun recordSuccess() {
        recentFailures.clear()
    }

    companion object {
        const val PER_CONNECTION_LIMIT = 5
        const val GLOBAL_LIMIT = 10
        const val WINDOW_MS = 10 * 60 * 1000L
        const val LOCKOUT_MS = 60 * 1000L
    }
}
