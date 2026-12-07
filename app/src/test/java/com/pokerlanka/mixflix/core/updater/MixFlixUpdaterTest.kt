package com.pokerlanka.mixflix.core.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MixFlixUpdaterTest {

    private val base = "https://github.com/GayanChinthaka/MixFlix/releases/download/v3.0.0"

    @Test
    fun takesTheReleaseApkEvenWhenTheDebugOneIsListedFirst() {
        // The order GitHub gave for v3.0.0.
        val files = listOf(
            "checksums-sha256.txt" to "$base/checksums-sha256.txt",
            "MixFlix-v3.0.0-debug.apk" to "$base/MixFlix-v3.0.0-debug.apk",
            "MixFlix-v3.0.0-release.apk" to "$base/MixFlix-v3.0.0-release.apk"
        )
        assertEquals("$base/MixFlix-v3.0.0-release.apk", MixFlixUpdater.pickReleaseApk(files))
    }

    @Test
    fun neverOffersADebugApk() {
        assertNull(MixFlixUpdater.pickReleaseApk(listOf("MixFlix-v3.0.0-debug.apk" to "$base/MixFlix-v3.0.0-debug.apk")))
        assertNull(MixFlixUpdater.pickReleaseApk(listOf("checksums-sha256.txt" to "$base/checksums-sha256.txt")))
    }

    @Test
    fun anApkWithoutABuildTypeInItsNameStillCounts() {
        assertEquals("$base/MixFlix-v3.1.0.apk", MixFlixUpdater.pickReleaseApk(listOf("MixFlix-v3.1.0.apk" to "$base/MixFlix-v3.1.0.apk")))
    }
}
