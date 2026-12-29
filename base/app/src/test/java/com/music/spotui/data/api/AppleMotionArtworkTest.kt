package com.music.spotui.data.api

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppleMotionArtworkTest {
    @Test fun picksTheAlbumByTheSameArtist() {
        val candidates = listOf(
            AppleAlbumCandidate(1L, "Someone Else", "eternal sunshine"),
            AppleAlbumCandidate(2L, "Ariana Grande", "eternal sunshine (deluxe)"),
            AppleAlbumCandidate(3L, "Ariana Grande", "Positions"),
        )
        assertEquals(2L, pickAppleAlbumId(candidates, "Ariana Grande", "eternal sunshine"))
    }

    @Test fun exactAlbumBeatsEditionAndStrangersAreRejected() {
        val candidates = listOf(
            AppleAlbumCandidate(1L, "Taylor Swift", "THE TORTURED POETS DEPARTMENT: THE ANTHOLOGY"),
            AppleAlbumCandidate(2L, "Taylor Swift", "THE TORTURED POETS DEPARTMENT"),
        )
        assertEquals(2L, pickAppleAlbumId(candidates, "Taylor Swift", "The Tortured Poets Department"))
        assertNull(pickAppleAlbumId(candidates, "Beyoncé", "Renaissance"))
    }

    @Test fun normalizesAccentsAndPunctuation() {
        assertEquals("beyonce renaissance", normalizeAppleName("Beyoncé — Renaissance!"))
        assertEquals("hit me hard and soft", normalizeAppleName("HIT ME HARD AND SOFT"))
    }

    @Test fun parsesMotionStreamsAndMissingArtwork() {
        val body = """{"data":[{"attributes":{"name":"x","editorialVideo":{
            "motionDetailSquare":{"video":"https://example.com/square.m3u8"},
            "motionDetailTall":{"video":"https://example.com/tall.m3u8"}}}}]}"""
        val art = parseEditorialVideo(body)
        assertEquals("https://example.com/square.m3u8", art?.url(tall = false))
        assertEquals("https://example.com/tall.m3u8", art?.url(tall = true))
        assertNull(parseEditorialVideo("""{"data":[{"attributes":{"name":"x"}}]}"""))
        assertNull(parseEditorialVideo("""{"data":[]}"""))
    }

    @Test fun tallFallsBackToSquare() {
        val art = MotionArtwork("https://example.com/square.m3u8", null)
        assertEquals("https://example.com/square.m3u8", art.url(tall = true))
    }

    @Test fun picksOnlyTheValidWebPlayToken() {
        fun jwt(kid: String, exp: Long): String {
            val enc = Base64.getUrlEncoder().withoutPadding()
            val head = enc.encodeToString("""{"kid":"$kid"}""".toByteArray())
            val body = enc.encodeToString("""{"exp":$exp}""".toByteArray())
            return "$head.$body.signature"
        }
        val bundle = "a=${jwt("OtherKid", 9_999_999_999L)} b=${jwt("WebPlayKid", 1_000L)} c=${jwt("WebPlayKid", 9_999_999_999L)}"
        assertEquals(jwt("WebPlayKid", 9_999_999_999L), pickWebPlayToken(bundle, nowSec = 2_000L))
        assertNull(pickWebPlayToken("no tokens here", nowSec = 2_000L))
    }

    @Test fun parsesSearchCandidates() {
        val body = """{"results":[
            {"collectionId":1736268215,"artistName":"Taylor Swift","collectionName":"THE TORTURED POETS DEPARTMENT"},
            {"artistName":"No Id","collectionName":"x"}]}"""
        val candidates = parseAlbumCandidates(body)
        assertEquals(1, candidates.size)
        assertEquals(1736268215L, candidates[0].id)
    }
}
