package com.music.spotui.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppleArtistLogoTest {
    @Test
    fun `logo template becomes a transparent png at 800 wide`() {
        val body = """
            {"data":[{"id":"1171544097","attributes":{"name":"Corey Kent","editorialArtwork":{
              "musicContentColorLogoTrimmed":{"width":1374,"height":960,
                "url":"https://is1-ssl.mzstatic.com/image/thumb/Features/v4/66/logo.png/{w}x{h}bb.jpg"}}}}]}
        """.trimIndent()
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/Features/v4/66/logo.png/800x558bb.png",
            parseArtistLogoUrl(body),
        )
    }

    @Test
    fun `artist without a logo gives null`() {
        val body = """
            {"data":[{"id":"32940","attributes":{"name":"Michael Jackson","editorialArtwork":{
              "bannerUber":{"width":4320,"height":1080,"url":"https://example.com/{w}x{h}sr.jpg"}}}}]}
        """.trimIndent()
        assertNull(parseArtistLogoUrl(body))
        assertNull(parseArtistLogoUrl("""{"data":[{"attributes":{"name":"X"}}]}"""))
    }

    @Test
    fun `artist search picks the exact name match`() {
        val body = """
            {"results":{"artists":{"data":[
              {"id":"1","attributes":{"name":"Corey (Wolf St) Kent"}},
              {"id":"1171544097","attributes":{"name":"Corey Kent"}}]}}}
        """.trimIndent()
        assertEquals("1171544097", pickAppleArtistId(body, "Corey Kent"))
        assertNull(pickAppleArtistId(body, "Someone Else"))
    }
}
