package io.github.standardisedcomputing.lyricsm3e.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.ui.graphics.Color
import io.github.standardisedcomputing.lyricsm3e.widget.WidgetThemeMode

/**
 * Wallpaper-derived widget palette (Android 12+ system accent/neutral
 * colours). Resolved in the app process on each widget update, so a
 * wallpaper change is picked up at the next meaningful state change with
 * no extra wake-ups. Falls back to the static palettes below API 31.
 */
fun dynamicWidgetPalette(
    context: Context,
    systemInDark: Boolean,
): WidgetPalette {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return resolveWidgetPalette(WidgetThemeMode.SYSTEM, systemInDark)
    }

    fun systemColor(resourceId: Int): Color = Color(context.getColor(resourceId))

    // Some environments (previews, OEM skins) lack system dynamic colours;
    // fall back to the static palette instead of failing the composition.
    val dynamic = runCatching {
        if (systemInDark) {
        WidgetPalette(
            background = systemColor(android.R.color.system_neutral1_900),
            onBackground = systemColor(android.R.color.system_neutral1_50),
            activeLyric = systemColor(android.R.color.system_accent1_200),
            inactiveLyric = systemColor(android.R.color.system_neutral1_200),
            secondaryText = systemColor(android.R.color.system_neutral1_300),
        )
    } else {
        WidgetPalette(
            background = systemColor(android.R.color.system_neutral1_50),
            onBackground = systemColor(android.R.color.system_neutral1_900),
            activeLyric = systemColor(android.R.color.system_accent1_600),
            inactiveLyric = systemColor(android.R.color.system_neutral1_700),
            secondaryText = systemColor(android.R.color.system_neutral1_600),
        )
        }
    }
    return dynamic.getOrElse { resolveWidgetPalette(WidgetThemeMode.SYSTEM, systemInDark) }
}

/**
 * Render-time palette choice: SYSTEM mode with dynamic colour enabled
 * follows the wallpaper; explicit LIGHT/DARK/MONOCHROME and the
 * dynamic-disabled case use the static palettes.
 */
fun resolveWidgetPaletteForRender(
    context: Context,
    mode: WidgetThemeMode,
    dynamicColorEnabled: Boolean,
    systemInDark: Boolean,
): WidgetPalette =
    if (mode == WidgetThemeMode.SYSTEM && dynamicColorEnabled) {
        dynamicWidgetPalette(context, systemInDark)
    } else {
        resolveWidgetPalette(mode, systemInDark)
    }
