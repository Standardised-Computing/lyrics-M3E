package io.github.standardisedcomputing.lyricsm3e.lyrics

import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.lyrics.provider.LyricsCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsMatcherTest {

    private fun track(
        title: String = "Bad Guy",
        artist: String = "Billie Eilish",
        album: String? = "Album",
        durationMs: Long? = 194_000L,
    ) = Track(title, artist, album, durationMs, "com.spotify.music")

    private fun candidate(
        trackName: String = "Bad Guy",
        artistName: String = "Billie Eilish",
        albumName: String? = "Album",
        durationMs: Long? = 194_000L,
        instrumental: Boolean = false,
        id: String? = "1",
    ) = LyricsCandidate(
        providerId = "lrclib",
        providerLyricsId = id,
        trackName = trackName,
        artistName = artistName,
        albumName = albumName,
        durationMs = durationMs,
        instrumental = instrumental,
        plainLyrics = "la",
        syncedLyrics = "[00:01.00]la",
    )

    @Test
    fun `exact candidate scores 1 and is acceptable`() {
        val scored = LyricsMatcher.score(track(), candidate())
        assertEquals(1.0, scored.score, 1e-9)
        assertTrue(LyricsMatcher.isAcceptable(track(), scored))
    }

    @Test
    fun `title mismatch rejected even with matching duration`() {
        val scored = LyricsMatcher.score(track(), candidate(trackName = "Completely Different Song"))
        assertFalse(LyricsMatcher.isAcceptable(track(), scored))
    }

    @Test
    fun `artist mismatch rejected`() {
        val scored = LyricsMatcher.score(track(), candidate(artistName = "Someone Else"))
        assertFalse(LyricsMatcher.isAcceptable(track(), scored))
    }

    @Test
    fun `missing album and duration remain acceptable for exact title and artist`() {
        val scored = LyricsMatcher.score(
            track(album = null, durationMs = null),
            candidate(albumName = null, durationMs = null),
        )
        // 0.4 + 0.3 + 0.2*0.5 + 0.1*0.5 = 0.85
        assertEquals(0.85, scored.score, 1e-9)
        assertTrue(LyricsMatcher.isAcceptable(track(album = null, durationMs = null), scored))
    }

    @Test
    fun `ranking puts closer duration first and penalises instrumental`() {
        val ranked = LyricsMatcher.rank(
            track(),
            listOf(
                candidate(durationMs = 260_000L, id = "far"),
                candidate(durationMs = 194_500L, id = "near"),
                candidate(instrumental = true, id = "inst"),
            ),
        )
        assertEquals(listOf("near", "far", "inst"), ranked.map { it.candidate.providerLyricsId })
    }

    @Test
    fun `similarity handles case, punctuation and empties`() {
        assertEquals(1.0, LyricsMatcher.similarity("Bad Guy!", "bad guy"), 1e-9)
        assertEquals(0.0, LyricsMatcher.similarity("", "bad guy"), 1e-9)
        assertTrue(LyricsMatcher.similarity("Bad Guy", "Bad Guys") > 0.5)
    }

    @Test
    fun `duration similarity decays and is neutral when missing`() {
        assertEquals(1.0, LyricsMatcher.durationSimilarity(100_000L, 100_900L), 1e-9)
        assertEquals(0.05, LyricsMatcher.durationSimilarity(100_000L, 200_000L), 1e-9)
        assertEquals(0.5, LyricsMatcher.durationSimilarity(null, 200_000L), 1e-9)
    }
}
