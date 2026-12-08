package com.pokerlanka.mixflix.core.player

/** Where the video the player is given comes from. */
enum class StreamSource {
    /** Found by this device on one of its servers. */
    ONLINE,

    /** An address a paired phone found and sent to this TV. No server here gave it. */
    PHONE,

    /** A video downloaded to this device. */
    DOWNLOAD
}
