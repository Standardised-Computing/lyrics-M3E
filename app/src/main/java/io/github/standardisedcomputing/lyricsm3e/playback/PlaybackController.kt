package io.github.standardisedcomputing.lyricsm3e.playback

/**
 * Transport controls for the currently selected session (plan §4.3).
 * Implementations re-resolve the active session on every call and report
 * failures as [Result.failure]; they never silently claim success.
 */
interface PlaybackController {
    suspend fun play(): Result<Unit>

    suspend fun pause(): Result<Unit>

    suspend fun togglePlayback(): Result<Unit>

    suspend fun skipNext(): Result<Unit>

    suspend fun skipPrevious(): Result<Unit>

    suspend fun seekTo(positionMs: Long): Result<Unit>
}
