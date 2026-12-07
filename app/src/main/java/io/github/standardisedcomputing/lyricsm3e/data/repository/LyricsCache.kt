package io.github.standardisedcomputing.lyricsm3e.data.repository

import io.github.standardisedcomputing.lyricsm3e.core.model.Lyrics
import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.data.database.LookupFailure
import kotlinx.coroutines.flow.Flow

/**
 * Local-first lyrics cache (plan §5.2 step 1, §10.4). Implementations map
 * storage failures to `DataError.Local` at this boundary and never write
 * playback positions.
 */
interface LyricsCache {
    fun observeLyrics(trackKey: String): Flow<Lyrics?>

    suspend fun getLyrics(trackKey: String): Lyrics?

    suspend fun put(
        track: Track,
        lyrics: Lyrics,
        rawContent: String,
    )

    suspend fun delete(trackKey: String)

    /** Removes every cached lyrics row, failure and track; returns lyrics deleted. */
    suspend fun clearAll(): Int

    suspend fun pruneFetchedBefore(cutoffEpochMs: Long): Int

    suspend fun getFailure(trackKey: String): LookupFailure?

    suspend fun recordFailure(failure: LookupFailure)

    suspend fun clearFailure(trackKey: String)
}
