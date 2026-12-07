package io.github.standardisedcomputing.lyricsm3e.widget

import io.github.standardisedcomputing.lyricsm3e.core.model.Lyrics
import io.github.standardisedcomputing.lyricsm3e.core.model.PlaybackStatus
import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.core.model.trackKey
import io.github.standardisedcomputing.lyricsm3e.data.database.LookupFailure
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppPreferences
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppThemeMode
import io.github.standardisedcomputing.lyricsm3e.data.datastore.PreferencesRepository
import io.github.standardisedcomputing.lyricsm3e.data.repository.LyricsCache
import io.github.standardisedcomputing.lyricsm3e.lyrics.LyricsRepository
import io.github.standardisedcomputing.lyricsm3e.lyrics.provider.LyricsCandidate
import io.github.standardisedcomputing.lyricsm3e.lyrics.provider.LyricsProvider
import io.github.standardisedcomputing.lyricsm3e.playback.model.PlaybackSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class WidgetStateRepositoryTest {

    private class FakeCache : LyricsCache {
        val lyricsByKey = mutableMapOf<String, Lyrics>()
        val failuresByKey = mutableMapOf<String, LookupFailure>()

        override fun observeLyrics(trackKey: String): Flow<Lyrics?> = flowOf(lyricsByKey[trackKey])
        override suspend fun getLyrics(trackKey: String): Lyrics? = lyricsByKey[trackKey]
        override suspend fun put(track: Track, lyrics: Lyrics, rawContent: String) {
            lyricsByKey[trackKey(track)] = lyrics
        }
        override suspend fun delete(trackKey: String) {
            lyricsByKey.remove(trackKey); failuresByKey.remove(trackKey)
        }
        override suspend fun pruneFetchedBefore(cutoffEpochMs: Long): Int = 0
        override suspend fun clearAll(): Int { val n = lyricsByKey.size; lyricsByKey.clear(); failuresByKey.clear(); return n }
        override suspend fun getFailure(trackKey: String): LookupFailure? = failuresByKey[trackKey]
        override suspend fun recordFailure(failure: LookupFailure) { failuresByKey[failure.trackKey] = failure }
        override suspend fun clearFailure(trackKey: String) { failuresByKey.remove(trackKey) }
    }

    private class FakePreferences : PreferencesRepository {
        val flow = MutableStateFlow(AppPreferences())
        override val preferences: Flow<AppPreferences> = flow
        override suspend fun setThemeMode(mode: AppThemeMode) { flow.value = flow.value.copy(themeMode = mode) }
        override suspend fun setDynamicColor(enabled: Boolean) { flow.value = flow.value.copy(dynamicColor = enabled) }
        override suspend fun setLyricTextSizeSp(sp: Float) { flow.value = flow.value.copy(lyricTextSizeSp = sp) }
        override suspend fun setWidgetLineCount(count: Int) { flow.value = flow.value.copy(widgetLineCount = count) }
        override suspend fun setPreferredPlayerPackage(packageName: String?) {
            flow.value = flow.value.copy(preferredPlayerPackage = packageName)
        }
        override suspend fun setLyricsOffsetMs(offsetMs: Long) { flow.value = flow.value.copy(lyricsOffsetMs = offsetMs) }
        override suspend fun setAutoFollow(enabled: Boolean) { flow.value = flow.value.copy(autoFollow = enabled) }
    }

    private fun providerFor(syncedLyrics: String) = object : LyricsProvider {
        override val id = "fake"
        override val priority = 0
        override suspend fun search(track: Track): Result<List<LyricsCandidate>> =
            Result.success(
                listOf(
                    LyricsCandidate(
                        providerId = "fake",
                        providerLyricsId = "1",
                        trackName = track.title,
                        artistName = track.artist,
                        albumName = track.album,
                        durationMs = track.durationMs,
                        instrumental = false,
                        plainLyrics = null,
                        syncedLyrics = syncedLyrics,
                    ),
                ),
            )
    }

    @Test
    fun `boundary job advances lines without new playback emissions`() = runTest {
        var fakeNow = 10_000L
        val track = Track("Song", "Artist", durationMs = 200_000L, packageName = "com.spotify.music")
        val playback = MutableStateFlow(
            PlaybackSnapshot(
                track = track,
                status = PlaybackStatus.PLAYING,
                positionMs = 500L,
                sampledAtElapsedMs = 9_500L, // effective 1000ms at fakeNow=10000
                speed = 1f,
                available = true,
            ),
        )
        val synced = "[00:01.00]line one\n[00:03.00]line two\n[00:05.00]line three"
        val repository = WidgetStateRepository(
            playbackSnapshots = playback,
            lyricsRepository = LyricsRepository(FakeCache(), listOf(providerFor(synced))),
            preferencesRepository = FakePreferences(),
            nowElapsedMs = { fakeNow },
            scope = backgroundScope,
        )
        val seen = mutableListOf<LyricsWidgetState>()
        val collectJob = launch { repository.states.collect { seen += it } }
        repository.start()
        runCurrent()

        assertEquals("line one", repository.states.value.currentLine)
        assertTrue(repository.states.value.hasLyrics)

        // No new playback emission: the boundary job must advance the line.
        fakeNow = 12_500L
        advanceTimeBy(3_000L)
        runCurrent()
        assertEquals("line two", repository.states.value.currentLine)

        // Pausing publishes paused state and stops boundary scheduling. A real
        // paused callback carries the position at pause time (3500ms here).
        playback.value = playback.value.copy(
            status = PlaybackStatus.PAUSED,
            speed = 0f,
            positionMs = 3_500L,
            sampledAtElapsedMs = 12_500L,
        )
        runCurrent()
        assertFalse(repository.states.value.isPlaying)
        assertEquals("line two", repository.states.value.currentLine)

        collectJob.cancel()
        repository.stop()
    }

    @Test
    fun `playback becoming unavailable clears widget lyrics`() = runTest {
        // Simulates permission revocation / session loss: the playback layer
        // publishes an unavailable snapshot and stale lyrics must not linger.
        var fakeNow = 10_000L
        val track = Track("Song", "Artist", durationMs = 200_000L, packageName = "com.spotify.music")
        val playback = MutableStateFlow(
            PlaybackSnapshot(
                track = track,
                status = PlaybackStatus.PLAYING,
                positionMs = 1_500L,
                sampledAtElapsedMs = 10_000L,
                speed = 1f,
                available = true,
            ),
        )
        val repository = WidgetStateRepository(
            playbackSnapshots = playback,
            lyricsRepository = LyricsRepository(
                FakeCache(),
                listOf(providerFor("[00:01.00]line one\n[00:04.00]line two")),
            ),
            preferencesRepository = FakePreferences(),
            nowElapsedMs = { fakeNow },
            scope = backgroundScope,
        )
        repository.start()
        runCurrent()
        assertEquals("line one", repository.states.value.currentLine)
        assertTrue(repository.states.value.hasLyrics)

        playback.value = PlaybackSnapshot() // unavailable: cleared, no track
        runCurrent()

        val state = repository.states.value
        assertFalse(state.playbackAvailable)
        assertFalse(state.hasLyrics)
        assertEquals(null, state.currentLine)
        repository.stop()
    }

    @Test
    fun `track change drops previous track lyrics instead of flashing them`() = runTest {
        var fakeNow = 10_000L
        val trackA = Track("Song A", "Artist", durationMs = 200_000L, packageName = "com.spotify.music")
        val trackB = Track("Song B", "Artist", durationMs = 190_000L, packageName = "com.spotify.music")
        val playback = MutableStateFlow(
            PlaybackSnapshot(
                track = trackA,
                status = PlaybackStatus.PLAYING,
                positionMs = 1_500L,
                sampledAtElapsedMs = 10_000L,
                speed = 1f,
                available = true,
            ),
        )
        val provider = object : LyricsProvider {
            override val id = "fake"
            override val priority = 0
            override suspend fun search(track: Track): Result<List<LyricsCandidate>> {
                val synced = if (track.title == "Song A") {
                    "[00:01.00]aaa one\n[00:04.00]aaa two"
                } else {
                    "[00:01.00]bbb one\n[00:04.00]bbb two"
                }
                return Result.success(
                    listOf(
                        LyricsCandidate(
                            providerId = "fake",
                            providerLyricsId = track.title,
                            trackName = track.title,
                            artistName = track.artist,
                            albumName = track.album,
                            durationMs = track.durationMs,
                            instrumental = false,
                            plainLyrics = null,
                            syncedLyrics = synced,
                        ),
                    ),
                )
            }
        }
        val repository = WidgetStateRepository(
            playbackSnapshots = playback,
            lyricsRepository = LyricsRepository(FakeCache(), listOf(provider)),
            preferencesRepository = FakePreferences(),
            nowElapsedMs = { fakeNow },
            scope = backgroundScope,
        )
        repository.start()
        runCurrent()
        assertEquals("aaa one", repository.states.value.currentLine)

        playback.value = PlaybackSnapshot(
            track = trackB,
            status = PlaybackStatus.PLAYING,
            positionMs = 1_500L,
            sampledAtElapsedMs = 10_000L,
            speed = 1f,
            available = true,
        )
        runCurrent()

        val state = repository.states.value
        assertEquals("Song B", state.trackTitle)
        assertTrue(
            "stale Song A lines must not render under Song B",
            state.currentLine == null || state.currentLine.startsWith("bbb"),
        )
        repository.stop()
    }
}
