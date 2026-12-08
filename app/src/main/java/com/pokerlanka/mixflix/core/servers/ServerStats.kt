package com.pokerlanka.mixflix.core.servers

/**
 * What one server did on this device: how often it found a video, and how fast. The player
 * and the server test in Settings record it; the ranking in [ServerRanker] reads it.
 */
data class ServerStats(
    val attempts: Int = 0,
    val successes: Int = 0,
    /** Failures since the last success. */
    val failuresInRow: Int = 0,
    /** Time to find the video, averaged with more weight on recent tries. 0 until a success. */
    val averageMs: Long = 0,
    val lastSuccessAt: Long = 0,
    val lastFailureAt: Long = 0
) {
    /** Share of tries that found a video, counting one imagined success and one failure so a new server sits at 50%. */
    val successRate: Double get() = (successes + 1.0) / (attempts + 2.0)

    fun afterSuccess(ms: Long, now: Long): ServerStats = copy(
        attempts = attempts + 1,
        successes = successes + 1,
        failuresInRow = 0,
        averageMs = if (successes == 0) ms else (averageMs * (1 - RECENT_WEIGHT) + ms * RECENT_WEIGHT).toLong(),
        lastSuccessAt = now
    )

    fun afterFailure(now: Long): ServerStats = copy(
        attempts = attempts + 1,
        failuresInRow = failuresInRow + 1,
        lastFailureAt = now
    )

    /** True while a server that keeps failing is rested: it is tried last until the rest is over. */
    fun isResting(now: Long): Boolean =
        failuresInRow >= REST_AFTER_FAILURES && now - lastFailureAt < REST_MS

    companion object {
        private const val RECENT_WEIGHT = 0.3
        const val REST_AFTER_FAILURES = 3
        const val REST_MS = 30 * 60 * 1000L
    }
}
