package io.github.standardisedcomputing.lyricsm3e.ui.theme

import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppThemeMode

enum class EffectiveColorScheme {
    STATIC_LIGHT,
    STATIC_DARK,
    DYNAMIC_LIGHT,
    DYNAMIC_DARK
}

fun resolveDarkTheme(mode: AppThemeMode, systemInDark: Boolean): Boolean = when (mode) {
    AppThemeMode.LIGHT -> false
    AppThemeMode.DARK -> true
    AppThemeMode.SYSTEM, AppThemeMode.DYNAMIC -> systemInDark
}

fun resolveEffectiveScheme(
    mode: AppThemeMode,
    dynamicColorEnabled: Boolean,
    systemInDark: Boolean,
    dynamicSupported: Boolean
): EffectiveColorScheme {
    val dark = resolveDarkTheme(mode, systemInDark)
    // Wallpaper theming is the default: SYSTEM follows the wallpaper palette
    // whenever dynamic colour is enabled and supported. LIGHT/DARK stay
    // forced-static; DYNAMIC always asks for the wallpaper palette.
    val wantsDynamic = dynamicColorEnabled && dynamicSupported &&
        (mode == AppThemeMode.DYNAMIC || mode == AppThemeMode.SYSTEM)
    if (wantsDynamic) {
        return if (dark) EffectiveColorScheme.DYNAMIC_DARK else EffectiveColorScheme.DYNAMIC_LIGHT
    }
    return if (dark) EffectiveColorScheme.STATIC_DARK else EffectiveColorScheme.STATIC_LIGHT
}
