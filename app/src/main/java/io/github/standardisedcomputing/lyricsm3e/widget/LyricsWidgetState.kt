package io.github.standardisedcomputing.lyricsm3e.widget

import kotlinx.serialization.Serializable

enum class WidgetThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    MONOCHROME,
}

/**
 * Compact serialisable snapshot rendered by the Glance widget (plan §7.2).
 * Deliberately carries only the visible lyric window, never the catalogue.
 * [trackKey]/[lyricsId] let consumers drop stale snapshots from a previous
 * track instead of flashing its lyrics.
 */
@Serializable
data class LyricsWidgetState(
    val trackTitle: String? = null,
    val artist: String? = null,
    val previousLines: List<String> = emptyList(),
    val currentLine: String? = null,
    val nextLines: List<String> = emptyList(),
    val isPlaying: Boolean = false,
    val hasLyrics: Boolean = false,
    val isLoading: Boolean = false,
    val playbackAvailable: Boolean = false,
    val themeMode: WidgetThemeMode = WidgetThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val trackKey: String? = null,
    val lyricsId: String? = null,
)
