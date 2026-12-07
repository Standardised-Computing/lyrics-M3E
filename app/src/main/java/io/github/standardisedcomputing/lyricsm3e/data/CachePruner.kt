package io.github.standardisedcomputing.lyricsm3e.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.standardisedcomputing.lyricsm3e.core.result.DataError
import io.github.standardisedcomputing.lyricsm3e.data.repository.LyricsCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Opportunistic cache pruning (plan §10.3): runs at most once per day when
 * the app process is already awake (service/activity/widget action start),
 * prunes entries not seen for [RETENTION_MS], and stamps the run. No
 * timers, wakeups, WorkManager or boot receivers are involved.
 */
class CachePruner(
    private val dataStore: DataStore<Preferences>,
    private val cache: LyricsCache,
    private val nowEpochMs: () -> Long = { System.currentTimeMillis() },
) {
    constructor(context: Context, cache: LyricsCache) : this(
        dataStore = context.applicationContext.maintenanceDataStore,
        cache = cache,
    )

    suspend fun maybePrune(): Boolean {
        val now = nowEpochMs()
        val lastRun = dataStore.data.first()[LAST_RUN_KEY] ?: 0L
        if (now - lastRun < MIN_INTERVAL_MS) return false
        try {
            cache.pruneFetchedBefore(now - RETENTION_MS)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DataError.Local) {
            return false
        }
        dataStore.edit { prefs -> prefs[LAST_RUN_KEY] = now }
        return true
    }

    companion object {
        const val MIN_INTERVAL_MS = 24L * 60L * 60L * 1000L
        const val RETENTION_MS = 30L * MIN_INTERVAL_MS

        private val LAST_RUN_KEY = longPreferencesKey("last_cache_prune_epoch_ms")
    }
}

private val Context.maintenanceDataStore by preferencesDataStore(
    name = "maintenance",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)
