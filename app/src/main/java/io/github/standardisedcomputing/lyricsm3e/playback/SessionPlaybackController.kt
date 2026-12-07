package io.github.standardisedcomputing.lyricsm3e.playback

import io.github.standardisedcomputing.lyricsm3e.core.result.DataError
import io.github.standardisedcomputing.lyricsm3e.playback.model.PlaybackActions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * [PlaybackController] over the repository's currently selected session.
 * The session is re-resolved at call time and supported actions are checked
 * against the latest snapshot before anything is invoked.
 */
class SessionPlaybackController(
    private val repository: MediaSessionRepository,
) : PlaybackController {

    override suspend fun play(): Result<Unit> = invoke(PlaybackActions.PLAY_PAUSE, PlaybackActions.PLAY) {
        it.play()
    }

    override suspend fun pause(): Result<Unit> = invoke(PlaybackActions.PLAY_PAUSE, PlaybackActions.PAUSE) {
        it.pause()
    }

    override suspend fun togglePlayback(): Result<Unit> {
        val snapshot = repository.snapshots.value
        return if (snapshot.isPlaying) pause() else play()
    }

    override suspend fun skipNext(): Result<Unit> = invoke(PlaybackActions.SKIP_TO_NEXT) { it.skipToNext() }

    override suspend fun skipPrevious(): Result<Unit> =
        invoke(PlaybackActions.SKIP_TO_PREVIOUS) { it.skipToPrevious() }

    override suspend fun seekTo(positionMs: Long): Result<Unit> =
        invoke(PlaybackActions.SEEK_TO) { it.seekTo(positionMs.coerceAtLeast(0L)) }

    private suspend fun invoke(
        requiredAction: Long,
        vararg alternativeActions: Long,
        block: (android.media.session.MediaController.TransportControls) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.Main) {
        try {
            val params = repository.snapshots.value
            val controller = repository.activeController()
                ?: return@withContext Result.failure<Unit>(
                    IllegalStateException("No active media session"),
                )
            val anySupported = (listOf(requiredAction) + alternatives(alternativeActions))
                .any { params.supports(it) }
            if (!params.available || !anySupported) {
                return@withContext Result.failure<Unit>(
                    IllegalStateException("Playback action is not supported by the active session"),
                )
            }
            block(controller.transportControls)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            Result.failure(DataError.Local(e))
        }
    }

    // PLAY_PAUSE toggle support also counts for discrete play/pause when the
    // session advertises only the combined action plus the concrete one.
    private fun alternatives(actions: LongArray): List<Long> = actions.toList()
}
