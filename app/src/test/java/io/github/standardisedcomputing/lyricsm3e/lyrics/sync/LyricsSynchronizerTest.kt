package io.github.standardisedcomputing.lyricsm3e.lyrics.sync

import io.github.standardisedcomputing.lyricsm3e.core.model.LyricLine
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricWord
import io.github.standardisedcomputing.lyricsm3e.core.model.Lyrics
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricsFormat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class LyricsSynchronizerTest {

    @Test
    fun `estimate stays at sampled position while paused`() {
        val clock = playbackClock(positionMs = 5_000L, sampledAtElapsedMs = 1_000L, speed = 2f, isPlaying = false)
        assertEquals(5_000L, clock.estimatePositionAt(nowElapsedMs = 99_000L))
    }

    @Test
    fun `estimate advances at playback speed while playing`() {
        val clock = playbackClock(positionMs = 1_000L, sampledAtElapsedMs = 1_000L)
        assertEquals(3_000L, clock.estimatePositionAt(nowElapsedMs = 3_000L))
    }

    @Test
    fun `estimate advances at twice the speed at 2x`() {
        val clock = playbackClock(positionMs = 1_000L, sampledAtElapsedMs = 1_000L, speed = 2f)
        assertEquals(3_000L, clock.estimatePositionAt(nowElapsedMs = 2_000L))
    }

    @Test
    fun `estimate clamps negative elapsed time to the sampled position`() {
        val clock = playbackClock(positionMs = 3_000L, sampledAtElapsedMs = 5_000L)
        assertEquals(3_000L, clock.estimatePositionAt(nowElapsedMs = 4_000L))
    }

    @Test
    fun `estimate coerces negative speed to zero`() {
        val clock = playbackClock(positionMs = 3_000L, speed = -2f)
        assertEquals(3_000L, clock.estimatePositionAt(nowElapsedMs = 1_000L))
    }

    @Test
    fun `estimate clamps to duration when known`() {
        val playing = playbackClock(positionMs = 9_000L, speed = 1f)
        assertEquals(10_000L, playing.estimatePositionAt(nowElapsedMs = 5_000L, durationMs = 10_000L))
        val paused = playbackClock(positionMs = 12_000L, isPlaying = false)
        assertEquals(10_000L, paused.estimatePositionAt(nowElapsedMs = 5_000L, durationMs = 10_000L))
    }

    @Test
    fun `findActiveLine returns -1 for empty lines and before the first line`() {
        assertEquals(-1, ActiveLineFinder.findActiveLine(emptyList(), positionMs = 0L))
        val lines = listOf(line(1_000L), line(2_000L))
        assertEquals(-1, ActiveLineFinder.findActiveLine(lines, positionMs = 0L))
        assertEquals(-1, ActiveLineFinder.findActiveLine(lines, positionMs = 999L))
    }

    @Test
    fun `findActiveLine returns the last line at or before the position`() {
        val lines = listOf(line(0L), line(1_000L), line(2_000L), line(3_000L))
        assertEquals(0, ActiveLineFinder.findActiveLine(lines, positionMs = 0L))
        assertEquals(1, ActiveLineFinder.findActiveLine(lines, positionMs = 1_000L))
        assertEquals(2, ActiveLineFinder.findActiveLine(lines, positionMs = 2_999L))
        assertEquals(3, ActiveLineFinder.findActiveLine(lines, positionMs = 3_000L))
        assertEquals(3, ActiveLineFinder.findActiveLine(lines, positionMs = 99_999L))
    }

    @Test
    fun `findActiveLine resolves duplicate timestamps to the last duplicate`() {
        val lines = listOf(line(0L), line(1_000L), line(1_000L), line(1_000L), line(2_000L))
        assertEquals(3, ActiveLineFinder.findActiveLine(lines, positionMs = 1_000L))
        assertEquals(3, ActiveLineFinder.findActiveLine(lines, positionMs = 1_999L))
        assertEquals(4, ActiveLineFinder.findActiveLine(lines, positionMs = 2_000L))
    }

    @Test
    fun `snapshot without lyrics has null id and no active line`() {
        val synchronizer = LyricsSynchronizer()
        val snapshot = synchronizer.snapshotAt(nowElapsedMs = 123L)
        assertNull(snapshot.lyricsId)
        assertEquals(-1, snapshot.activeIndex)
        assertNull(snapshot.activeLine)
        assertEquals(-1, snapshot.wordIndex)
        assertEquals(0f, snapshot.wordProgress, 0.001f)

        synchronizer.setLyrics(lyrics(listOf(line(0L))))
        synchronizer.updateClock(playbackClock(positionMs = 0L))
        synchronizer.setLyrics(null)
        assertNull(synchronizer.snapshotAt(nowElapsedMs = 0L).lyricsId)
    }

    @Test
    fun `snapshot without a clock has no active line`() {
        val synchronizer = LyricsSynchronizer()
        synchronizer.setLyrics(lyrics(listOf(line(0L))))
        val snapshot = synchronizer.snapshotAt(nowElapsedMs = 123L)
        assertEquals("lyrics-1", snapshot.lyricsId)
        assertEquals(-1, snapshot.activeIndex)
        assertNull(snapshot.activeLine)
    }

    @Test
    fun `unsynced lyrics never highlight a line`() {
        val synchronizer = LyricsSynchronizer()
        synchronizer.setLyrics(lyrics(listOf(line(0L), line(1_000L)), isSynced = false))
        synchronizer.updateClock(playbackClock(positionMs = 999_999L))
        val snapshot = synchronizer.snapshotAt(nowElapsedMs = 0L)
        assertEquals("lyrics-1", snapshot.lyricsId)
        assertEquals(-1, snapshot.activeIndex)
        assertNull(snapshot.activeLine)
        assertEquals(-1, snapshot.wordIndex)
        assertEquals(0f, snapshot.wordProgress, 0.001f)
    }

    @Test
    fun `snapshot before the first line has no active line`() {
        val synchronizer = LyricsSynchronizer()
        synchronizer.setLyrics(lyrics(listOf(line(5_000L), line(6_000L))))
        synchronizer.updateClock(playbackClock(positionMs = 0L))
        val snapshot = synchronizer.snapshotAt(nowElapsedMs = 0L)
        assertEquals("lyrics-1", snapshot.lyricsId)
        assertEquals(-1, snapshot.activeIndex)
        assertNull(snapshot.activeLine)
    }

    @Test
    fun `seeking backward reactivates the earlier line`() {
        val synchronizer = LyricsSynchronizer()
        synchronizer.setLyrics(lyrics(listOf(line(0L), line(1_000L), line(2_000L))))
        synchronizer.updateClock(playbackClock(positionMs = 2_500L))
        assertEquals(2, synchronizer.snapshotAt(nowElapsedMs = 0L).activeIndex)
        synchronizer.updateClock(playbackClock(positionMs = 500L))
        assertEquals(0, synchronizer.snapshotAt(nowElapsedMs = 0L).activeIndex)
    }

    @Test
    fun `positive offset shifts the active line later`() {
        val lines = listOf(line(0L), line(1_000L), line(2_000L))
        val plain = LyricsSynchronizer()
        plain.setLyrics(lyrics(lines))
        plain.updateClock(playbackClock(positionMs = 500L))
        assertEquals(0, plain.snapshotAt(nowElapsedMs = 0L).activeIndex)

        val shifted = LyricsSynchronizer(lyricsOffsetMs = 1_500L)
        shifted.setLyrics(lyrics(lines))
        shifted.updateClock(playbackClock(positionMs = 500L))
        assertEquals(2, shifted.snapshotAt(nowElapsedMs = 0L).activeIndex)
    }

    @Test
    fun `negative offset is clamped so the effective position never goes below zero`() {
        val synchronizer = LyricsSynchronizer(lyricsOffsetMs = -10_000L)
        synchronizer.setLyrics(lyrics(listOf(line(0L), line(1_000L))))
        synchronizer.updateClock(playbackClock(positionMs = 500L))
        assertEquals(0, synchronizer.snapshotAt(nowElapsedMs = 0L).activeIndex)
    }

    @Test
    fun `known duration clamps the effective position in snapshots`() {
        val synchronizer = LyricsSynchronizer()
        synchronizer.setLyrics(lyrics(listOf(line(0L), line(1_000L), line(2_000L), line(3_000L))))
        synchronizer.updateClock(playbackClock(positionMs = 0L))
        synchronizer.setDuration(durationMs = 2_000L)
        assertEquals(2, synchronizer.snapshotAt(nowElapsedMs = 5_000L).activeIndex)
        synchronizer.updateClock(playbackClock(positionMs = 0L), durationMs = 1_500L)
        assertEquals(1, synchronizer.snapshotAt(nowElapsedMs = 5_000L).activeIndex)
    }

    @Test
    fun `word index and progress track the position inside a word`() {
        val synchronizer = LyricsSynchronizer()
        synchronizer.setLyrics(
            lyrics(
                listOf(
                    line(0L, words = listOf(word(0L, 1_000L), word(1_000L, 3_000L))),
                    line(5_000L),
                ),
            ),
        )
        synchronizer.updateClock(playbackClock(positionMs = 250L))
        var snapshot = synchronizer.snapshotAt(nowElapsedMs = 0L)
        assertEquals(0, snapshot.wordIndex)
        assertEquals(0.25f, snapshot.wordProgress, 0.001f)

        synchronizer.updateClock(playbackClock(positionMs = 2_000L))
        snapshot = synchronizer.snapshotAt(nowElapsedMs = 0L)
        assertEquals(0, snapshot.activeIndex)
        assertEquals(1, snapshot.wordIndex)
        assertEquals(0.5f, snapshot.wordProgress, 0.001f)
    }

    @Test
    fun `word progress is complete in the gap after a word`() {
        val synchronizer = LyricsSynchronizer()
        synchronizer.setLyrics(
            lyrics(listOf(line(0L, words = listOf(word(0L, 1_000L), word(2_000L, 3_000L))))),
        )
        synchronizer.updateClock(playbackClock(positionMs = 1_500L))
        val snapshot = synchronizer.snapshotAt(nowElapsedMs = 0L)
        assertEquals(0, snapshot.wordIndex)
        assertEquals(1f, snapshot.wordProgress, 0.001f)
    }

    @Test
    fun `word index is -1 before the first word of the active line`() {
        val synchronizer = LyricsSynchronizer()
        synchronizer.setLyrics(lyrics(listOf(line(1_000L, words = listOf(word(1_500L, 2_500L))))))
        synchronizer.updateClock(playbackClock(positionMs = 1_200L))
        val snapshot = synchronizer.snapshotAt(nowElapsedMs = 0L)
        assertEquals(0, snapshot.activeIndex)
        assertEquals(-1, snapshot.wordIndex)
        assertEquals(0f, snapshot.wordProgress, 0.001f)
    }

    @Test
    fun `zero-length word reports complete progress at its timestamp`() {
        val synchronizer = LyricsSynchronizer()
        synchronizer.setLyrics(
            lyrics(listOf(line(0L, words = listOf(word(0L, 500L), word(1_000L, 1_000L))))),
        )
        synchronizer.updateClock(playbackClock(positionMs = 1_000L))
        val snapshot = synchronizer.snapshotAt(nowElapsedMs = 0L)
        assertEquals(1, snapshot.wordIndex)
        assertEquals(1f, snapshot.wordProgress, 0.001f)
    }

    @Test
    fun `line without word timing reports no word`() {
        val synchronizer = LyricsSynchronizer()
        synchronizer.setLyrics(lyrics(listOf(line(0L), line(1_000L))))
        synchronizer.updateClock(playbackClock(positionMs = 1_500L))
        val snapshot = synchronizer.snapshotAt(nowElapsedMs = 0L)
        assertEquals(1, snapshot.activeIndex)
        assertEquals(-1, snapshot.wordIndex)
        assertEquals(0f, snapshot.wordProgress, 0.001f)
    }

    @Test
    fun `activeLineChanges emits only when the active line changes`() = runTest {
        val synchronizer = LyricsSynchronizer()
        synchronizer.setLyrics(
            lyrics(
                listOf(
                    line(0L, words = listOf(word(0L, 1_000L), word(1_000L, 3_000L))),
                    line(1_000L),
                    line(2_000L),
                ),
            ),
        )
        val clocks = MutableSharedFlow<PlaybackClock>(extraBufferCapacity = 16)
        val results = mutableListOf<SyncSnapshot>()
        var nowElapsedMs = 0L
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            synchronizer.activeLineChanges(clocks) { nowElapsedMs }.collect { results += it }
        }
        val sampledAtStart = playbackClock(positionMs = 0L)

        clocks.emit(sampledAtStart) // line 0
        runCurrent()
        nowElapsedMs = 500L
        clocks.emit(sampledAtStart) // still line 0, word progress only -> suppressed
        runCurrent()
        nowElapsedMs = 1_500L
        clocks.emit(sampledAtStart) // line 1
        runCurrent()
        nowElapsedMs = 1_600L
        clocks.emit(sampledAtStart) // still line 1 -> suppressed
        runCurrent()
        clocks.emit(playbackClock(positionMs = 100L, sampledAtElapsedMs = 1_600L)) // seek back -> line 0
        runCurrent()

        assertEquals(listOf(0, 1, 0), results.map { it.activeIndex })
        assertTrue(results.all { it.lyricsId == "lyrics-1" })
        job.cancel()
    }

    private fun lyrics(
        lines: List<LyricLine>,
        isSynced: Boolean = true,
        id: String = "lyrics-1",
    ): Lyrics = Lyrics(
        id = id,
        trackKey = "track-1",
        source = "test",
        format = LyricsFormat.LRC,
        isSynced = isSynced,
        lines = lines,
    )

    private fun line(startMs: Long, words: List<LyricWord> = emptyList()): LyricLine =
        LyricLine(startMs = startMs, text = "line@$startMs", words = words)

    private fun word(startMs: Long, endMs: Long): LyricWord =
        LyricWord(text = "w@$startMs", startMs = startMs, endMs = endMs)

    private fun playbackClock(
        positionMs: Long,
        sampledAtElapsedMs: Long = 0L,
        speed: Float = 1f,
        isPlaying: Boolean = true,
    ): PlaybackClock = PlaybackClock(positionMs, sampledAtElapsedMs, speed, isPlaying)
}
