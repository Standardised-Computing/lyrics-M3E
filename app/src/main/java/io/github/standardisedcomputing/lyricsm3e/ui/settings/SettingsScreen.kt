package io.github.standardisedcomputing.lyricsm3e.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppPreferences
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppThemeMode
import io.github.standardisedcomputing.lyricsm3e.data.datastore.PreferencesRepository
import io.github.standardisedcomputing.lyricsm3e.data.repository.LyricsCache
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private fun formatLyricsOffset(offsetMs: Long): String {
    val seconds = offsetMs / 1000f
    return if (offsetMs >= 0L) {
        String.format(Locale.US, "+%.1fs", seconds)
    } else {
        String.format(Locale.US, "%.1fs", seconds)
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    caption: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (caption != null) {
                Text(
                    text = caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@Composable
fun SettingsScreen(
    preferencesRepository: PreferencesRepository,
    lyricsCache: LyricsCache,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs by preferencesRepository.preferences.collectAsStateWithLifecycle(
        initialValue = AppPreferences(),
    )
    val scope = rememberCoroutineScope()

    var clearedMessage by remember { mutableStateOf<String?>(null) }
    var preferredPlayerText by remember(prefs.preferredPlayerPackage) {
        mutableStateOf(prefs.preferredPlayerPackage.orEmpty())
    }
    var lyricTextSize by remember(prefs.lyricTextSizeSp) {
        mutableStateOf(prefs.lyricTextSizeSp)
    }
    var widgetLineCount by remember(prefs.widgetLineCount) {
        mutableStateOf(prefs.widgetLineCount.toFloat())
    }
    var lyricsOffsetMs by remember(prefs.lyricsOffsetMs) {
        mutableStateOf(prefs.lyricsOffsetMs.toFloat())
    }

    val dynamicColorEnabled = prefs.themeMode == AppThemeMode.SYSTEM ||
        prefs.themeMode == AppThemeMode.DYNAMIC

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Filled.ArrowBack,
                    contentDescription = "Back",
                )
            }
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            SettingsSectionTitle(text = "Appearance")

            val themeOptions = listOf(
                AppThemeMode.SYSTEM to "System",
                AppThemeMode.LIGHT to "Light",
                AppThemeMode.DARK to "Dark",
                AppThemeMode.DYNAMIC to "Dynamic (wallpaper)",
            )
            themeOptions.forEach { (mode, label) ->
                val selected = prefs.themeMode == mode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .selectable(
                            selected = selected,
                            onClick = {
                                scope.launch { preferencesRepository.setThemeMode(mode) }
                            },
                            role = Role.RadioButton,
                        )
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = null,
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp),
                    )
                }
            }

            SettingsSwitchRow(
                title = "Dynamic colour (wallpaper)",
                checked = prefs.dynamicColor,
                onCheckedChange = { enabled ->
                    scope.launch { preferencesRepository.setDynamicColor(enabled) }
                },
                enabled = dynamicColorEnabled,
                caption = if (dynamicColorEnabled) {
                    null
                } else {
                    "Available with System or Dynamic theme."
                },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Lyric text size",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${lyricTextSize.roundToInt()}sp",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Slider(
                value = lyricTextSize,
                onValueChange = { lyricTextSize = it },
                onValueChangeFinished = {
                    scope.launch {
                        preferencesRepository.setLyricTextSizeSp(lyricTextSize)
                    }
                },
                valueRange = 14f..32f,
                steps = 17,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Widget lines",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${widgetLineCount.roundToInt()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Slider(
                value = widgetLineCount,
                onValueChange = { widgetLineCount = it },
                onValueChangeFinished = {
                    scope.launch {
                        preferencesRepository.setWidgetLineCount(widgetLineCount.roundToInt())
                    }
                },
                valueRange = 1f..9f,
                steps = 7,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(24.dp))
            SettingsSectionTitle(text = "Lyrics & playback")

            SettingsSwitchRow(
                title = "Auto-follow",
                checked = prefs.autoFollow,
                onCheckedChange = { enabled ->
                    scope.launch { preferencesRepository.setAutoFollow(enabled) }
                },
                caption = "Scroll to the current lyric during playback.",
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Lyrics offset",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatLyricsOffset(lyricsOffsetMs.roundToLong()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Slider(
                value = lyricsOffsetMs,
                onValueChange = { lyricsOffsetMs = it },
                onValueChangeFinished = {
                    scope.launch {
                        preferencesRepository.setLyricsOffsetMs(lyricsOffsetMs.roundToLong())
                    }
                },
                valueRange = -5000f..5000f,
                steps = 19,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "Adjust lyric timing if lines appear early or late.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = preferredPlayerText,
                onValueChange = { preferredPlayerText = it },
                label = { Text(text = "Preferred player package (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        scope.launch {
                            preferencesRepository.setPreferredPlayerPackage(
                                preferredPlayerText.ifBlank { null },
                            )
                        }
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(text = "Save")
                }
                if (prefs.preferredPlayerPackage != null) {
                    TextButton(
                        onClick = {
                            preferredPlayerText = ""
                            scope.launch {
                                preferencesRepository.setPreferredPlayerPackage(null)
                            }
                        },
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(text = "Clear")
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            SettingsSectionTitle(text = "Data")

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Lyrics provider",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "LRCLIB",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Button(
                onClick = {
                    scope.launch {
                        val count = lyricsCache.clearAll()
                        clearedMessage = "Cleared $count cached lyrics"
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
            ) {
                Text(text = "Clear cached lyrics")
            }
            clearedMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            Text(
                text = "Cached lyrics let the widget work offline. " +
                    "Clearing removes them from this device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )

            Spacer(modifier = Modifier.height(24.dp))
            SettingsSectionTitle(text = "Privacy")

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Notification access is used only to read the current media " +
                        "session (track, artist, and playback state) so lyrics can follow " +
                        "the song that is playing.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "The app does not read your notifications, record audio, or " +
                        "inspect Spotify's private data.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "There is no account, no analytics, and nothing is uploaded " +
                        "to a server owned by this app.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "Lyrics come from LRCLIB over HTTPS; only track title, artist, " +
                        "and duration are sent.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "You can revoke notification access at any time in Android " +
                        "Settings.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}
