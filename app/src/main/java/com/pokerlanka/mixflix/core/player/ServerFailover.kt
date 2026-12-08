package com.pokerlanka.mixflix.core.player

/** What happened on a server in this play session. A server with no status is not tried yet. */
enum class ServerStatus { WORKED, FAILED, TIMED_OUT }

/** What the player does when a server has found no stream within the load timeout. */
enum class TimeoutAction {
    /** Keep the server loading and let the viewer wait, pick another server or stop. */
    ASK,

    /** Move on to the next server, as older versions did. */
    AUTO_SWITCH
}

object ServerFailover {

    /**
     * The server to try after [current]: the first one after it with no status, wrapping
     * around to the start of the list. Null when every other server has been tried.
     */
    fun nextUntried(current: Int, count: Int, statuses: Map<Int, ServerStatus>): Int? =
        (1 until count).asSequence()
            .map { (current + it) % count }
            .firstOrNull { it !in statuses }

    /**
     * The servers to load at once: [loading], topped up to [want] with servers that are not
     * tried yet, taken in list order from [from] and wrapping around. The player loads up to
     * three servers side by side and keeps the first that finds the video.
     */
    fun fillRace(from: Int, count: Int, statuses: Map<Int, ServerStatus>, loading: List<Int>, want: Int): List<Int> {
        if (count <= 0) return loading
        val added = (0 until count).asSequence()
            .map { (from + it) % count }
            .filter { it !in statuses && it !in loading }
            .take((want - loading.size).coerceAtLeast(0))
            .toList()
        return loading + added
    }
}
