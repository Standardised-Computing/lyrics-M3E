package io.github.standardisedcomputing.lyricsm3e.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(track: TrackEntity)

    @Query("SELECT * FROM tracks WHERE trackKey = :trackKey")
    suspend fun getByKey(trackKey: String): TrackEntity?

    @Query("DELETE FROM tracks WHERE lastSeenAtEpochMs < :cutoffEpochMs")
    suspend fun deleteLastSeenBefore(cutoffEpochMs: Long): Int

    @Query("DELETE FROM tracks")
    suspend fun deleteAll()
}

@Dao
interface LyricsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(lyrics: LyricsEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLines(lines: List<LyricsLineEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWords(words: List<LyricsWordEntity>)

    @Transaction
    suspend fun insertWithChildren(
        lyrics: LyricsEntity,
        lines: List<LyricsLineEntity>,
        words: List<LyricsWordEntity>,
    ) {
        insert(lyrics)
        insertLines(lines)
        insertWords(words)
    }

    @Query("SELECT * FROM lyrics WHERE trackKey = :trackKey ORDER BY fetchedAtEpochMs DESC")
    suspend fun getForTrack(trackKey: String): List<LyricsEntity>

    @Query("SELECT * FROM lyrics WHERE trackKey = :trackKey ORDER BY fetchedAtEpochMs DESC LIMIT 1")
    fun observeLatestForTrack(trackKey: String): Flow<LyricsEntity?>

    @Query("SELECT * FROM lyric_lines WHERE lyricsId = :lyricsId ORDER BY lineIndex ASC")
    suspend fun getLines(lyricsId: String): List<LyricsLineEntity>

    @Query("SELECT * FROM lyric_words WHERE lyricsId = :lyricsId ORDER BY lineIndex ASC, wordIndex ASC")
    suspend fun getWords(lyricsId: String): List<LyricsWordEntity>

    @Query("DELETE FROM lyrics WHERE trackKey = :trackKey")
    suspend fun deleteForTrack(trackKey: String)

    @Query("DELETE FROM lyrics WHERE fetchedAtEpochMs < :cutoffEpochMs")
    suspend fun deleteFetchedBefore(cutoffEpochMs: Long): Int

    @Query("DELETE FROM lyrics")
    suspend fun deleteAllLyrics(): Int

    @Query("SELECT COUNT(*) FROM lyrics")
    suspend fun count(): Int
}

@Dao
interface LookupFailureDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(failure: LookupFailureEntity)

    @Query("SELECT * FROM lookup_failures WHERE trackKey = :trackKey")
    suspend fun get(trackKey: String): LookupFailureEntity?

    @Query("DELETE FROM lookup_failures WHERE trackKey = :trackKey")
    suspend fun delete(trackKey: String)

    @Query("DELETE FROM lookup_failures WHERE lastAttemptAtEpochMs < :cutoffEpochMs")
    suspend fun deleteAttemptedBefore(cutoffEpochMs: Long): Int

    @Query("DELETE FROM lookup_failures")
    suspend fun deleteAll()
}
