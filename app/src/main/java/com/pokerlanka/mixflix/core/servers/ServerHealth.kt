package com.pokerlanka.mixflix.core.servers

/** What kind of server one is on this device, from what it did there. Shown in Settings > Servers. */
enum class ServerHealth {
    /** Never tried here. */
    UNTESTED,

    /** Never found a video, or failed several times in a row just now. */
    DOWN,

    /** Found the video in fewer than [ServerHealth.RELIABLE_RATE] of its tries. */
    UNRELIABLE,

    /** Works, but takes long to find the video or the video downloads slowly. */
    SLOW,

    /** Works, and is quick enough for HD video. */
    GOOD;

    companion object {
        /** Below this share of tries that found the video, a server is unreliable. */
        const val RELIABLE_RATE = 0.6

        /** Slower than this, a video downloads too slowly for 720p and stops to load. */
        const val SLOW_KBPS = 2_500L

        /** A server that takes longer than this to find the video is slow to start. */
        const val SLOW_FIND_MS = 10_000L

        fun of(stats: ServerStats?, now: Long = System.currentTimeMillis()): ServerHealth = when {
            stats == null || stats.attempts == 0 -> UNTESTED
            stats.successes == 0 || stats.isResting(now) -> DOWN
            stats.hitRate < RELIABLE_RATE -> UNRELIABLE
            isSlow(stats) -> SLOW
            else -> GOOD
        }

        /** True when the video downloads too slowly, as far as it was measured, or is slow to be found. */
        fun isSlow(stats: ServerStats): Boolean =
            (stats.averageKbps in 1 until SLOW_KBPS) || (stats.successes > 0 && stats.averageMs > SLOW_FIND_MS)

        /**
         * The fastest server: the first that works well in the order [ServerMode.FASTEST] gives.
         * Null when none does.
         */
        fun fastest(servers: List<StreamServer>, stats: Map<String, ServerStats>, now: Long = System.currentTimeMillis()): StreamServer? =
            ServerRanker.rank(servers, stats, ServerMode.FASTEST, now = now)
                .firstOrNull { of(stats[it.id], now) == GOOD }

        /**
         * The most reliable server: the first in the order [ServerMode.STABLE] gives that was
         * tried at least twice and is not down. Null when none is.
         */
        fun mostReliable(servers: List<StreamServer>, stats: Map<String, ServerStats>, now: Long = System.currentTimeMillis()): StreamServer? =
            ServerRanker.rank(servers, stats, ServerMode.STABLE, now = now)
                .firstOrNull { s -> stats[s.id]?.let { it.attempts >= 2 && of(it, now) != DOWN } == true }
    }
}
