package io.github.standardisedcomputing.lyricsm3e.data.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val trackKey: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long?,
    val lastSeenAtEpochMs: Long,
)

@Entity(
    tableName = "lyrics",
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["trackKey"],
            childColumns = ["trackKey"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["trackKey", "providerId"], unique = true)],
)
data class LyricsEntity(
    @PrimaryKey val id: String,
    val trackKey: String,
    val providerId: String,
    val providerLyricsId: String?,
    val format: String,
    val isSynced: Boolean,
    val rawContent: String,
    val fetchedAtEpochMs: Long,
)

@Entity(
    tableName = "lyric_lines",
    primaryKeys = ["lyricsId", "lineIndex"],
    foreignKeys = [
        ForeignKey(
            entity = LyricsEntity::class,
            parentColumns = ["id"],
            childColumns = ["lyricsId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["lyricsId", "startMs"])],
)
data class LyricsLineEntity(
    val lyricsId: String,
    val lineIndex: Int,
    val startMs: Long,
    val endMs: Long?,
    val text: String,
)

@Entity(
    tableName = "lyric_words",
    primaryKeys = ["lyricsId", "lineIndex", "wordIndex"],
    foreignKeys = [
        ForeignKey(
            entity = LyricsEntity::class,
            parentColumns = ["id"],
            childColumns = ["lyricsId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class LyricsWordEntity(
    val lyricsId: String,
    val lineIndex: Int,
    val wordIndex: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

@Entity(tableName = "lookup_failures")
data class LookupFailureEntity(
    @PrimaryKey val trackKey: String,
    val providerId: String,
    val lastAttemptAtEpochMs: Long,
    val message: String?,
)
