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

    @Test fun thrillerRanksOriginalBeforeAnniversaryEditions() {
        // The live iTunes order for "Michael Jackson Thriller": the original carries the
        // motion artwork, and the anniversary editions stay as fallbacks behind it.
        val candidates = listOf(
            AppleAlbumCandidate(269572838L, "Michael Jackson", "Thriller"),
            AppleAlbumCandidate(1641780996L, "Michael Jackson", "Thriller 40"),
            AppleAlbumCandidate(273048762L, "Michael Jackson", "Thriller (25th Anniversary) [Deluxe Edition]"),
            AppleAlbumCandidate(559334659L, "Michael Jackson", "Bad"),
        )
        assertEquals(
            listOf(269572838L, 273048762L, 1641780996L),
            rankAppleCandidates(candidates, "Michael Jackson", "Thriller").map { it.id },
        )
    }

    @Test fun shortArtistNamesAndSinglesMatch() {
        // Two-letter artists used to match nothing; "- Single" used to break the album name.
        assertEquals(
            1664119641L,
            pickAppleAlbumId(
                listOf(AppleAlbumCandidate(1664119641L, "U2", "Songs of Surrender")),
                "U2", "Songs of Surrender",
            ),
        )
        assertEquals(
            1670412644L,
            pickAppleAlbumId(listOf(AppleAlbumCandidate(1670412644L, "NF", "HOPE")), "NF", "HOPE"),
        )
        assertEquals(
            1489975831L,
            pickAppleAlbumId(
                listOf(AppleAlbumCandidate(1489975831L, "Dua Lipa", "Future Nostalgia - Single")),
                "Dua Lipa", "Future Nostalgia",
            ),
        )
    }

    @Test fun commaAndAmpersandArtistsMatch() {
        assertEquals(
            1789446415L,
            pickAppleAlbumId(
                listOf(AppleAlbumCandidate(1789446415L, "Tyler, The Creator", "CHROMAKOPIA")),
                "Tyler, The Creator", "Chromakopia",
            ),
        )
        assertEquals(
            1L,
            pickAppleAlbumId(
                listOf(AppleAlbumCandidate(1L, "Elton John & Dua Lipa", "Cold Heart (PNAU Remix) - Single")),
                "Dua Lipa", "Cold Heart (PNAU Remix)",
            ),
        )
    }

    @Test fun parsesCatalogSearchCandidates() {
        val body = """{"results":{"albums":{"data":[
            {"id":"1739079974","attributes":{"artistName":"Charli xcx","name":"BRAT"}},
            {"id":"x","attributes":{"artistName":"No","name":"Id"}}]}}}"""
        val candidates = parseCatalogCandidates(body)
        assertEquals(1, candidates.size)
        assertEquals(1739079974L, candidates[0].id)
        assertEquals("BRAT", candidates[0].album)
    }

    @Test fun parsesSearchCandidates() {
        val body = """{"results":[
            {"collectionId":1736268215,"artistName":"Taylor Swift","collectionName":"THE TORTURED POETS DEPARTMENT"},
            {"artistName":"No Id","collectionName":"x"}]}"""
        val candidates = parseAlbumCandidates(body)
        assertEquals(1, candidates.size)
        assertEquals(1736268215L, candidates[0].id)
    }

    @Test fun diagnosticTextNamesAlbumAndOutcome() {
        assertEquals(
            "Last motion lookup: Michael Jackson – Thriller: motion found.",
            motionDiagnosticText("Michael Jackson", "Thriller", "motion found"),
        )
        assertEquals(
            "Last motion lookup: ? – ?: no album metadata.",
            motionDiagnosticText("", "", "no album metadata"),
        )
    }
}
