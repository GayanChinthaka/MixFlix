package com.pokerlanka.mixflix.core.servers

import com.pokerlanka.mixflix.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ServerListTest {

    @Test
    fun `the app's own servers json is valid and every entry is usable`() {
        val text = File("src/main/assets/servers.json").readText()
        val raw = Regex("\"id\"\\s*:").findAll(text).count()
        val list = ServerList.parse(text)
        assertNotNull(list)
        assertEquals("every entry in the file must parse", raw, list!!.servers.size)
        list.servers.forEach { s ->
            assertTrue("${s.id} plays movies", s.supports(MediaType.MOVIE))
            assertTrue("${s.id} plays TV", s.supports(MediaType.TV))
        }
    }

    @Test
    fun `templates are filled with the title`() {
        val s = StreamServer(
            id = "vidfast", name = "VidFast",
            movie = "https://vidfast.vc/movie/{id}?autoPlay=true",
            tv = "https://vidfast.vc/tv/{id}/{season}/{episode}"
        )
        assertEquals("https://vidfast.vc/movie/550?autoPlay=true", s.urlFor(MediaType.MOVIE, 550))
        assertEquals("https://vidfast.vc/tv/1399/2/7", s.urlFor(MediaType.TV, 1399, 2, 7))
    }

    @Test
    fun `a server without a TV template cannot play TV`() {
        val s = StreamServer(id = "a", name = "A", movie = "https://a.example/movie/{id}")
        assertNull(s.forTitle(MediaType.TV, 1, 1, 1))
        assertNotNull(s.forTitle(MediaType.MOVIE, 1))
    }

    @Test
    fun `broken entries are left out and a list with none usable is refused`() {
        val json = """
            {"version": 3, "servers": [
              {"id": "ok", "name": "OK", "movie": "https://ok.example/movie/{id}"},
              {"id": "no-name", "movie": "https://x.example/movie/{id}"},
              {"id": "no-id-placeholder", "name": "X", "movie": "https://x.example/movie/550"},
              {"id": "http", "name": "X", "movie": "http://x.example/movie/{id}"},
              {"id": "tv-without-episode", "name": "X", "tv": "https://x.example/tv/{id}/{season}"},
              {"id": "off", "name": "Off", "movie": "https://off.example/movie/{id}", "enabled": false},
              {"id": "ok", "name": "Duplicate", "movie": "https://dup.example/movie/{id}"},
              null
            ]}
        """
        val list = ServerList.parse(json)!!
        assertEquals(3, list.version)
        assertEquals(listOf("ok"), list.servers.map { it.id })
        assertEquals("OK", list.servers.single().name)

        assertNull(ServerList.parse("""{"version": 1, "servers": []}"""))
        assertNull(ServerList.parse("""{"servers": [{"id": "a", "name": "A", "movie": "https://a.example/{id}"}]}"""))
        assertNull(ServerList.parse("<html>404</html>"))
        assertNull(ServerList.parse(""))
    }

    @Test
    fun `the page may move to its own host and the listed ones only`() {
        val s = StreamServer(
            id = "vidfast", name = "VidFast",
            movie = "https://vidfast.pro/movie/{id}", hosts = listOf("vidfast.vc")
        ).forTitle(MediaType.MOVIE, 550)!!
        assertTrue(s.allowsHost("vidfast.pro"))
        assertTrue(s.allowsHost("www.vidfast.pro"))
        assertTrue(s.allowsHost("vidfast.vc"))
        assertTrue(s.allowsHost("cdn.vidfast.vc"))
        assertFalse(s.allowsHost("ads.example"))
        assertFalse(s.allowsHost("notvidfast.vc"))
    }
}
