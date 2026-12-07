package io.github.standardisedcomputing.lyricsm3e.playback

/**
 * [PlaybackController] that resolves the live repository from the running
 * notification-listener service holder on every call, delegating to a
 * [SessionPlaybackController] for that instance. Widget actions therefore
 * always act on the currently selected session (plan §4.3/§7.5).
 */
class ActiveSessionPlaybackController(
    private val repositoryProvider: () -> MediaSessionRepository?,
) : PlaybackController {

    private fun delegate(): SessionPlaybackController? =
        repositoryProvider()?.let { SessionPlaybackController(it) }

    override suspend fun play(): Result<Unit> =
        delegate()?.play() ?: noSession()

    override suspend fun pause(): Result<Unit> =
        delegate()?.pause() ?: noSession()

    override suspend fun togglePlayback(): Result<Unit> =
        delegate()?.togglePlayback() ?: noSession()

    override suspend fun skipNext(): Result<Unit> =
        delegate()?.skipNext() ?: noSession()

    override suspend fun skipPrevious(): Result<Unit> =
        delegate()?.skipPrevious() ?: noSession()

    override suspend fun seekTo(positionMs: Long): Result<Unit> =
        delegate()?.seekTo(positionMs) ?: noSession()

    private fun noSession(): Result<Unit> =
        Result.failure(IllegalStateException("No active media session"))
}
