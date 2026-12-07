package io.github.standardisedcomputing.lyricsm3e.playback

import android.media.MediaMetadata
import android.media.session.PlaybackState
import io.github.standardisedcomputing.lyricsm3e.core.model.PlaybackStatus
import io.github.standardisedcomputing.lyricsm3e.core.model.Track

object MediaMetadataMapper {

    fun trackFromMetadata(
        metadata: MediaMetadata?,
        packageName: String,
    ): Track? {
        if (metadata == null) return null
        val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim().orEmpty()
        if (title.isBlank()) return null
        val duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION)
            .takeIf { it > 0 }
        return Track(
            title = title,
            artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)?.trim().orEmpty(),
            album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM)?.trim()
                ?.takeIf { it.isNotBlank() },
            durationMs = duration,
            packageName = packageName,
            mediaId = metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)
                ?.trim()?.takeIf { it.isNotBlank() },
        )
    }

    fun statusFromState(state: Int): PlaybackStatus = when (state) {
        PlaybackState.STATE_PLAYING,
        PlaybackState.STATE_FAST_FORWARDING,
        PlaybackState.STATE_REWINDING,
        PlaybackState.STATE_SKIPPING_TO_NEXT,
        PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
        PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM,
        -> PlaybackStatus.PLAYING

        PlaybackState.STATE_PAUSED -> PlaybackStatus.PAUSED
        PlaybackState.STATE_BUFFERING,
        PlaybackState.STATE_CONNECTING,
        -> PlaybackStatus.BUFFERING

        PlaybackState.STATE_STOPPED,
        PlaybackState.STATE_ERROR,
        -> PlaybackStatus.STOPPED

        else -> PlaybackStatus.NONE
    }
}
