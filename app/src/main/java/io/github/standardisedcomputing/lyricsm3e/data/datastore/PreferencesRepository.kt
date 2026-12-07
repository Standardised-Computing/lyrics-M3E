package io.github.standardisedcomputing.lyricsm3e.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    DYNAMIC,
}

data class AppPreferences(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val lyricTextSizeSp: Float = 20f,
    val widgetLineCount: Int = 5,
    val preferredPlayerPackage: String? = null,
    val lyricsOffsetMs: Long = 0L,
    val autoFollow: Boolean = true,
)

interface PreferencesRepository {
    val preferences: Flow<AppPreferences>

    suspend fun setThemeMode(mode: AppThemeMode)

    suspend fun setDynamicColor(enabled: Boolean)

    suspend fun setLyricTextSizeSp(sp: Float)

    suspend fun setWidgetLineCount(count: Int)

    suspend fun setPreferredPlayerPackage(packageName: String?)

    suspend fun setLyricsOffsetMs(offsetMs: Long)

    suspend fun setAutoFollow(enabled: Boolean)
}

private val Context.preferencesDataStore by preferencesDataStore(
    name = "preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class DataStorePreferencesRepository(
    private val dataStore: DataStore<Preferences>,
) : PreferencesRepository {

    constructor(context: Context) : this(context.applicationContext.preferencesDataStore)

    override val preferences: Flow<AppPreferences> = dataStore.data
        .catch { error ->
            // IOException (including corruption already handled above for the
            // file itself) must not crash collection; emit defaults instead.
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            AppPreferences(
                themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                    ?: AppThemeMode.SYSTEM,
                dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
                lyricTextSizeSp = prefs[Keys.LYRIC_TEXT_SIZE_SP] ?: 20f,
                widgetLineCount = prefs[Keys.WIDGET_LINE_COUNT] ?: 5,
                preferredPlayerPackage = prefs[Keys.PREFERRED_PLAYER_PACKAGE],
                lyricsOffsetMs = prefs[Keys.LYRICS_OFFSET_MS] ?: 0L,
                autoFollow = prefs[Keys.AUTO_FOLLOW] ?: true,
            )
        }
        .distinctUntilChanged()

    override suspend fun setThemeMode(mode: AppThemeMode) = edit { it[Keys.THEME_MODE] = mode.name }

    override suspend fun setDynamicColor(enabled: Boolean) = edit { it[Keys.DYNAMIC_COLOR] = enabled }

    override suspend fun setLyricTextSizeSp(sp: Float) = edit { it[Keys.LYRIC_TEXT_SIZE_SP] = sp.coerceIn(12f, 40f) }

    override suspend fun setWidgetLineCount(count: Int) = edit { it[Keys.WIDGET_LINE_COUNT] = count.coerceIn(1, 9) }

    override suspend fun setPreferredPlayerPackage(packageName: String?) = edit { prefs ->
        if (packageName.isNullOrBlank()) prefs.remove(Keys.PREFERRED_PLAYER_PACKAGE)
        else prefs[Keys.PREFERRED_PLAYER_PACKAGE] = packageName
    }

    override suspend fun setLyricsOffsetMs(offsetMs: Long) = edit { it[Keys.LYRICS_OFFSET_MS] = offsetMs.coerceIn(-10_000L, 10_000L) }

    override suspend fun setAutoFollow(enabled: Boolean) = edit { it[Keys.AUTO_FOLLOW] = enabled }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        dataStore.edit(block)
    }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val LYRIC_TEXT_SIZE_SP = floatPreferencesKey("lyric_text_size_sp")
        val WIDGET_LINE_COUNT = intPreferencesKey("widget_line_count")
        val PREFERRED_PLAYER_PACKAGE = stringPreferencesKey("preferred_player_package")
        val LYRICS_OFFSET_MS = longPreferencesKey("lyrics_offset_ms")
        val AUTO_FOLLOW = booleanPreferencesKey("auto_follow")
    }
}
