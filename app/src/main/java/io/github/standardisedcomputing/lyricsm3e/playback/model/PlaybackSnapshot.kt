package io.github.standardisedcomputing.lyricsm3e.playback.model

import io.github.standardisedcomputing.lyricsm3e.core.model.PlaybackStatus
import io.github.standardisedcomputing.lyricsm3e.core.model.Track

/** Bitmask mirroring android.media.session.PlaybackState.ACTION_* values. */
object PlaybackActions {
    const val STOP: Long = 1L shl 0
    const val PLAY: Long = 1L shl 1
    const val PAUSE: Long = 1L shl 2
    const val PLAY_PAUSE: Long = 1L shl 3
    const val SKIP_TO_NEXT: Long = 1L shl 5
    const val SKIP_TO_PREVIOUS: Long = 1L shl 6
    const val SEEK_TO: Long = 1L shl 8
}

/**
 * Low-frequency playback snapshot. [positionMs] is the last platform-reported
 * position sampled at [sampledAtElapsedMs] (elapsed realtime); estimating the
 * live position is the synchroniser's job (PR4), never a poll here.
 */
data class PlaybackSnapshot(
    val track: Track? = null,
    val status: PlaybackStatus = PlaybackStatus.NONE,
    val positionMs: Long = 0L,
    val sampledAtElapsedMs: Long = 0L,
    val speed: Float = 0f,
    val supportedActions: Long = 0L,
    val available: Boolean = false,
) {
    val isPlaying: Boolean get() = status == PlaybackStatus.PLAYING

    fun supports(action: Long): Boolean = supportedActions and action != 0L
}
