package io.github.standardisedcomputing.lyricsm3e.playback

import android.media.MediaMetadata
import io.github.standardisedcomputing.lyricsm3e.core.model.PlaybackStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaMetadataMapperTest {

    @Test
    fun `maps full metadata to track`() {
        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, "Song")
            .putString(MediaMetadata.METADATA_KEY_ARTIST, "Artist")
            .putString(MediaMetadata.METADATA_KEY_ALBUM, "Album")
            .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "media-1")
            .putLong(MediaMetadata.METADATA_KEY_DURATION, 213_000L)
            .build()

        val track = MediaMetadataMapper.trackFromMetadata(metadata, "com.spotify.music")
        assertEquals("Song", track?.title)
        assertEquals("Artist", track?.artist)
        assertEquals("Album", track?.album)
        assertEquals(213_000L, track?.durationMs)
        assertEquals("media-1", track?.mediaId)
        assertEquals("com.spotify.music", track?.packageName)
    }

    @Test
    fun `blank title and missing metadata yield no track`() {
        val blank = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, "  ")
            .build()
        assertNull(MediaMetadataMapper.trackFromMetadata(blank, "com.spotify.music"))
        assertNull(MediaMetadataMapper.trackFromMetadata(null, "com.spotify.music"))
    }

    @Test
    fun `missing album and zero duration stay null`() {
        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, "Song")
            .putString(MediaMetadata.METADATA_KEY_ARTIST, "Artist")
            .putLong(MediaMetadata.METADATA_KEY_DURATION, 0L)
            .build()
        val track = MediaMetadataMapper.trackFromMetadata(metadata, "com.spotify.music")
        assertNull(track?.album)
        assertNull(track?.durationMs)
    }

    @Test
    fun `playback state ints map to statuses`() {
        assertEquals(PlaybackStatus.PLAYING, MediaMetadataMapper.statusFromState(3)) // STATE_PLAYING
        assertEquals(PlaybackStatus.PAUSED, MediaMetadataMapper.statusFromState(2)) // STATE_PAUSED
        assertEquals(PlaybackStatus.BUFFERING, MediaMetadataMapper.statusFromState(6)) // STATE_BUFFERING
        assertEquals(PlaybackStatus.STOPPED, MediaMetadataMapper.statusFromState(1)) // STATE_STOPPED
        assertEquals(PlaybackStatus.NONE, MediaMetadataMapper.statusFromState(0)) // STATE_NONE
    }
}
