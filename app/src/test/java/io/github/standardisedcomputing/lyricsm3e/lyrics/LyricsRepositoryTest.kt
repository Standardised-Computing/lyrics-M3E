package io.github.standardisedcomputing.lyricsm3e.lyrics

import io.github.standardisedcomputing.lyricsm3e.core.model.Lyrics
import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.core.model.trackKey
import io.github.standardisedcomputing.lyricsm3e.core.result.DataError
import io.github.standardisedcomputing.lyricsm3e.data.database.LookupFailure
import io.github.standardisedcomputing.lyricsm3e.data.repository.LyricsCache
import io.github.standardisedcomputing.lyricsm3e.lyrics.provider.LyricsCandidate
import io.github.standardisedcomputing.lyricsm3e.lyrics.provider.LyricsProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class LyricsRepositoryTest {

    private val track = Track("Bad Guy", "Billie Eilish", "Album", 194_000L, "com.spotify.music")

    private class FakeCache : LyricsCache {
        val lyricsByKey = mutableMapOf<String, Lyrics>()
        val failuresByKey = mutableMapOf<String, LookupFailure>()
        var rawByLyricsId = mutableMapOf<String, String>()

        override fun observeLyrics(trackKey: String) =
            kotlinx.coroutines.flow.flowOf(lyricsByKey[trackKey])

        override suspend fun getLyrics(trackKey: String): Lyrics? = lyricsByKey[trackKey]

        override suspend fun put(track: Track, lyrics: Lyrics, rawContent: String) {
            lyricsByKey[trackKey(track)] = lyrics
            rawByLyricsId[lyrics.id] = rawContent
        }

        override suspend fun delete(trackKey: String) {
            lyricsByKey.remove(trackKey)
            failuresByKey.remove(trackKey)
        }

        override suspend fun pruneFetchedBefore(cutoffEpochMs: Long): Int = 0
        override suspend fun clearAll(): Int { val n = lyricsByKey.size; lyricsByKey.clear(); failuresByKey.clear(); return n }

        override suspend fun getFailure(trackKey: String): LookupFailure? = failuresByKey[trackKey]

        override suspend fun recordFailure(failure: LookupFailure) {
            failuresByKey[failure.trackKey] = failure
        }

        override suspend fun clearFailure(trackKey: String) {
            failuresByKey.remove(trackKey)
        }
    }

    private class FakeProvider(
        override val id: String = "fake",
        override val priority: Int = 0,
        private val handler: suspend (attempt: Int) -> Result<List<LyricsCandidate>>,
    ) : LyricsProvider {
        var calls = 0
            private set

        override suspend fun search(track: Track): Result<List<LyricsCandidate>> {
            calls++
            return handler(calls)
        }
    }

    private fun candidate(synced: String? = "[00:01.00]la la", plain: String? = "la la") =
        LyricsCandidate(
            providerId = "fake",
            providerLyricsId = "42",
            trackName = track.title,
            artistName = track.artist,
            albumName = track.album,
            durationMs = track.durationMs,
            instrumental = false,
            plainLyrics = plain,
            syncedLyrics = synced,
        )

    private fun repository(
        cache: FakeCache,
        provider: FakeProvider,
        now: () -> Long = { 1_000_000L },
        sleeper: suspend (Long) -> Unit = {},
    ) = LyricsRepository(
        cache = cache,
        providers = listOf(provider),
        nowEpochMs = now,
        sleeper = sleeper,
    )

    @Test
    fun `cache hit skips provider entirely`() = runTest {
        val cache = FakeCache()
        val provider = FakeProvider { Result.success(listOf(candidate())) }
        val repo = repository(cache, provider)
        cache.put(track, repoLyrics(), rawContent = "cached")

        val result = repo.getLyrics(track)
        assertTrue(result is LyricsLookup.Found)
        assertEquals(0, provider.calls)
    }

    private fun repoLyrics() = Lyrics(
        id = "fake:cached",
        trackKey = trackKey(track),
        source = "fake",
        format = io.github.standardisedcomputing.lyricsm3e.core.model.LyricsFormat.LRC,
        isSynced = true,
        lines = listOf(io.github.standardisedcomputing.lyricsm3e.core.model.LyricLine(1_000L, text = "cached")),
    )

    @Test
    fun `provider success is parsed and cached`() = runTest {
        val cache = FakeCache()
        val provider = FakeProvider { Result.success(listOf(candidate())) }
        val repo = repository(cache, provider)

        val result = repo.getLyrics(track)
        assertTrue(result is LyricsLookup.Found)
        val found = (result as LyricsLookup.Found).lyrics
        assertTrue(found.isSynced)
        assertEquals("la la", found.lines.single().text)
        assertEquals(1, provider.calls)
        assertTrue(cache.getLyrics(trackKey(track)) != null)
        // Second call served from cache.
        repo.getLyrics(track)
        assertEquals(1, provider.calls)
    }

    @Test
    fun `concurrent lookups for same track share one provider call`() = runTest {
        val cache = FakeCache()
        val provider = FakeProvider {
            delay(5_000L)
            Result.success(listOf(candidate()))
        }
        val repo = repository(cache, provider)

        val first = async { repo.getLyrics(track) }
        val second = async { repo.getLyrics(track) }
        advanceTimeBy(10_000L)
        runCurrent()
        val results = awaitAll(first, second)
        assertTrue(results.all { it is LyricsLookup.Found })
        assertEquals(1, provider.calls)
    }

    @Test
    fun `cancelling caller does not poison later lookup`() = runTest {
        val cache = FakeCache()
        val provider = FakeProvider { attempt ->
            if (attempt == 1) {
                delay(60_000L)
                throw CancellationException("test cancellation")
            }
            Result.success(listOf(candidate()))
        }
        val repo = repository(cache, provider)

        val job = async { repo.getLyrics(track) }
        runCurrent()
        job.cancel()
        runCurrent()

        val result = repo.getLyrics(track)
        assertTrue(result is LyricsLookup.Found)
    }

    @Test
    fun `transient network failure retries once then succeeds`() = runTest {
        val cache = FakeCache()
        val delays = mutableListOf<Long>()
        val provider = FakeProvider { attempt ->
            if (attempt == 1) Result.failure(DataError.Network(IOException("boom")))
            else Result.success(listOf(candidate()))
        }
        val repo = repository(cache, provider, sleeper = { delays += it })

        val result = repo.getLyrics(track)
        assertTrue(result is LyricsLookup.Found)
        assertEquals(2, provider.calls)
        assertEquals(listOf(500L), delays)
    }

    @Test
    fun `no acceptable candidate records negative cache and skips network next time`() = runTest {
        var now = 1_000_000L
        val cache = FakeCache()
        val provider = FakeProvider {
            Result.success(listOf(candidate().copy(trackName = "Unrelated Track")))
        }
        val repo = repository(cache, provider, now = { now })

        assertTrue(repo.getLyrics(track) is LyricsLookup.NotFound)
        assertEquals(1, provider.calls)
        assertTrue(cache.getFailure(trackKey(track)) != null)

        assertTrue(repo.getLyrics(track) is LyricsLookup.NotFound)
        assertEquals(1, provider.calls) // negative cache hit inside TTL

        now += 3_600_001L // past default 1h TTL
        assertTrue(repo.getLyrics(track) is LyricsLookup.NotFound)
        assertEquals(2, provider.calls)
    }

    @Test
    fun `provider outage returns Failed and retries are bounded`() = runTest {
        val cache = FakeCache()
        val provider = FakeProvider { Result.failure(DataError.Network(IOException("down"))) }
        val repo = repository(cache, provider)

        val result = repo.getLyrics(track)
        assertTrue(result is LyricsLookup.Failed)
        assertEquals(2, provider.calls) // maxAttemptsPerProvider = 2
    }

    @Test
    fun `force refresh bypasses cache`() = runTest {
        val cache = FakeCache()
        cache.put(track, repoLyrics(), rawContent = "cached")
        val provider = FakeProvider { Result.success(listOf(candidate())) }
        val repo = repository(cache, provider)

        val result = repo.getLyrics(track, forceRefresh = true)
        assertTrue(result is LyricsLookup.Found)
        assertEquals(1, provider.calls)
    }
}
