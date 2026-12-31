package com.music.spotui.data.api

import org.junit.Assert.assertEquals
import org.junit.Test

class AppleAlbumDescriptionTest {
    @Test fun standardNotesWinOverShort() {
        val body = """{"data":[{"attributes":{"editorialNotes":{"short":"One liner.","standard":"The full text."}}}]}"""
        assertEquals("The full text.", parseEditorialNotes(body))
    }

    @Test fun shortNotesWhenNoStandard() {
        val body = """{"data":[{"attributes":{"editorialNotes":{"short":"One liner."}}}]}"""
        assertEquals("One liner.", parseEditorialNotes(body))
    }

    @Test fun noNotesMeansNoDescription() {
        assertEquals("", parseEditorialNotes("""{"data":[{"attributes":{}}]}"""))
        assertEquals("", parseEditorialNotes("""{"data":[]}"""))
    }

    @Test fun markupIsCleanedForDisplay() {
        assertEquals("A & B\n\nNext 'line'", cleanAppleDescription("<p>A &amp; B</p><p>Next &#39;line&#39;</p>"))
    }

    @Test fun catalogSearchCarriesTheDescription() {
        val body = """{"results":{"albums":{"data":[{"id":"269572838","attributes":{"artistName":"Michael Jackson","name":"Thriller","editorialNotes":{"standard":"Neun Songs."}}}]}}}"""
        val candidate = parseCatalogCandidates(body).single()
        assertEquals("Neun Songs.", candidate.description)
    }
}
