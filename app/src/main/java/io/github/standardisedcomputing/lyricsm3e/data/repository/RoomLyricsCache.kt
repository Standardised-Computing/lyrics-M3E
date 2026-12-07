package io.github.standardisedcomputing.lyricsm3e.data.repository

import android.database.sqlite.SQLiteException
import io.github.standardisedcomputing.lyricsm3e.core.model.Lyrics
import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.core.model.trackKey
import io.github.standardisedcomputing.lyricsm3e.core.result.DataError
import io.github.standardisedcomputing.lyricsm3e.data.database.LookupFailure
import io.github.standardisedcomputing.lyricsm3e.data.database.LyricsDatabase
import io.github.standardisedcomputing.lyricsm3e.data.database.toDomain
import io.github.standardisedcomputing.lyricsm3e.data.database.toEntity
import io.github.standardisedcomputing.lyricsm3e.data.database.toLineEntities
import io.github.standardisedcomputing.lyricsm3e.data.database.toWordEntities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RoomLyricsCache(
    private val database: LyricsDatabase,
    private val nowEpochMs: () -> Long = { System.currentTimeMillis() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : LyricsCache {

    override fun observeLyrics(trackKey: String): Flow<Lyrics?> =
        database.lyricsDao().observeLatestForTrack(trackKey).map { entity ->
            if (entity == null) {
                null
            } else {
                withContext(ioDispatcher) {
                    entity.toDomain(
                        lines = database.lyricsDao().getLines(entity.id),
                        words = database.lyricsDao().getWords(entity.id),
                    )
                }
            }
        }

    override suspend fun getLyrics(trackKey: String): Lyrics? = withContext(ioDispatcher) {
        try {
            val entity = database.lyricsDao().getForTrack(trackKey).firstOrNull() ?: return@withContext null
            entity.toDomain(
                lines = database.lyricsDao().getLines(entity.id),
                words = database.lyricsDao().getWords(entity.id),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: SQLiteException) {
            throw DataError.Local(e)
        }
    }

    override suspend fun put(
        track: Track,
        lyrics: Lyrics,
        rawContent: String,
    ) = withContext(ioDispatcher) {
        try {
            val now = nowEpochMs()
            val key = trackKey(track)
            database.trackDao().upsert(track.toEntity(key = key, lastSeenAtEpochMs = now))
            database.lyricsDao().insertWithChildren(
                lyrics = lyrics.toEntity(fetchedAtEpochMs = now, rawContent = rawContent),
                lines = lyrics.toLineEntities(),
                words = lyrics.toWordEntities(),
            )
            database.lookupFailureDao().delete(key)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SQLiteException) {
            throw DataError.Local(e)
        }
    }

    override suspend fun delete(trackKey: String) = withContext(ioDispatcher) {
        try {
            database.lyricsDao().deleteForTrack(trackKey)
            database.lookupFailureDao().delete(trackKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SQLiteException) {
            throw DataError.Local(e)
        }
    }

    override suspend fun clearAll(): Int = withContext(ioDispatcher) {
        try {
            val deleted = database.lyricsDao().deleteAllLyrics()
            database.lookupFailureDao().deleteAll()
            database.trackDao().deleteAll()
            deleted
        } catch (e: CancellationException) {
            throw e
        } catch (e: SQLiteException) {
            throw DataError.Local(e)
        }
    }

    override suspend fun pruneFetchedBefore(cutoffEpochMs: Long): Int = withContext(ioDispatcher) {
        try {
            val lyricsDeleted = database.lyricsDao().deleteFetchedBefore(cutoffEpochMs)
            database.lookupFailureDao().deleteAttemptedBefore(cutoffEpochMs)
            database.trackDao().deleteLastSeenBefore(cutoffEpochMs)
            lyricsDeleted
        } catch (e: CancellationException) {
            throw e
        } catch (e: SQLiteException) {
            throw DataError.Local(e)
        }
    }

    override suspend fun getFailure(trackKey: String): LookupFailure? = withContext(ioDispatcher) {
        try {
            database.lookupFailureDao().get(trackKey)?.toDomain()
        } catch (e: CancellationException) {
            throw e
        } catch (e: SQLiteException) {
            throw DataError.Local(e)
        }
    }

    override suspend fun recordFailure(failure: LookupFailure) = withContext(ioDispatcher) {
        try {
            database.lookupFailureDao().upsert(failure.toEntity())
        } catch (e: CancellationException) {
            throw e
        } catch (e: SQLiteException) {
            throw DataError.Local(e)
        }
    }

    override suspend fun clearFailure(trackKey: String) = withContext(ioDispatcher) {
        try {
            database.lookupFailureDao().delete(trackKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SQLiteException) {
            throw DataError.Local(e)
        }
    }
}
