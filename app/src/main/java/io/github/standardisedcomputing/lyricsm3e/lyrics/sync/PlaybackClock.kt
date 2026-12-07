package io.github.standardisedcomputing.lyricsm3e.lyrics.sync

import io.github.standardisedcomputing.lyricsm3e.core.model.LyricLine
import kotlin.math.roundToLong

/**
 * A playback position sampled at [sampledAtElapsedMs] on the caller's
 * elapsed-time clock. This package never reads a system clock itself.
 */
data class PlaybackClock(
    val positionMs: Long,
    val sampledAtElapsedMs: Long,
    val speed: Float,
    val isPlaying: Boolean,
) {
    fun estimatePositionAt(nowElapsedMs: Long, durationMs: Long? = null): Long {
        val estimatedMs = if (!isPlaying) {
            positionMs
        } else {
            val elapsedMs = (nowElapsedMs - sampledAtElapsedMs).coerceAtLeast(0L)
            positionMs + (elapsedMs.toDouble() * speed.coerceAtLeast(0f)).roundToLong()
        }
        val clampedMs = estimatedMs.coerceAtLeast(0L)
        return if (durationMs == null) clampedMs else clampedMs.coerceAtMost(durationMs.coerceAtLeast(0L))
    }
}

object ActiveLineFinder {

    /**
     * Index of the last line with `startMs <= positionMs`, or -1 if there is
     * none. Assumes [lines] is sorted by `startMs`; duplicate timestamps
     * resolve to the last duplicate.
     */
    fun findActiveLine(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty() || positionMs < lines.first().startMs) return -1
        var low = 0
        var high = lines.lastIndex
        var activeIndex = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].startMs <= positionMs) {
                activeIndex = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return activeIndex
    }
}
