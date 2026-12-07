package io.github.standardisedcomputing.lyricsm3e.data

import androidx.room.Room
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricLine
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricWord
import io.github.standardisedcomputing.lyricsm3e.core.model.Lyrics
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricsFormat
import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.core.model.trackKey
import io.github.standardisedcomputing.lyricsm3e.data.database.LookupFailure
import io.github.standardisedcomputing.lyricsm3e.data.database.LyricsDatabase
import io.github.standardisedcomputing.lyricsm3e.data.repository.RoomLyricsCache
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoomLyricsCacheTest {

    private lateinit var database: LyricsDatabase
    private lateinit var cache: RoomLyricsCache
    private var now = 1_000L

    private val track = Track(
        title = "Song",
        artist = "Artist",
        album = "Album",
        durationMs = 213_000,
        packageName = "com.spotify.music",
    )

    private fun lyrics(text: String = "hello world") = Lyrics(
        id = "lrclib-1",
        trackKey = trackKey(track),
        source = "lrclib",
        format = LyricsFormat.ENHANCED_LRC,
        isSynced = true,
        lines = listOf(
            LyricLine(
                startMs = 1_000,
                endMs = 2_500,
                text = text,
                words = listOf(
                    LyricWord(text = "hello", startMs = 1_000, endMs = 1_700),
                    LyricWord(text = "world", startMs = 1_700, endMs = 2_500),
                ),
            ),
        ),
        providerLyricsId = "42",
    )

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            LyricsDatabase::class.java,
        ).allowMainThreadQueries().build()
        cache = RoomLyricsCache(database, nowEpochMs = { now })
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `put then get round-trips lines and words`() = runTest {
        cache.put(track, lyrics(), rawContent = "[00:01.00]<00:01.00>hello")

        val loaded = cache.getLyrics(trackKey(track))
        assertNotNull(loaded)
        assertEquals("hello world", loaded!!.lines.single().text)
        assertEquals(listOf("hello", "world"), loaded.lines.single().words.map { it.text })
        assertEquals(LyricsFormat.ENHANCED_LRC, loaded.format)
    }

    @Test
    fun `put replaces same provider entry`() = runTest {
        cache.put(track, lyrics("first"), rawContent = "first")
        now = 2_000L
        cache.put(track, lyrics("second"), rawContent = "second")

        assertEquals("second", cache.getLyrics(trackKey(track))!!.lines.single().text)
        assertEquals(1, database.lyricsDao().count())
    }

    @Test
    fun `failure is recorded then cleared by successful put`() = runTest {
        cache.recordFailure(LookupFailure(trackKey(track), "lrclib", 500L, "boom"))
        assertEquals("boom", cache.getFailure(trackKey(track))!!.message)

        cache.put(track, lyrics(), rawContent = "x")
        assertNull(cache.getFailure(trackKey(track)))
    }

    @Test
    fun `prune removes lyrics fetched before cutoff`() = runTest {
        cache.put(track, lyrics(), rawContent = "x")
        assertEquals(1, cache.pruneFetchedBefore(cutoffEpochMs = 2_000L))
        assertNull(cache.getLyrics(trackKey(track)))
    }

    @Test
    fun `delete removes lyrics for track`() = runTest {
        cache.put(track, lyrics(), rawContent = "x")
        cache.delete(trackKey(track))
        assertNull(cache.getLyrics(trackKey(track)))
    }
}
