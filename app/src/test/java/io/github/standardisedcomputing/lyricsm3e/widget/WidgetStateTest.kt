package io.github.standardisedcomputing.lyricsm3e.widget

import io.github.standardisedcomputing.lyricsm3e.core.model.LyricLine
import io.github.standardisedcomputing.lyricsm3e.core.model.Lyrics
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricsFormat
import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.core.model.trackKey
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetStateTest {

    private val track = Track("Song", "Artist", durationMs = 200_000L, packageName = "com.spotify.music")
    private val key = trackKey(track)

    private fun lyrics(
        synced: Boolean = true,
        lyricKey: String = key,
        lineCount: Int = 6,
    ) = Lyrics(
        id = "lrclib:1",
        trackKey = lyricKey,
        source = "lrclib",
        format = if (synced) LyricsFormat.LRC else LyricsFormat.PLAIN_TEXT,
        isSynced = synced,
        lines = (0 until lineCount).map { index ->
            LyricLine(startMs = index * 1_000L, text = "line $index")
        },
    )

    private fun reduce(
        activeIndex: Int = 2,
        stateLyrics: Lyrics? = lyrics(),
        lineCount: Int = 5,
        available: Boolean = true,
        loading: Boolean = false,
    ) = WidgetStateReducer.reduce(
        track = track,
        lyrics = stateLyrics,
        activeIndex = activeIndex,
        isPlaying = true,
        isLoading = loading,
        playbackAvailable = available,
        themeMode = WidgetThemeMode.SYSTEM,
        lineCount = lineCount,
        expectedTrackKey = key,
    )

    @Test
    fun `window centres on active line`() {
        val state = reduce(activeIndex = 2, lineCount = 5)
        assertEquals(listOf("line 0", "line 1"), state.previousLines)
        assertEquals("line 2", state.currentLine)
        assertEquals(listOf("line 3", "line 4"), state.nextLines)
        assertTrue(state.hasLyrics)
    }

    @Test
    fun `window clamps at start and end`() {
        val start = reduce(activeIndex = 0, lineCount = 5)
        assertEquals(emptyList<String>(), start.previousLines)
        assertEquals("line 0", start.currentLine)
        assertEquals(listOf("line 1", "line 2"), start.nextLines)

        val end = reduce(activeIndex = 5, lineCount = 5)
        assertEquals(listOf("line 3", "line 4"), end.previousLines)
        assertEquals(emptyList<String>(), end.nextLines)
    }

    @Test
    fun `before first timestamp shows opening lines as upcoming`() {
        val state = reduce(activeIndex = -1, lineCount = 3)
        assertNull(state.currentLine)
        assertEquals(listOf("line 0", "line 1", "line 2"), state.nextLines)
    }

    @Test
    fun `unsynchronised lyrics have no current line`() {
        val state = reduce(stateLyrics = lyrics(synced = false), lineCount = 3)
        assertNull(state.currentLine)
        assertTrue(state.hasLyrics)
        assertEquals(listOf("line 0", "line 1", "line 2"), state.nextLines)
    }

    @Test
    fun `stale lyrics from another track are dropped`() {
        val state = reduce(stateLyrics = lyrics(lyricKey = "artist|other song|100"))
        assertFalse(state.hasLyrics)
        assertNull(state.currentLine)
        assertEquals("Song", state.trackTitle)
    }

    @Test
    fun `unavailable playback clears lyrics but keeps identity`() {
        val state = reduce(available = false)
        assertFalse(state.playbackAvailable)
        assertFalse(state.hasLyrics)
        assertEquals("Song", state.trackTitle)
    }

    @Test
    fun `size classes degrade gracefully`() {
        val state = reduce(activeIndex = 2, lineCount = 5)
        val small = WidgetLayoutModelFactory.modelFor(state, WidgetSizeClass.SMALL)
        assertEquals("line 2", small.currentLine)
        assertTrue(small.previousLines.isEmpty())
        assertFalse(small.showFullControls)

        val medium = WidgetLayoutModelFactory.modelFor(state, WidgetSizeClass.MEDIUM)
        assertEquals(listOf("line 1"), medium.previousLines)
        assertEquals(listOf("line 3"), medium.nextLines)
        assertTrue(medium.showFullControls)

        assertEquals(WidgetSizeClass.SMALL, WidgetLayoutModelFactory.sizeClassFor(120f, 200f))
        assertEquals(WidgetSizeClass.MEDIUM, WidgetLayoutModelFactory.sizeClassFor(220f, 200f))
        assertEquals(WidgetSizeClass.LARGE, WidgetLayoutModelFactory.sizeClassFor(360f, 300f))
    }

    @Test
    fun `scheduler deduplicates and coalesces bursts`() = runTest {
        val a = LyricsWidgetState(currentLine = "a")
        val b = LyricsWidgetState(currentLine = "b")
        val c = LyricsWidgetState(currentLine = "c")
        val source = MutableSharedFlow<LyricsWidgetState>(extraBufferCapacity = 16)
        val received = mutableListOf<LyricsWidgetState>()
        val job = launch {
            WidgetUpdateScheduler.meaningfulUpdates(source, debounceMs = 250L).collect { received += it }
        }
        runCurrent() // subscribe the collector before emitting (SharedFlow does not replay)

        source.emit(a)
        source.emit(a) // duplicate: dropped by distinctUntilChanged
        advanceTimeBy(300L)
        runCurrent()
        assertEquals(listOf(a), received)

        source.emit(b)
        advanceTimeBy(100L)
        source.emit(c) // within debounce window: coalesces b away
        advanceTimeBy(300L)
        runCurrent()
        assertEquals(listOf(a, c), received)

        job.cancel()
        assertEquals(c, received.last())
        // first() sanity: a fresh collection sees the latest debounced value.
        val oneShot = MutableSharedFlow<LyricsWidgetState>(extraBufferCapacity = 1)
        val deferred = async { WidgetUpdateScheduler.meaningfulUpdates(oneShot, 10L).first() }
        runCurrent() // subscribe before emitting
        oneShot.emit(b)
        advanceTimeBy(50L)
        assertEquals(b, deferred.await())
    }
}
