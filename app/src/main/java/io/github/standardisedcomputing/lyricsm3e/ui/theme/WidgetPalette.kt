package io.github.standardisedcomputing.lyricsm3e.ui.theme

import androidx.compose.ui.graphics.Color
import io.github.standardisedcomputing.lyricsm3e.widget.WidgetThemeMode

data class WidgetPalette(
    val background: Color,
    val onBackground: Color,
    val activeLyric: Color,
    val inactiveLyric: Color,
    val secondaryText: Color
)

// Light/dark values mirror the static schemes in Color.kt (surface/primary/variant roles).
val LightWidgetPalette = WidgetPalette(
    background = Color(0xFFFFFBFE),
    onBackground = Color(0xFF1C1B1F),
    activeLyric = Color(0xFF6750A4),
    inactiveLyric = Color(0xFF49454F),
    secondaryText = Color(0xFF625B71)
)

val DarkWidgetPalette = WidgetPalette(
    background = Color(0xFF141218),
    onBackground = Color(0xFFE6E0E9),
    activeLyric = Color(0xFFD0BCFF),
    inactiveLyric = Color(0xFFCAC4D0),
    secondaryText = Color(0xFFCAC4D0)
)

val MonochromeWidgetPalette = WidgetPalette(
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF000000),
    activeLyric = Color(0xFF000000),
    inactiveLyric = Color(0xFF404040),
    secondaryText = Color(0xFF595959)
)

fun resolveWidgetPalette(mode: WidgetThemeMode, systemInDark: Boolean): WidgetPalette = when (mode) {
    WidgetThemeMode.LIGHT -> LightWidgetPalette
    WidgetThemeMode.DARK -> DarkWidgetPalette
    WidgetThemeMode.MONOCHROME -> MonochromeWidgetPalette
    WidgetThemeMode.SYSTEM -> if (systemInDark) DarkWidgetPalette else LightWidgetPalette
}
