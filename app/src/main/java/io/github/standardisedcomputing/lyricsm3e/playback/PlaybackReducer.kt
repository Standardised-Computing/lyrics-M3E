package io.github.standardisedcomputing.lyricsm3e.playback

import io.github.standardisedcomputing.lyricsm3e.core.model.PlaybackStatus
import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.playback.model.PlaybackSnapshot

sealed interface PlaybackEvent {
    data class Metadata(val track: Track) : PlaybackEvent

    data class State(
        val status: PlaybackStatus,
        val positionMs: Long,
        val speed: Float,
        val supportedActions: Long,
    ) : PlaybackEvent

    data class SessionDestroyed(val packageName: String) : PlaybackEvent

    data object Cleared : PlaybackEvent
}

/** Pure snapshot transitions, so fake sessions can drive the same logic. */
object PlaybackReducer {

    fun reduce(
        current: PlaybackSnapshot,
        event: PlaybackEvent,
        nowElapsedMs: Long,
    ): PlaybackSnapshot = when (event) {
        is PlaybackEvent.Metadata -> {
            val sameTrack = current.track != null &&
                current.track.title == event.track.title &&
                current.track.artist == event.track.artist &&
                current.track.durationMs == event.track.durationMs &&
                current.track.packageName == event.track.packageName
            if (sameTrack) {
                current.copy(available = true)
            } else {
                // New track: position from the old track is meaningless; the
                // player re-anchors with a state callback right after.
                current.copy(
                    track = event.track,
                    positionMs = 0L,
                    sampledAtElapsedMs = nowElapsedMs,
                    available = true,
                )
            }
        }

        is PlaybackEvent.State -> current.copy(
            status = event.status,
            positionMs = event.positionMs.coerceAtLeast(0L),
            sampledAtElapsedMs = nowElapsedMs,
            speed = when {
                event.speed > 0f -> event.speed
                event.status == PlaybackStatus.PLAYING -> 1f
                else -> 0f
            },
            supportedActions = event.supportedActions,
            available = true,
        )

        is PlaybackEvent.SessionDestroyed ->
            if (current.track?.packageName == event.packageName) PlaybackSnapshot() else current

        PlaybackEvent.Cleared -> PlaybackSnapshot()
    }
}
