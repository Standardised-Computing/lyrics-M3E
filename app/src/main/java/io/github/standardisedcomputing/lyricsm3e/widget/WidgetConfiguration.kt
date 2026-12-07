package io.github.standardisedcomputing.lyricsm3e.widget

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

/** Per-widget-instance configuration (plan §7.2): instances stay independent. */
data class WidgetConfig(
    val widgetId: Int,
    val themeMode: WidgetThemeMode = WidgetThemeMode.SYSTEM,
    val textSizeScale: Float = 1f,
    val lineCount: Int? = null,
)

class WidgetConfigurationRepository(
    private val dataStore: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.applicationContext.widgetConfigDataStore)

    fun observe(widgetId: Int): Flow<WidgetConfig> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs -> prefs.toConfig(widgetId) }

    suspend fun get(widgetId: Int): WidgetConfig = observe(widgetId).first()

    suspend fun setThemeMode(widgetId: Int, mode: WidgetThemeMode) =
        edit(widgetId) { it[themeKey(widgetId)] = mode.name }

    suspend fun setTextSizeScale(widgetId: Int, scale: Float) =
        edit(widgetId) { it[textSizeKey(widgetId)] = scale.coerceIn(0.7f, 1.8f) }

    suspend fun setLineCount(widgetId: Int, lineCount: Int?) =
        edit(widgetId) { prefs ->
            if (lineCount == null) prefs.remove(lineCountKey(widgetId))
            else prefs[lineCountKey(widgetId)] = lineCount.coerceIn(1, 9)
        }

    suspend fun remove(widgetId: Int) = edit(widgetId) { prefs ->
        prefs.remove(themeKey(widgetId))
        prefs.remove(textSizeKey(widgetId))
        prefs.remove(lineCountKey(widgetId))
    }

    private fun Preferences.toConfig(widgetId: Int): WidgetConfig = WidgetConfig(
        widgetId = widgetId,
        themeMode = this[themeKey(widgetId)]
            ?.let { runCatching { WidgetThemeMode.valueOf(it) }.getOrNull() }
            ?: WidgetThemeMode.SYSTEM,
        textSizeScale = this[textSizeKey(widgetId)] ?: 1f,
        lineCount = this[lineCountKey(widgetId)],
    )

    private suspend fun edit(widgetId: Int, block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        dataStore.edit(block)
    }

    private fun themeKey(widgetId: Int) = stringPreferencesKey("widget_${widgetId}_theme")

    private fun textSizeKey(widgetId: Int) = floatPreferencesKey("widget_${widgetId}_text_size_scale")

    private fun lineCountKey(widgetId: Int) = intPreferencesKey("widget_${widgetId}_line_count")
}

private val Context.widgetConfigDataStore by preferencesDataStore(
    name = "widget-config",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)
