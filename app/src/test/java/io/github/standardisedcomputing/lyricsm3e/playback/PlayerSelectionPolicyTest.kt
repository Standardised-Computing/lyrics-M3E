package io.github.standardisedcomputing.lyricsm3e.playback

import io.github.standardisedcomputing.lyricsm3e.core.model.PlaybackStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerSelectionPolicyTest {

    private fun candidate(
        pkg: String,
        status: PlaybackStatus,
        lastSeen: Long = 1_000L,
    ) = SessionCandidate(pkg, status, lastSeen)

    private val spotify = PlayerSelectionPolicy.SPOTIFY_PACKAGE

    @Test
    fun `preferred player wins over another playing session`() {
        val selected = PlayerSelectionPolicy.select(
            candidates = listOf(
                candidate(spotify, PlaybackStatus.PLAYING, lastSeen = 9_000L),
                candidate("com.example.music", PlaybackStatus.PLAYING, lastSeen = 1_000L),
            ),
            preferredPackage = "com.example.music",
            nowElapsedMs = 10_000L,
        )
        assertEquals("com.example.music", selected?.packageName)
    }

    @Test
    fun `spotify preferred among playing sessions without preference`() {
        val selected = PlayerSelectionPolicy.select(
            candidates = listOf(
                candidate("com.example.music", PlaybackStatus.PLAYING, lastSeen = 9_000L),
                candidate(spotify, PlaybackStatus.PLAYING, lastSeen = 1_000L),
            ),
            preferredPackage = null,
            nowElapsedMs = 10_000L,
        )
        assertEquals(spotify, selected?.packageName)
    }

    @Test
    fun `most recently seen playing session wins otherwise`() {
        val selected = PlayerSelectionPolicy.select(
            candidates = listOf(
                candidate("com.a.music", PlaybackStatus.PLAYING, lastSeen = 1_000L),
                candidate("com.b.music", PlaybackStatus.PLAYING, lastSeen = 5_000L),
            ),
            preferredPackage = null,
            nowElapsedMs = 10_000L,
        )
        assertEquals("com.b.music", selected?.packageName)
    }

    @Test
    fun `paused session retained within window then dropped`() {
        val paused = listOf(candidate("com.a.music", PlaybackStatus.PAUSED, lastSeen = 0L))
        assertEquals(
            "com.a.music",
            PlayerSelectionPolicy.select(paused, null, nowElapsedMs = 60_000L)?.packageName,
        )
        assertNull(PlayerSelectionPolicy.select(paused, null, nowElapsedMs = 10_000_000L))
    }

    @Test
    fun `stopped and none sessions are never eligible`() {
        val selected = PlayerSelectionPolicy.select(
            candidates = listOf(
                candidate("com.a.music", PlaybackStatus.STOPPED),
                candidate("com.b.music", PlaybackStatus.NONE),
            ),
            preferredPackage = null,
            nowElapsedMs = 10_000L,
        )
        assertNull(selected)
    }

    @Test
    fun `ties break deterministically on package name`() {
        val selected = PlayerSelectionPolicy.select(
            candidates = listOf(
                candidate("com.z.music", PlaybackStatus.PLAYING, lastSeen = 5_000L),
                candidate("com.a.music", PlaybackStatus.PLAYING, lastSeen = 5_000L),
            ),
            preferredPackage = null,
            nowElapsedMs = 10_000L,
        )
        assertEquals("com.a.music", selected?.packageName)
    }
}
