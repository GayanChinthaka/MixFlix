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
}
