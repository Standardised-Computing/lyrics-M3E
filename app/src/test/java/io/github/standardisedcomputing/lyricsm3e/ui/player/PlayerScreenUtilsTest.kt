package io.github.standardisedcomputing.lyricsm3e.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerScreenUtilsTest {

    @Test
    fun `formatPlaybackTime returns 0-00 for zero and negative values`() {
        assertEquals("0:00", formatPlaybackTime(0L))
        assertEquals("0:00", formatPlaybackTime(-1L))
        assertEquals("0:00", formatPlaybackTime(-65_000L))
    }

    @Test
    fun `formatPlaybackTime floors sub-second values`() {
        assertEquals("0:00", formatPlaybackTime(999L))
        assertEquals("1:05", formatPlaybackTime(65_999L))
    }

    @Test
    fun `formatPlaybackTime formats minutes and zero-padded seconds`() {
        assertEquals("1:05", formatPlaybackTime(65_000L))
        assertEquals("10:00", formatPlaybackTime(600_000L))
    }
}
