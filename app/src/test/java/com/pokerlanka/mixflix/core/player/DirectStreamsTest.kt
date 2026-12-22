package com.pokerlanka.mixflix.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DirectStreamsTest {

    private fun page(fullHd: Boolean) = """
        <script>
        window.video = {"id":278688}
        window.masterPlaylist = {
            params: {
                'token': '67b6d2591be18e741ea6a304ff9393a0',
                'expires': '1803104401',
                'asn': '',
            },
            url: 'https://vixsrc.to/playlist/278688',
        }
        window.canPlayFHD = $fullHd
        window.thumbnailsUrl = 'https://example.net/thumbnails.vtt'
        </script>
    """.trimIndent()

    @Test
    fun readsThePlaylistWithItsToken() {
        assertEquals(
            "https://vixsrc.to/playlist/278688?token=67b6d2591be18e741ea6a304ff9393a0&expires=1803104401&lang=en",
            DirectStreams.vixsrcPlaylist(page(fullHd = false))
        )
    }

    @Test
    fun asksForFullHdWhenThePageAllowsIt() {
        assertEquals(
            "https://vixsrc.to/playlist/278688?token=67b6d2591be18e741ea6a304ff9393a0&expires=1803104401&h=1&lang=en",
            DirectStreams.vixsrcPlaylist(page(fullHd = true))
        )
    }

    @Test
    fun nothingWithoutAPlaylist() {
        assertNull(DirectStreams.vixsrcPlaylist("<title>An Error Occurred: Gone</title>"))
    }

    @Test
    fun nothingWithoutAToken() {
        assertNull(DirectStreams.vixsrcPlaylist(page(fullHd = false).replace("67b6d2591be18e741ea6a304ff9393a0", "")))
    }
}
