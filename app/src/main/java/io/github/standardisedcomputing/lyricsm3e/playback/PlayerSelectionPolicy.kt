package io.github.standardisedcomputing.lyricsm3e.playback

import io.github.standardisedcomputing.lyricsm3e.core.model.PlaybackStatus

data class SessionCandidate(
    val packageName: String,
    val status: PlaybackStatus,
    val lastSeenElapsedMs: Long,
)

/**
 * Deterministic active-player selection (plan §4.1):
 * 1. the user's explicitly preferred player, when eligible;
 * 2. otherwise an actively playing session (Spotify preferred on ties);
 * 3. otherwise the most recently seen paused/buffering session still within
 *    the retention window.
 * STOPPED/NONE sessions are never eligible. Ties break on package name so the
 * result never depends on framework iteration order.
 */
object PlayerSelectionPolicy {

    const val SPOTIFY_PACKAGE = "com.spotify.music"
    const val DEFAULT_PAUSED_RETENTION_MS = 120_000L

    fun select(
        candidates: List<SessionCandidate>,
        preferredPackage: String?,
        nowElapsedMs: Long,
        pausedRetentionMs: Long = DEFAULT_PAUSED_RETENTION_MS,
    ): SessionCandidate? {
        val eligible = candidates.filter {
            it.status == PlaybackStatus.PLAYING ||
                it.status == PlaybackStatus.PAUSED ||
                it.status == PlaybackStatus.BUFFERING
        }
        if (eligible.isEmpty()) return null

        if (!preferredPackage.isNullOrBlank()) {
            eligible.filter { it.packageName == preferredPackage }
                .sortedWith(playingFirstThenRecent())
                .firstOrNull()
                ?.let { return it }
        }

        val playing = eligible.filter { it.status == PlaybackStatus.PLAYING }
        if (playing.isNotEmpty()) {
            playing.firstOrNull { it.packageName == SPOTIFY_PACKAGE }?.let { return it }
            return playing.sortedWith(recentFirst()).first()
        }

        return eligible
            .filter { nowElapsedMs - it.lastSeenElapsedMs <= pausedRetentionMs }
            .sortedWith(recentFirst())
            .firstOrNull()
    }

    private fun playingFirstThenRecent() =
        compareByDescending<SessionCandidate> { it.status == PlaybackStatus.PLAYING }
            .then(recentFirst())

    private fun recentFirst() =
        compareByDescending<SessionCandidate> { it.lastSeenElapsedMs }
            .thenBy { it.packageName }
}
