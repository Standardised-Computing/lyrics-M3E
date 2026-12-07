package io.github.standardisedcomputing.lyricsm3e.data.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        TrackEntity::class,
        LyricsEntity::class,
        LyricsLineEntity::class,
        LyricsWordEntity::class,
        LookupFailureEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class LyricsDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao

    abstract fun lyricsDao(): LyricsDao

    abstract fun lookupFailureDao(): LookupFailureDao
}
