package io.github.standardisedcomputing.lyricsm3e.playback

import io.github.standardisedcomputing.lyricsm3e.core.model.PlaybackStatus
import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.playback.model.PlaybackActions
import io.github.standardisedcomputing.lyricsm3e.playback.model.PlaybackSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackReducerTest {

    private val trackA = Track("Song A", "Artist", durationMs = 200_000, packageName = "com.spotify.music")
    private val trackB = Track("Song B", "Artist", durationMs = 180_000, packageName = "com.spotify.music")

    @Test
    fun `state re-anchors position sample time and speed`() {
        val snapshot = PlaybackReducer.reduce(
            PlaybackSnapshot(),
            PlaybackEvent.State(PlaybackStatus.PLAYING, 42_000L, 0f, PlaybackActions.PLAY),
            nowElapsedMs = 7_500L,
        )
        assertEquals(42_000L, snapshot.positionMs)
        assertEquals(7_500L, snapshot.sampledAtElapsedMs)
        assertEquals(1f, snapshot.speed) // non-positive speed while playing means 1x
        assertTrue(snapshot.available)
        assertTrue(snapshot.supports(PlaybackActions.PLAY))
        assertFalse(snapshot.supports(PlaybackActions.SEEK_TO))
    }

    @Test
    fun `new track metadata resets position, repeat metadata keeps it`() {
        var snapshot = PlaybackReducer.reduce(PlaybackSnapshot(), PlaybackEvent.Metadata(trackA), 100L)
        snapshot = PlaybackReducer.reduce(
            snapshot,
            PlaybackEvent.State(PlaybackStatus.PLAYING, 30_000L, 1f, 0L),
            200L,
        )
        val same = PlaybackReducer.reduce(snapshot, PlaybackEvent.Metadata(trackA), 300L)
        assertEquals(30_000L, same.positionMs)

        val changed = PlaybackReducer.reduce(snapshot, PlaybackEvent.Metadata(trackB), 400L)
        assertEquals(trackB, changed.track)
        assertEquals(0L, changed.positionMs)
        assertEquals(400L, changed.sampledAtElapsedMs)
    }

    @Test
    fun `session destroyed clears only the matching package`() {
        val snapshot = PlaybackSnapshot(track = trackA, available = true)
        val other = PlaybackReducer.reduce(
            snapshot,
            PlaybackEvent.SessionDestroyed("com.other.music"),
            100L,
        )
        assertEquals(snapshot, other)

        val cleared = PlaybackReducer.reduce(snapshot, PlaybackEvent.SessionDestroyed(trackA.packageName), 100L)
        assertEquals(PlaybackSnapshot(), cleared)
    }

    @Test
    fun `paused state has zero effective speed`() {
        val snapshot = PlaybackReducer.reduce(
            PlaybackSnapshot(),
            PlaybackEvent.State(PlaybackStatus.PAUSED, 5_000L, 0f, 0L),
            1_000L,
        )
        assertEquals(0f, snapshot.speed)
        assertEquals(PlaybackStatus.PAUSED, snapshot.status)
    }
}
