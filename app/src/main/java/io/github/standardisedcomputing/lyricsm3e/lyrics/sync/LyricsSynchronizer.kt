package io.github.standardisedcomputing.lyricsm3e.lyrics.sync

import io.github.standardisedcomputing.lyricsm3e.core.model.LyricLine
import io.github.standardisedcomputing.lyricsm3e.core.model.Lyrics
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map

data class SyncSnapshot(
    val lyricsId: String?,
    val activeIndex: Int,
    val activeLine: LyricLine?,
    val wordIndex: Int,
    val wordProgress: Float,
)

/**
 * Maps playback clocks to the active lyric line/word. All times are passed
 * in by the caller; nothing here reads a system clock. Not thread-safe:
 * confine calls to a single thread.
 */
class LyricsSynchronizer(
    private val lyricsOffsetMs: Long = 0L,
) {
    private var lyrics: Lyrics? = null
    private var clock: PlaybackClock? = null
    private var durationMs: Long? = null

    fun setLyrics(lyrics: Lyrics?) {
        this.lyrics = lyrics
    }

    /** Sets (or clears, with null) the track duration used for clamping. */
    fun setDuration(durationMs: Long?) {
        this.durationMs = durationMs
    }

    /** Stores [clock]. A non-null [durationMs] replaces the stored duration; null keeps it. */
    fun updateClock(clock: PlaybackClock, durationMs: Long? = null) {
        this.clock = clock
        if (durationMs != null) {
            this.durationMs = durationMs
        }
    }

    fun snapshotAt(nowElapsedMs: Long): SyncSnapshot {
        val currentLyrics = lyrics ?: return SyncSnapshot(null, -1, null, -1, 0f)
        if (!currentLyrics.isSynced) {
            return SyncSnapshot(currentLyrics.id, -1, null, -1, 0f)
        }
        val currentClock = clock ?: return SyncSnapshot(currentLyrics.id, -1, null, -1, 0f)
        val estimatedMs = currentClock.estimatePositionAt(nowElapsedMs, durationMs)
        var effectiveMs = (estimatedMs + lyricsOffsetMs).coerceAtLeast(0L)
        durationMs?.let { effectiveMs = effectiveMs.coerceAtMost(it.coerceAtLeast(0L)) }
        val activeIndex = ActiveLineFinder.findActiveLine(currentLyrics.lines, effectiveMs)
        val activeLine = currentLyrics.lines.getOrNull(activeIndex)
        val (wordIndex, wordProgress) = wordState(activeLine, effectiveMs)
        return SyncSnapshot(currentLyrics.id, activeIndex, activeLine, wordIndex, wordProgress)
    }

    /**
     * Emits a snapshot per clock, but only when the lyrics or active line
     * changes; word-only progress changes do not emit. Callers needing word
     * progress should sample [snapshotAt] directly.
     */
    fun activeLineChanges(
        clocks: Flow<PlaybackClock>,
        nowElapsedMs: () -> Long,
    ): Flow<SyncSnapshot> =
        clocks
            .map { clock ->
                updateClock(clock)
                snapshotAt(nowElapsedMs())
            }
            .distinctUntilChangedBy { it.lyricsId to it.activeIndex }

    private fun wordState(line: LyricLine?, positionMs: Long): Pair<Int, Float> {
        val words = line?.words.orEmpty()
        if (words.isEmpty()) return -1 to 0f
        var low = 0
        var high = words.lastIndex
        var wordIndex = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (words[mid].startMs <= positionMs) {
                wordIndex = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        if (wordIndex == -1) return -1 to 0f
        val word = words[wordIndex]
        val progress = if (word.endMs <= word.startMs) {
            if (positionMs >= word.endMs) 1f else 0f
        } else {
            ((positionMs - word.startMs).toFloat() / (word.endMs - word.startMs).toFloat()).coerceIn(0f, 1f)
        }
        return wordIndex to progress
    }
}
