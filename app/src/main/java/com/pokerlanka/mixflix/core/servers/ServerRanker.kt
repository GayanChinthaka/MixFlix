package com.pokerlanka.mixflix.core.servers

/** How the player orders the servers it tries. Chosen in Settings > Servers. */
enum class ServerMode {
    /** Weighs how often a server works against how fast it finds the video. */
    BEST,

    /** The servers that worked most often first. */
    STABLE,

    /** The servers that found the video fastest first. */
    FASTEST,

    /** The server the viewer chose first, then the rest as in [BEST]. */
    MANUAL
}

object ServerRanker {

    /** Time assumed for a server that has not found a video yet, so it sorts after quick ones. */
    const val UNKNOWN_MS = 12_000L

    /** Below this success rate, a server is not counted as fast however quick it was. */
    private const val FAST_MIN_RATE = 0.5

    /**
     * [servers] in the order to try them. The list's own order breaks ties, so with no
     * statistics yet the order in servers.json is kept. Servers that keep failing go last
     * for a while (see [ServerStats.isResting]).
     */
    fun rank(
        servers: List<StreamServer>,
        stats: Map<String, ServerStats>,
        mode: ServerMode,
        manualId: String? = null,
        now: Long = System.currentTimeMillis()
    ): List<StreamServer> {
        val statsOf = { s: StreamServer -> stats[s.id] ?: ServerStats() }
        val (resting, ready) = servers.partition { statsOf(it).isResting(now) }
        val ordered = when (mode) {
            ServerMode.BEST, ServerMode.MANUAL -> ready.sortedByDescending { score(statsOf(it)) }
            ServerMode.STABLE -> ready.sortedWith(
                compareByDescending<StreamServer> { statsOf(it).successRate }
                    .thenByDescending { statsOf(it).attempts }
                    .thenBy { speedMs(statsOf(it)) }
            )
            ServerMode.FASTEST -> ready.sortedWith(
                compareBy<StreamServer> { if (statsOf(it).successRate >= FAST_MIN_RATE) 0 else 1 }
                    .thenBy { if (slowVideo(statsOf(it))) 1 else 0 }
                    .thenBy { speedMs(statsOf(it)) }
                    .thenByDescending { statsOf(it).successRate }
            )
        } + resting
        if (mode != ServerMode.MANUAL || manualId == null) return ordered
        val chosen = servers.firstOrNull { it.id == manualId } ?: return ordered
        return listOf(chosen) + (ordered - chosen)
    }

    /**
     * Success rate, lowered for slow servers: one that takes 12 s scores half of an instant one.
     * A video measured to download too slowly for 720p halves it again.
     */
    fun score(stats: ServerStats): Double =
        stats.successRate / (1.0 + speedMs(stats) / 12_000.0) * (if (slowVideo(stats)) 0.5 else 1.0)

    /** The server test measured its video downloading too slowly for 720p. */
    private fun slowVideo(stats: ServerStats): Boolean = stats.averageKbps in 1 until ServerHealth.SLOW_KBPS

    private fun speedMs(stats: ServerStats): Long = if (stats.successes > 0) stats.averageMs else UNKNOWN_MS
}
