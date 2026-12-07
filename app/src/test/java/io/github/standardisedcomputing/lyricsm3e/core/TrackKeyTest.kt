package io.github.standardisedcomputing.lyricsm3e.core

import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.core.model.normalizeKeyPart
import io.github.standardisedcomputing.lyricsm3e.core.model.trackKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackKeyTest {

    private fun track(
        title: String,
        artist: String,
        durationMs: Long? = null,
    ) = Track(title = title, artist = artist, durationMs = durationMs, packageName = "com.spotify.music")

    @Test
    fun `strips diacritics and punctuation`() {
        assertEquals("beyonce", normalizeKeyPart("Beyoncé!"))
        assertEquals("tom and jerry", normalizeKeyPart("Tom & Jerry"))
    }

    @Test
    fun `removes featured artist suffixes`() {
        assertEquals(
            "song title",
            normalizeKeyPart("Song Title (feat. Guest Artist)"),
        )
        assertEquals(trackKey(track("Song", "Artist")), trackKey(track("Song feat. Guest", "Artist")))
        assertEquals(trackKey(track("Song", "Artist")), trackKey(track("Song", "Artist featuring Guest")))
    }

    @Test
    fun `removes bracketed qualifiers`() {
        assertEquals(
            trackKey(track("Song Title", "Artist")),
            trackKey(track("Song Title [Remastered 2011]", "Artist")),
        )
    }

    @Test
    fun `duration in whole seconds is part of key`() {
        assertEquals("artist|song|213", trackKey(track("Song", "Artist", durationMs = 213_499)))
        assertTrue(trackKey(track("Song", "Artist")) != trackKey(track("Song", "Artist", durationMs = 213_000)))
    }

    @Test
    fun `preserves CJK text`() {
        assertEquals("東京事変", normalizeKeyPart("東京事変"))
        assertEquals("샤이니", normalizeKeyPart("샤이니"))
    }
}
