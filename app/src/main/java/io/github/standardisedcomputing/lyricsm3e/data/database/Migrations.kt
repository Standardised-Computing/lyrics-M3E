package io.github.standardisedcomputing.lyricsm3e.data.database

import androidx.room.migration.Migration

/**
 * Version 1 is the initial schema. Add one Migration per schema bump and a
 * matching migration test when the version changes; schemas are exported to
 * app/schemas so migration tests can pin prior versions.
 */
object LyricsMigrations {
    val all: Array<Migration> = emptyArray()
}
