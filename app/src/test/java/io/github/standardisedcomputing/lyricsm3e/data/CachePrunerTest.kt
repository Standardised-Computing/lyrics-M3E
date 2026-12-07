package io.github.standardisedcomputing.lyricsm3e.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import io.github.standardisedcomputing.lyricsm3e.core.model.Lyrics
import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.data.database.LookupFailure
import io.github.standardisedcomputing.lyricsm3e.data.repository.LyricsCache
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CachePrunerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class RecordingCache : LyricsCache {
        val pruneCutoffs = mutableListOf<Long>()
        override fun observeLyrics(trackKey: String): Flow<Lyrics?> = flowOf(null)
        override suspend fun getLyrics(trackKey: String): Lyrics? = null
        override suspend fun put(track: Track, lyrics: Lyrics, rawContent: String) = Unit
        override suspend fun delete(trackKey: String) = Unit
        override suspend fun clearAll(): Int = 0
        override suspend fun pruneFetchedBefore(cutoffEpochMs: Long): Int {
            pruneCutoffs += cutoffEpochMs
            return 0
        }
        override suspend fun getFailure(trackKey: String): LookupFailure? = null
        override suspend fun recordFailure(failure: LookupFailure) = Unit
        override suspend fun clearFailure(trackKey: String) = Unit
    }

    private fun pruner(now: () -> Long, cache: RecordingCache): CachePruner {
        val file: File = tempFolder.newFile("maintenance-${System.nanoTime()}.preferences_pb")
        val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(produceFile = { file })
        return CachePruner(store, cache, now)
    }

    @Test
    fun `prunes once then respects the daily interval`() = runTest {
        var now = 100L * CachePruner.MIN_INTERVAL_MS
        val cache = RecordingCache()
        val pruner = pruner({ now }, cache)

        assertTrue(pruner.maybePrune())
        assertEquals(listOf(now - CachePruner.RETENTION_MS), cache.pruneCutoffs)

        assertFalse(pruner.maybePrune())
        assertEquals(1, cache.pruneCutoffs.size)

        now += CachePruner.MIN_INTERVAL_MS
        assertTrue(pruner.maybePrune())
        assertEquals(2, cache.pruneCutoffs.size)
    }
}
