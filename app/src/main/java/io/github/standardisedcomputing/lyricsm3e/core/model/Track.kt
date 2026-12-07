package io.github.standardisedcomputing.lyricsm3e.core.model

data class Track(
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val packageName: String,
    val mediaId: String? = null,
) {
    init {
        require(title.isNotBlank()) { "Track title must not be blank" }
        require(packageName.isNotBlank()) { "Track packageName must not be blank" }
        require(durationMs == null || durationMs >= 0) { "durationMs must be >= 0" }
    }
}

enum class PlaybackStatus {
    PLAYING,
    PAUSED,
    BUFFERING,
    STOPPED,
    NONE,
}
