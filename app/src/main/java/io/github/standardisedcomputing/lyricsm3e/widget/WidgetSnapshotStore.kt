package io.github.standardisedcomputing.lyricsm3e.widget

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * Persists the latest widget snapshot as JSON so Glance rendering (which may
 * run in a fresh process) can read the last published state without touching
 * Room, the network, or media sessions (plan §7.2).
 */
class WidgetSnapshotStore(
    private val dataStore: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.applicationContext.widgetSnapshotDataStore)

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    fun observe(): Flow<LyricsWidgetState?> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            prefs[STATE_JSON_KEY]?.let { raw ->
                runCatching { json.decodeFromString<LyricsWidgetState>(raw) }.getOrNull()
            }
        }

    suspend fun load(): LyricsWidgetState? = observe().first()

    suspend fun save(state: LyricsWidgetState) {
        dataStore.edit { prefs ->
            prefs[STATE_JSON_KEY] = json.encodeToString(state)
        }
    }

    private companion object {
        val STATE_JSON_KEY = stringPreferencesKey("widget_state_json")
    }
}

private val Context.widgetSnapshotDataStore by preferencesDataStore(
    name = "widget-state",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)
