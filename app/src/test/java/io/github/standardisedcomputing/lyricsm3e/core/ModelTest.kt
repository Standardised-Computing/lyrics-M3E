package io.github.standardisedcomputing.lyricsm3e.core

import io.github.standardisedcomputing.lyricsm3e.core.model.LyricLine
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricWord
import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import org.junit.Assert.assertThrows
import org.junit.Test

class ModelTest {

    @Test
    fun `track rejects blank title and negative duration`() {
        assertThrows(IllegalArgumentException::class.java) {
            Track(title = " ", artist = "a", packageName = "p")
        }
        assertThrows(IllegalArgumentException::class.java) {
            Track(title = "t", artist = "a", durationMs = -1, packageName = "p")
        }
    }

    @Test
    fun `lyric line rejects negative start and end before start`() {
        assertThrows(IllegalArgumentException::class.java) { LyricLine(startMs = -1, text = "x") }
        assertThrows(IllegalArgumentException::class.java) { LyricLine(startMs = 10, endMs = 9, text = "x") }
    }

    @Test
    fun `lyric word rejects end before start`() {
        assertThrows(IllegalArgumentException::class.java) {
            LyricWord(text = "x", startMs = 5, endMs = 4)
        }
    }
}
